package com.lastpaycheck.presentation.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleItem
import com.lastpaycheck.presentation.R

internal fun DrawScope.px(x: Int, y: Int, w: Int, h: Int, color: Color) =
    drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
private val ink = Color(0xFF243B42)
private val wood = Color(0xFFA47B50)
private val gold = Color(0xFFE6BE6A)
private val mint = Color(0xFF65BAAA)
private val pale = Color(0xFFD4D7B3)

internal fun styleVariant(style: Map<String, String>, slot: String) =
    style[slot]?.let { StyleCatalog.find(it)?.variant } ?: 0

internal fun bodyColor(id: String, style: CustomizationState): Color {
    val base = when (id) {
        "sport-coupe" -> Color(0xFFCF785D)
        "family-wagon" -> Color(0xFFD4B66F)
        else -> mint
    }
    return when (styleVariant(style.cars[id].orEmpty(), "PAINT")) {
        1 -> mint
        2 -> Color(0xFFC95D55)
        3 -> gold
        4 -> Color(0xFF638FBD)
        else -> base
    }
}

@Composable
internal fun CharacterArtwork(style: CustomizationState, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.style_character)
    Canvas(modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = description }) {
        val unit = size.height / 46
        translate(center.x - 12 * unit, 4 * unit) {
            scale(unit, unit, Offset.Zero) { characterPixels(style) }
        }
    }
}

private fun DrawScope.characterPixels(style: CustomizationState) {
    val hair = when (styleVariant(style.character, "HAIR_COLOR")) {
        1 -> Color(0xFF253139)
        2 -> gold
        3 -> Color(0xFF6583B2)
        else -> Color(0xFF795B43)
    }
    val shirt = when (styleVariant(style.character, "CLOTHES")) {
        1 -> Color(0xFF4F7184)
        2 -> gold
        else -> mint
    }
    val skin = Color(0xFFD9AD85)
    px(6, 1, 12, 14, ink)
    px(7, 4, 10, 10, skin)
    px(6, 1, 12, 4, hair)
    px(6, 4, 2, 5, hair)
    if (styleVariant(style.character, "HAIR") == 1) {
        px(5, 4, 3, 14, hair)
        px(16, 5, 3, 13, hair)
    }
    if (styleVariant(style.character, "HAIR") == 2) {
        px(4, 2, 3, 4, hair)
        px(17, 1, 3, 5, hair)
        px(8, 0, 7, 3, hair)
    }
    px(9, 8, 1, 2, ink)
    px(14, 8, 1, 2, ink)
    px(10, 12, 4, 1, Color(0xFFB57C65))
    px(5, 15, 14, 15, ink)
    px(6, 16, 12, 12, shirt)
    px(3, 17, 3, 10, skin)
    px(18, 17, 3, 10, skin)
    px(10, 16, 2, 11, pale)
    if (styleVariant(style.character, "CLOTHES") == 1) px(6, 20, 12, 2, gold)
    px(6, 29, 5, 9, Color(0xFF37515B))
    px(13, 29, 5, 9, Color(0xFF37515B))
    val shoes = if (styleVariant(style.character, "SHOES") == 1) pale else ink
    px(5, 36, 6, 3, shoes)
    px(13, 36, 6, 3, shoes)
    when (styleVariant(style.character, "HAT")) {
        1 -> {
            px(5, 0, 14, 3, Color(0xFF3F6777))
            px(13, 2, 8, 2, ink)
        }
        2 -> {
            px(5, 0, 14, 4, Color(0xFF887089))
            px(8, -2, 8, 3, Color(0xFF887089))
        }
    }
    when (styleVariant(style.character, "ACCESSORY")) {
        1 -> {
            px(7, 7, 5, 3, ink)
            px(13, 7, 5, 3, ink)
            px(12, 8, 1, 1, ink)
        }
        2 -> {
            px(17, 20, 5, 9, wood)
            px(7, 15, 2, 3, wood)
            px(9, 18, 8, 2, wood)
        }
    }
}

