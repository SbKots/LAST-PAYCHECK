package com.lastpaycheck.app

import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.auth.SupabaseAccountRepository
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.repository.CheckpointChoice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class QaAccountSignInTest {
    @Test fun providedQaAccountAuthenticatesWithoutChangingTheGame() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("qaLogin") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Phone")
        val local = LocalPersistence(context)
        val before = local.sessions.load(CheckpointChoice.LATEST)
        val account = SupabaseAccountRepository(
            context,
            "https://mmuytwyhdwttzxuredfm.supabase.co/",
            BuildConfig.SUPABASE_PUBLISHABLE_KEY
        )
        val email = checkNotNull(args.getString("qaEmail"))
        val password = checkNotNull(args.getString("qaPassword"))
        val result = if (args.getString("qaRegister") == "true") {
            account.signUp(email, password)
        } else {
            account.signIn(email, password)
        }
        org.junit.Assert.assertTrue("Auth request outcome: $result", result is AuthResult.Success)
        val outcome = (result as AuthResult.Success).value
        if (outcome == AuthOutcome.SIGNED_IN) {
            assertNotNull((account.current() as AuthResult.Success).value)
        }
        java.io.File(context.getExternalFilesDir(null), "qa-auth-outcome.txt")
            .writeText("outcome=$outcome; gameRetained=true")
        assertEquals(before, local.sessions.load(CheckpointChoice.LATEST))
    }
}
