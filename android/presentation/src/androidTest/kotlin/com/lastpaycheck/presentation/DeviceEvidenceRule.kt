package com.lastpaycheck.presentation

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class DeviceEvidenceRule(private val compose: ComposeContentTestRule) : TestWatcher() {
    override fun failed(e: Throwable, description: Description) {
        val directory = directory()
        runCatching {
            File(directory, "${description.methodName}-semantics.txt").writeText(
                compose.onRoot(useUnmergedTree = true).printToString()
            )
        }
    }
    override fun finished(description: Description) {
        capture("${description.className}.${description.methodName}")
    }
    fun capture(name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        bitmap?.let {
            File(directory(), "$name.png")
                .outputStream().use { output ->
                    it.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        output
                    )
                }
            it.recycle()
        }
    }
    private fun directory(): File = File(
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
        "ui-evidence"
    ).apply { mkdirs() }
}