@Composable internal fun ApartmentOverlay(style: CustomizationState, modifier: Modifier) {
    Canvas(modifier) {
        val unit = size.width / 354
        translate(0f, (size.height - 202 * unit) / 2) {
            scale(unit, unit, Offset.Zero) {
                fun floor(x: Int, y: Int, w: Int, h: Int) {
                    px(x, y, w, h, Color(0xFFBDB88E))
                    for (line in y until y + h step 8) px(x, line, w, 1, Color(0xFFA9A681))
                }
                if (style.layout[0] != "bed_basic") floor(24, 120, 42, 55)
                if (style.layout[1] != "desk_basic") floor(124, 36, 48, 47)
                val positions =
                    listOf(25 to 120, 127 to 36, 73 to 125, 265 to 132, 309 to 130, 185 to 18)
                style.layout.toSortedMap().forEach { (slot, id) ->
                    if (id == "bed_basic" && slot == 0 || id == "desk_basic" && slot == 1) {
                        return@forEach
                    }
                    StyleCatalog.find(id)?.let { item ->
                        positions.getOrNull(slot)?.let { (x, y) ->
                            translate(x.toFloat(), y.toFloat()) { furniturePixels(item) }
                        }
                    }
                }
                if (style.character != CustomizationState().character) {
                    floor(232, 128, 24, 34)
                    translate(
                        233f,
                        129f
                    ) { scale(0.8f, 0.8f, Offset.Zero) { characterPixels(style) } }
                }
            }
        }
    }
}

@Composable internal fun FurnitureArtwork(item: StyleItem) {
    val description = styleName(item.id)
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = description }) {
        val unit = size.height / 58
        translate(center.x - 22 * unit, 2 * unit) {
            scale(unit, unit, Offset.Zero) { furniturePixels(item) }
        }
    }
}

private fun DrawScope.furniturePixels(item: StyleItem) {
    when (item.variant) {
        0, 1 -> {
            px(1, 2, 37, 49, wood)
            px(3, 5, 33, 43, ink)
            px(5, 7, 29, 13, pale)
            px(5, 22, 29, 24, if (item.variant == 1) Color(0xFF6D96B1) else mint)
            px(7, 25, 25, 2, pale)
            px(4, 48, 3, 5, ink)
            px(32, 48, 3, 5, ink)
            if (item.variant == 1) {
                px(7, 9, 10, 7, Color.White)
                px(22, 9, 10, 7, Color.White)
            }
        }
        2, 3, 4 -> {
            px(0, 16, 45, 5, wood)
            px(3, 21, 4, 20, ink)
            px(37, 21, 4, 20, ink)
            if (item.variant == 4) {
                px(9, 0, 28, 17, ink)
                px(11, 2, 24, 12, mint)
                px(19, 17, 6, 2, ink)
                px(8, 21, 28, 3, pale)
            } else {
                px(6, 12, 14, 4, pale)
                px(25, 9, 8, 7, if (item.variant == 3) gold else mint)
                if (item.variant == 3) {
                    px(32, 0, 3, 12, gold)
                    px(29, 0, 11, 4, gold)
                }
            }
        }
        5 -> {
            px(2, 0, 39, 27, ink)
            px(5, 3, 33, 20, Color(0xFF638FBD))
            px(9, 7, 24, 1, mint)
            px(9, 12, 17, 1, pale)
            px(3, 29, 38, 13, wood)
            px(6, 32, 31, 2, gold)
        }
        6 -> {
            px(2, 0, 36, 49, wood)
            px(4, 2, 32, 45, Color(0xFFC3AD78))
            px(19, 2, 1, 45, ink)
            px(15, 20, 2, 6, gold)
            px(23, 20, 2, 6, gold)
        }
        7 -> {
            px(14, 22, 17, 15, wood)
            px(12, 20, 21, 4, gold)
            px(21, 3, 3, 20, Color(0xFF3B6754))
            px(9, 7, 13, 6, mint)
            px(24, 2, 12, 6, mint)
            px(27, 11, 11, 6, Color(0xFF3B6754))
        }
        8 -> {
            px(21, 5, 3, 34, ink)
            px(11, 37, 23, 3, ink)
            px(8, 1, 29, 13, gold)
            px(11, 3, 23, 2, pale)
        }
        9 -> {
            px(3, 1, 33, 30, ink)
            px(5, 3, 29, 26, Color(0xFF497384))
            px(10, 8, 18, 2, gold)
            px(13, 11, 12, 12, mint)
            px(9, 24, 22, 2, gold)
        }
        10 -> {
            px(0, 13, 45, 18, Color(0xFF668F8E))
            px(3, 15, 39, 14, gold)
            px(6, 17, 33, 10, Color(0xFF668F8E))
            px(19, 19, 8, 6, pale)
        }
        else -> {
            px(5, 3, 29, 27, wood)
            px(8, 6, 23, 21, pale)
            px(19, 9, 2, 10, ink)
            px(19, 17, 8, 2, ink)
        }
    }
}

