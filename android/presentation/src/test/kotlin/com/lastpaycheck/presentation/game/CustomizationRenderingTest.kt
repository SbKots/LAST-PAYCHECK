package com.lastpaycheck.presentation.game

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.StyleCatalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomizationRenderingTest {
    @Test fun characterOptionsRenderVisibleStablePixelsWithoutMutatingSavedAppearance() {
        val saved = CustomizationState()
        val before = saved.copy()
        val baseline = render { characterPixels(saved) }
        var changed = 0
        for (item in StyleCatalog.items.filter { it.kind.isCharacter }) {
            val preview = StyleCatalog.preview(saved, item, 0, null)
            val pixels = render { characterPixels(preview) }
            assertTrue(item.id, pixels.any { it != 0 })
            assertArrayEquals(item.id, pixels, render { characterPixels(preview) })
            if (!pixels.contentEquals(baseline)) changed++
        }
        assertTrue("Customization must visibly change the character", changed >= 10)
        assertTrue(saved == before)
        assertFalse(render { characterPixels(saved, sleeping = true) }.contentEquals(baseline))
    }

    @Test fun wallAndFloorChoicesChangeApartmentPixelsAndKeepPreviewDeterministic() {
        val saved = CustomizationState()
        val baseline = render { apartmentSurfaces(saved) }
        var changed = 0
        for (item in StyleCatalog.items.filter { it.kind.isFinish }) {
            val preview = StyleCatalog.preview(saved, item, 0, null)
            val pixels = render { apartmentSurfaces(preview) }
            assertTrue(pixels.any { it != 0 })
            assertArrayEquals(pixels, render { apartmentSurfaces(preview) })
            if (!pixels.contentEquals(baseline)) changed++
        }
        assertTrue(changed >= 5)
    }

    @Test fun carPartsRenderForEachBodyAndPaintChangesActualPixels() {
        val saved = CustomizationState()
        for (id in listOf("city-hatch", "family-wagon", "sport-coupe")) {
            val baseline = render { styledCar(id, saved) }
            var changed = 0
            for (item in StyleCatalog.items.filter { it.kind.isCar }) {
                val preview = StyleCatalog.preview(saved, item, 0, id)
                val pixels = render { styledCar(id, preview) }
                assertTrue("$id/${item.id}", pixels.any { it != 0 })
                if (!pixels.contentEquals(baseline)) changed++
            }
            assertTrue("$id has visible configurable parts", changed >= 5)
        }
        assertTrue(saved.cars.isEmpty())
    }

    @Test fun raceCarUsesSelectedPartsAndBrakingLightsRemainVisible() {
        val saved = CustomizationState()
        for (id in listOf("city-hatch", "family-wagon", "sport-coupe")) {
            val baseline = render { raceCar(id, saved, 177, false) }
            assertFalse(render { raceCar(id, saved, 177, true) }.contentEquals(baseline))
            var changed = 0
            for (item in StyleCatalog.items.filter { it.kind.isCar }) {
                val preview = StyleCatalog.preview(saved, item, 0, id)
                val pixels = render { raceCar(id, preview, 177, false) }
                assertTrue(pixels.any { it != 0 })
                if (!pixels.contentEquals(baseline)) changed++
            }
            assertTrue("Top view must reflect customization for $id", changed >= 5)
        }
    }

    private fun render(draw: DrawScope.() -> Unit): IntArray {
        val bitmap = Bitmap.createBitmap(354, 202, Bitmap.Config.ARGB_8888)
        try {
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(bitmap.asImageBitmap()),
                Size(354f, 202f),
                block = draw
            )
            return IntArray(354 * 202).also { bitmap.getPixels(it, 0, 354, 0, 0, 354, 202) }
        } finally {
            bitmap.recycle()
        }
    }
}
