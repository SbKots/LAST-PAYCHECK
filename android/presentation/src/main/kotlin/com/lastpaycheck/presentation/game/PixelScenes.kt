package com.lastpaycheck.presentation.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.lastpaycheck.domain.model.CustomizationState

enum class ApartmentMode { HOME, REST, SLEEP, FRIDGE, EDIT }

@Composable
internal fun StreetArtwork(style: CustomizationState, carId: String? = null) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(354f / 202)) {
        val unit = minOf(size.width / 354, size.height / 202)
        scale(unit, unit, Offset.Zero) {
            px(0, 0, 354, 202, Color(0xFF809878))
            for (x in listOf(12, 132, 252)) {
                px(x, 6, 90, 60, Color(0xFF243B42))
                px(x + 3, 9, 84, 55, Color(0xFFC9C6A7))
                px(x + 3, 9, 84, 10, Color(0xFF8AABA0))
                px(x + 7, 24, 24, 30, Color(0xFF243B42))
                px(x + 9, 26, 20, 26, Color(0xFF86AAA2))
                px(x + 12, 28, 14, 2, Color(0xFFCFDCC7))
                px(x + 65, 24, 17, 40, Color(0xFF243B42))
                px(x + 67, 26, 13, 36, Color(0xFF86AAA2))
                px(x + 69, 44, 2, 3, Color(0xFFE6BE6A))
            }
            px(0, 66, 354, 17, Color(0xFFB2B99B))
            px(0, 83, 354, 53, Color(0xFF566F71))
            px(0, 136, 354, 14, Color(0xFFB2B99B))
            for (x in 7..350 step 24) px(x, 68, 1, 13, Color(0xFF8C9876))
            for (x in 7..350 step 45) px(x, 108, 24, 2, Color(0xFFE5D9A5))
            px(288, 168, 48, 4, Color(0xFFC4B487))
            px(288, 179, 48, 4, Color(0xFFC4B487))
            px(290, 171, 3, 19, Color(0xFF51684F))
            px(331, 171, 3, 19, Color(0xFF51684F))
            for (x in listOf(20, 103)) {
                px(x + 9, 172, 5, 23, Color(0xFF8C8061))
                px(x, 160, 24, 17, Color(0xFF4E7054))
                px(x + 3, 153, 18, 19, Color(0xFF6D8C60))
                px(x + 6, 155, 9, 6, Color(0xFFA0B583))
            }
            if (carId != null) translate(174f, 93f) { styledCar(carId, style) }
            translate(185f, 153f) { scale(0.75f, 0.75f, Offset.Zero) { characterPixels(style) } }
        }
    }
}

@Composable
internal fun WarehouseArtwork(style: CustomizationState) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(354f / 202)) {
        val unit = minOf(size.width / 354, size.height / 202)
        scale(unit, unit, Offset.Zero) {
            px(0, 0, 354, 202, Color(0xFF435D58))
            px(8, 8, 338, 186, Color(0xFF8C9C8F))
            px(12, 12, 330, 7, Color(0xFFD4D7B3))
            for (x in 16..340 step 40) px(x, 19, 2, 173, Color(0xFF687F75))
            for (x in listOf(28, 109, 190, 271)) {
                px(x, 29, 47, 34, Color(0xFF243B42))
                for (column in 0..2) {
                    for (row in 0..1) {
                        px(x + 5 + column * 13, 33 + row * 13, 11, 11, Color(0xFFA47B50))
                        px(x + 9 + column * 13, 34 + row * 13, 2, 9, Color(0xFFE6BE6A))
                    }
                }
            }
            px(15, 99, 245, 50, Color(0xFF243B42))
            px(20, 104, 235, 38, Color(0xFFBDB88E))
            px(25, 109, 225, 28, Color(0xFF486873))
            for (x in 29..248 step 9) px(x, 109, 2, 28, Color(0xFF82989B))
            for (x in listOf(49, 112, 190)) {
                px(x, 113, 18, 20, Color(0xFFA47B50))
                px(x + 6, 114, 5, 18, Color(0xFFE6BE6A))
            }
            px(15, 184, 325, 2, Color(0xFFD4D7B3))
            translate(156f, 143f) { scale(0.8f, 0.8f, Offset.Zero) { characterPixels(style) } }
        }
    }
}
