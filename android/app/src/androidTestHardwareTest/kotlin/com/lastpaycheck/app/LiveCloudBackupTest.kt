package com.lastpaycheck.app

import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.auth.SupabaseAccountRepository
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.data.remote.SupabaseCloudBackupRepository
import com.lastpaycheck.data.remote.SupabaseNetwork
import com.lastpaycheck.data.remote.interceptor.TokenProvider
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.repository.CloudBackupResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in live test; uses only the separately authorized QA account, never the main package. */
class LiveCloudBackupTest {
    @Test fun existingTestAccountSurvivesProcessRestartAndCompleteCloudRoundTrip() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("cloudLive") == "true")
        val context = instrumentation.targetContext
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Phone")
        val account = SupabaseAccountRepository(
            context,
            "https://mmuytwyhdwttzxuredfm.supabase.co/",
            BuildConfig.SUPABASE_PUBLISHABLE_KEY
        )
        val current = account.current()
        assertTrue("QA account must already be signed in", current is AuthResult.Success)
        assertNotNull((current as AuthResult.Success).value)
        val local = LocalPersistence(context)
        val before = (local.sessions.load(CheckpointChoice.LATEST) as DomainResult.Success).value
        val journal = (
            local.sessions.readTransactions(
                before.identity
            ) as DomainResult.Success
            ).value
        val network = SupabaseNetwork(
            "https://mmuytwyhdwttzxuredfm.supabase.co/",
            BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            TokenProvider { runBlocking { account.providerToken() } },
            { true }
        )
        val token = account.providerToken()
        check(token != null)
        val diagnosticRequest = okhttp3.Request.Builder()
            .url("https://mmuytwyhdwttzxuredfm.supabase.co/rest/v1/user_save?select=*")
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Authorization", "Bearer $token")
            .header("Accept-Profile", "lastpay_api").get().build()
        okhttp3.OkHttpClient().newCall(diagnosticRequest).execute().use { response ->
            val body = response.body!!.string()
            val rows = if (response.isSuccessful) org.json.JSONArray(body) else null
            val document = rows?.optJSONObject(0)?.optJSONObject("snapshot")
            val snapshot = document?.optJSONObject("last_paycheck_android") ?: document
            val knownEnvelope = snapshot?.has("payload") == true && snapshot.has("sha256")
            File(context.getExternalFilesDir(null), "cloud-preflight-verification.txt").writeText(
                "http=${response.code}; rows=${rows?.length()}; " +
                    "knownEnvelope=$knownEnvelope; " +
                    "envelopeVersion=${snapshot?.optInt("version", -1)}; " +
                    "encodingGzip=${snapshot?.optString("encoding") == "gzip-base64"}"
            )
        }
        val backup = SupabaseCloudBackupRepository(local, network, account)
        val first = backup.preview()
        assertTrue("Preview must succeed: $first", first is CloudBackupResult.Success)
        val review = (first as CloudBackupResult.Success).value
        assertTrue("Existing divergent cloud data must never be overwritten", review.canUpload)
        assertEquals(CloudBackupResult.Success(Unit), backup.upload(review))
        assertEquals(
            CloudBackupResult.Failure(
                com.lastpaycheck.domain.repository.CloudBackupIssue.CONFLICT
            ),
            backup.upload(review)
        )
        val refreshed = (backup.preview() as CloudBackupResult.Success).value
        assertEquals(review.cloudRevision + 1, refreshed.cloudRevision)
        assertTrue(refreshed.canRestore)
        assertEquals(CloudBackupResult.Success(Unit), backup.restore(refreshed))
        val after = (local.sessions.load(CheckpointChoice.LATEST) as DomainResult.Success).value
        assertEquals(before.copy(clock = after.clock), after)
        assertEquals(before.clock.gameMillis, after.clock.gameMillis)
        assertTrue(after.clock.isPaused)
        assertEquals(
            journal,
            (local.sessions.readTransactions(after.identity) as DomainResult.Success).value
        )
        assertTrue(account.current() is AuthResult.Success)
        File(context.getExternalFilesDir(null), "cloud-live-verification.txt").writeText(
            "authenticatedAfterRestart=true; cloudRevision=${refreshed.cloudRevision}; " +
                "fullSnapshotRestored=true; journalRows=${journal.size}; " +
                "moneyUnchanged=true; awardsAdded=0; authRetained=true"
        )
    }
}
