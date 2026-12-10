package com.lastpaycheck.presentation.game

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.lastpaycheck.domain.model.CustomizationState

internal fun DrawScope.characterPixels(style: CustomizationState, sleeping: Boolean = false) {
    val ink = Color(0xFF24343F)
    val skin = when (styleVariant(style.character, "SKIN")) {
        1 -> Color(0xFFF0C9AA)
        2 -> Color(0xFF935F47)
        else -> Color(0xFFD9AD85)
    }
    fun shade(color: Color, factor: Float) = Color(
        color.red * factor,
        color.green * factor,
        color.blue * factor,
        1f
    )
    val hair = when (styleVariant(style.character, "HAIR_COLOR")) {
        1 -> Color(0xFF29303D)
        2 -> Color(0xFFE6BE6A)
        3 -> Color(0xFF6583B2)
        else -> Color(0xFF795B43)
    }
    val shirt = when (styleVariant(style.character, "CLOTHES")) {
        1 -> Color(0xFF4F7184)
        2 -> Color(0xFFD4AA52)
        3 -> Color(0xFF6685A0)
        else -> Color(0xFF65BAAA)
    }
    val pale = Color(0xFFEEE3C5)
    val cut = styleVariant(style.character, "HAIR")
    if (cut == 1) {
        px(7, 5, 5, 23, shade(hair, 0.7f))
        px(22, 5, 4, 23, shade(hair, 0.7f))
        px(8, 24, 3, 5, hair)
        px(23, 24, 2, 4, hair)
    }
    px(10, 2, 12, 17, ink)
    px(8, 6, 16, 11, ink)
    px(9, 6, 14, 11, skin)
    px(11, 4, 10, 14, skin)
    px(8, 10, 2, 4, shade(skin, 0.88f))
    px(23, 10, 2, 4, shade(skin, 0.88f))
    px(10, 13, 2, 4, shade(skin, 0.88f))
    px(20, 7, 2, 5, shade(skin, 0.94f))
    px(14, 17, 5, 4, skin)
    px(14, 18, 5, 2, shade(skin, 0.82f))
    px(9, 3, 14, 4, hair)
    px(11, 1, 10, 3, hair)
    px(8, 5, 3, 6, hair)
    px(21, 5, 3, 4, hair)
    px(10, 3, 5, 2, shade(hair, 0.8f))
    px(15, 5, 6, 2, shade(hair, 0.8f))
    if (cut == 2) {
        for (x in listOf(7, 11, 15, 19, 22)) px(x, if (x % 2 == 0) 1 else 0, 4, 4, hair)
        px(7, 7, 3, 3, hair)
        px(23, 7, 3, 3, hair)
    }
    px(11, 9, 3, 1, shade(hair, 0.7f))
    px(19, 9, 3, 1, shade(hair, 0.7f))
    px(12, 11, 2, if (sleeping) 1 else 2, ink)
    px(19, 11, 2, if (sleeping) 1 else 2, ink)
    px(16, 12, 1, 2, shade(skin, 0.78f))
    when (styleVariant(style.character, "FACE")) {
        1 -> {
            px(14, 15, 5, 1, ink)
            px(15, 16, 3, 1, pale)
        }
        2 -> {
            px(11, 14, 1, 1, hair)
            px(21, 14, 1, 1, hair)
            px(15, 16, 3, 1, ink)
        }
        else -> px(15, 16, 3, 1, shade(skin, 0.7f))
    }
    px(8, 21, 17, 19, ink)
    px(9, 21, 15, 17, shirt)
    px(5, 22, 5, 9, ink)
    px(23, 22, 5, 9, ink)
    px(5, 23, 5, 6, shirt)
    px(24, 23, 4, 6, shade(shirt, 0.85f))
    px(5, 29, 4, 9, skin)
    px(24, 29, 4, 9, shade(skin, 0.9f))
    px(5, 37, 4, 2, ink)
    px(24, 37, 4, 2, ink)
    px(9, 27, 2, 10, shade(shirt, 0.8f))
    px(22, 27, 2, 10, shade(shirt, 0.8f))
    px(11, 36, 11, 2, shade(shirt, 0.8f))
    px(12, 20, 3, 2, pale)
    px(18, 20, 3, 2, pale)
    px(14, 21, 5, 2, skin)
    if (styleVariant(style.character, "CLOTHES") == 3) {
        px(13, 23, 1, 7, pale)
        px(20, 23, 1, 7, pale)
        px(12, 32, 9, 3, shade(shirt, 0.8f))
    } else {
        px(20, 27, 3, 3, pale)
    }
    if (styleVariant(style.character, "CLOTHES") == 1) px(9, 30, 15, 2, Color(0xFFE6BE6A))
    px(9, 39, 7, 15, ink)
    px(18, 39, 6, 15, ink)
    px(10, 40, 5, 12, Color(0xFF3B586B))
    px(19, 40, 4, 12, Color(0xFF3B586B))
    px(10, 46, 4, 2, Color(0xFF4D6C7E))
    px(19, 46, 3, 2, Color(0xFF4D6C7E))
    val shoes = when (styleVariant(style.character, "SHOES")) {
        1 -> pale
        2 -> Color(0xFF463E51)
        else -> ink
    }
    px(8, 52, 8, 4, shoes)
    px(18, 52, 8, 4, shoes)
    px(8, 55, 8, 1, pale)
    px(18, 55, 8, 1, pale)
    when (styleVariant(style.character, "HAT")) {
        1 -> {
            px(8, 0, 16, 4, Color(0xFF3F6777))
            px(19, 3, 8, 2, ink)
        }
        2 -> {
            px(10, 0, 12, 3, Color(0xFF887089))
            px(8, 2, 16, 3, Color(0xFF887089))
        }
    }
    when (styleVariant(style.character, "ACCESSORY")) {
        1 -> {
            px(10, 10, 5, 4, ink)
            px(18, 10, 5, 4, ink)
            px(15, 11, 3, 1, ink)
        }
        2 -> {
            for (step in 0..6) px(10 + step * 2, 21 + step * 2, 3, 2, Color(0xFFA47B50))
            px(23, 32, 7, 11, Color(0xFFA47B50))
            px(24, 34, 5, 2, pale)
        }
        3 -> {
            px(12, 20, 10, 3, Color(0xFFCF785D))
            px(19, 23, 3, 8, Color(0xFFCF785D))
        }
    }
}
