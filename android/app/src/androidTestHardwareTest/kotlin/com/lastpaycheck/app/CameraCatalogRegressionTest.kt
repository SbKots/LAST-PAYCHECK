package com.lastpaycheck.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.hardware.AndroidWorkCameraSource
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.data.remote.SupabaseNetwork
import com.lastpaycheck.data.remote.interceptor.TokenProvider
import com.lastpaycheck.domain.model.CameraResult
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.repository.CheckpointChoice
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class CameraCatalogRegressionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun record(name: String, message: String) {
        File(context.getExternalFilesDir(null), "v22-$name-check.txt").appendText("$message\n")
    }

    @Test fun existingIsolatedSaveRemainsReadable() = runBlocking {
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val result = LocalPersistence(context).sessions.load(CheckpointChoice.LATEST)
        assertTrue(
            "QA save load: ${(result as? DomainResult.Failure)?.error}",
            result is DomainResult.Success
        )
    }

    @Test fun cameraReturnsRealDecodableFramesAndCanReopenAfterRotation() = runBlocking {
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val source = AndroidWorkCameraSource(context)
        assumeTrue(source.available)
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
            context.packageName,
            Manifest.permission.CAMERA
        )
        val local = LocalPersistence(context)
        val before = local.sessions.load(CheckpointChoice.LATEST)
        File(context.getExternalFilesDir(null), "v22-camera-check.txt").writeText("")
        listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
            .forEach { orientation ->
                compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
                val expected = if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
                } else {
                    android.content.res.Configuration.ORIENTATION_PORTRAIT
                }
                compose.waitUntil(
                    20_000
                ) { compose.activity.resources.configuration.orientation == expected }
                repeat(2) {
                    val frame = source.capture()
                    assertTrue(
                        "Actual camera failed: ${frame::class.simpleName}",
                        frame is CameraResult.Frame
                    )
                    frame as CameraResult.Frame
                    val bitmap =
                        checkNotNull(BitmapFactory.decodeByteArray(frame.jpeg, 0, frame.jpeg.size))
                    val exif = ExifInterface(ByteArrayInputStream(frame.jpeg)).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                    assertTrue(bitmap.width > 0 && bitmap.height > 0)
                    assertTrue(frame.rotationDegrees in setOf(0, 90, 180, 270))
                    record(
                        "camera",
                        "jpeg=${bitmap.width}x${bitmap.height} " +
                            "rotation=${frame.rotationDegrees} exif=$exif"
                    )
                    Log.i(
                        "LP22_CAMERA",
                        "jpeg=${bitmap.width}x${bitmap.height} " +
                            "rotation=${frame.rotationDegrees} exif=$exif"
                    )
                    bitmap.recycle()
                }
            }
        assertEquals(before, local.sessions.load(CheckpointChoice.LATEST))
    }

    @Test fun currentSupabaseManifestAndCacheDoNotMutateTheGame() = runBlocking {
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val local = LocalPersistence(context)
        val before = local.sessions.load(CheckpointChoice.LATEST)
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = SupabaseNetwork(
            "https://mmuytwyhdwttzxuredfm.supabase.co/",
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.ifEmpty { null },
            TokenProvider { null },
            {
                connectivity.getNetworkCapabilities(connectivity.activeNetwork)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            },
            { Log.i("LP22_NETWORK", it) }
        )
        val start = SystemClock.elapsedRealtime()
        val result = local.catalogRepository(network).loadCatalog()
        File(context.getExternalFilesDir(null), "v22-network-check.txt").writeText(
            "elapsedMs=${SystemClock.elapsedRealtime() - start}\n"
        )
        Log.i("LP22_NETWORK", "elapsedMs=${SystemClock.elapsedRealtime() - start}")
        when (result) {
            is DomainResult.Success -> Log.i(
                "LP22_NETWORK",
                "version=${result.value.manifest.version} cache=${result.value.fromCache} " +
                    "refreshError=${result.value.refreshError}"
            )
            is DomainResult.Failure -> Log.i("LP22_NETWORK", "failure=${result.error}")
        }
        record(
            "network",
            result.let {
                when (it) {
                    is DomainResult.Success ->
                        "version=${it.value.manifest.version} " +
                            "cache=${it.value.fromCache} refreshError=${it.value.refreshError}"
                    is DomainResult.Failure -> "failure=${it.error}"
                }
            }
        )
        assertTrue("Neither remote nor valid cache available", result is DomainResult.Success)
        val offline = SupabaseNetwork(
            "https://mmuytwyhdwttzxuredfm.supabase.co/",
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.ifEmpty { null },
            TokenProvider { null },
            { false }
        )
        val cached = local.catalogRepository(offline).loadCatalog()
        assertTrue(cached is DomainResult.Success && cached.value.fromCache)
        assertEquals(before, local.sessions.load(CheckpointChoice.LATEST))
        record("network", "PASS offline cache; game unchanged")
    }
}
