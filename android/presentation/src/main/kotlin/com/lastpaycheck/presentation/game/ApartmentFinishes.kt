package com.lastpaycheck.presentation.game

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.lastpaycheck.domain.model.CustomizationState

internal fun DrawScope.apartmentSurfaces(style: CustomizationState) {
    val walls = listOf(0xFFD8CCAC, 0xFF8A9FA9, 0xFF8AABA0, 0xFFA8A49B, 0xFF426958, 0xFF424B53)
    val floor = styleVariant(style.finishes, "FLOOR").coerceIn(0, 4)
    val floorColor = listOf(0xFFC9B88C, 0xFF795C49, 0xFF939B99, 0xFFD7D2BD, 0xFF555C62)[floor]
    val wallColor = Color(walls[styleVariant(style.finishes, "WALL").coerceIn(0, 5)])
    val base = Color(floorColor)
    fun shade(c: Color, amount: Float) =
        Color(c.red * amount, c.green * amount, c.blue * amount, 1f)
    px(0, 0, 354, 124, wallColor)
    px(0, 0, 354, 4, shade(wallColor, 0.88f))
    px(0, 124, 354, 78, base)
    if (floor <= 2) {
        for (row in 0..9) {
            val y = 124 + row * 8
            px(0, y, 354, 1, shade(base, 0.80f))
            for (x in (-80 + row % 2 * 40)..354 step 80) {
                if (x >= 0) px(x, y, 1, 8, shade(base, 0.80f))
                val grainX = (x + 12).coerceAtLeast(0)
                if (grainX < 335) px(grainX, y + 3, 18, 1, shade(base, 0.94f))
            }
        }
    } else {
        for (y in 124..202 step 16) px(0, y, 354, 1, shade(base, 0.75f))
        for (x in 0..354 step 24) px(x, 124, 1, 78, shade(base, 0.75f))
        for (y in 125..190 step 16) {
            for (x in 1..330 step 24) px(x, y, 22, 1, shade(base, 0.94f))
        }
    }
}
