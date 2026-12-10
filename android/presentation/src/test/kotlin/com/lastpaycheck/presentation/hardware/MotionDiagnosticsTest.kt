package com.lastpaycheck.presentation.hardware

import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.TiltDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionDiagnosticsTest {
    @Test fun diagnosticsAreOptInRateLimitedAndClearedOnDisable() {
        val diagnostics = MotionDiagnostics()
        val first = AccelerationSample(0.0, 0.0, 9.8, 1_000_000_000)
        diagnostics.sample(first, null, null)
        diagnostics.command("sort:FOOD")
        assertNull(diagnostics.state.value.sample)
        assertEquals("—", diagnostics.state.value.command)
        diagnostics.enable(true, true)
        diagnostics.sample(first, 0.0, 0)
        diagnostics.sample(first.copy(x = 4.0, timestampNanos = 1_050_000_000), 0.0, 0)
        assertEquals(first, diagnostics.state.value.sample)
        diagnostics.sample(first.copy(x = 4.0, timestampNanos = 1_250_000_000), 0.0, 0)
        assertEquals(TiltDirection.LEFT, diagnostics.state.value.direction)
        assertEquals(200_000_000L, diagnostics.state.value.intervalNanos)
        diagnostics.command("sort:FOOD")
        assertEquals("sort:FOOD", diagnostics.state.value.command)
        assertTrue(diagnostics.state.value.available)
        diagnostics.enable(false, true)
        assertFalse(diagnostics.state.value.enabled)
        assertNull(diagnostics.state.value.sample)
        assertEquals("—", diagnostics.state.value.command)
    }
}