internal fun DrawScope.styledCar(id: String, customization: CustomizationState) {
    val parts = customization.cars[id].orEmpty()
    val color = bodyColor(id, customization)
    val wagon = id == "family-wagon"
    val sport = id == "sport-coupe"
    val left = if (wagon) 5 else if (sport) 9 else 13
    val width = if (wagon) 68 else if (sport) 63 else 54
    px(left, 15, width, 13, ink)
    px(left + 1, 15, width - 2, 10, color)
    px(left + 10, if (sport) 10 else 4, if (wagon) 42 else 27, if (sport) 9 else 16, ink)
    px(left + 12, if (sport) 11 else 5, if (wagon) 38 else 23, if (sport) 7 else 14, color)
    px(left + 14, if (sport) 12 else 7, 10, if (sport) 4 else 9, Color(0xFFB8DBD4))
    px(
        left + 27,
        if (sport) 12 else 7,
        if (wagon) 20 else 7,
        if (sport) 4 else 9,
        Color(0xFFB8DBD4)
    )
    px(left + 3, 20, width - 6, 1, pale)
    px(left + 2, 25, width - 4, 2, Color(0xFF3D555A))
    val rim = when (styleVariant(parts, "WHEELS")) {
        1 -> pale
        2 -> gold
        else -> Color(0xFF82989B)
    }
    for (x in listOf(left + 8, left + width - 17)) {
        px(x, 23, 11, 10, ink)
        px(x + 2, 25, 7, 6, rim)
        px(x + 4, 27, 3, 2, ink)
    }
    px(left, 19, 3, 4, Color(0xFFCF6A5B))
    px(left + width - 3, 17, 3, 5, gold)
    if (styleVariant(parts, "FRONT_BUMPER") > 0) {
        px(
            left + width - 1,
            24,
            5,
            4,
            if (styleVariant(parts, "FRONT_BUMPER") == 2) pale else ink
        )
    }
    if (styleVariant(parts, "REAR_BUMPER") > 0) {
        px(
            left - 3,
            24,
            5,
            4,
            if (styleVariant(parts, "REAR_BUMPER") == 2) pale else ink
        )
    }
    if (styleVariant(parts, "SPOILER") > 0) {
        val high = styleVariant(parts, "SPOILER") == 2
        px(left + 2, if (high) 7 else 11, 2, 7, ink)
        px(left - 2, if (high) 5 else 9, 13, 3, color)
    }
    if (styleVariant(parts, "CAR_DECOR") == 1) px(left + 4, 19, width - 8, 2, gold)
    if (styleVariant(parts, "CAR_DECOR") == 2) {
        px(left + width - 1, 12, 2, 5, ink)
        px(left + width - 2, 11, 5, 3, pale)
    }
}
