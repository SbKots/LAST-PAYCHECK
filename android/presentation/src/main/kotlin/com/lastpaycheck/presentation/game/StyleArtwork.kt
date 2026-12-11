package com.lastpaycheck.presentation.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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

private val pixelPaint = ThreadLocal.withInitial {
    androidx.compose.ui.graphics.Paint().apply { isAntiAlias = false }
}
internal fun DrawScope.px(x: Int, y: Int, w: Int, h: Int, color: Color) {
    val paint = checkNotNull(pixelPaint.get()).also { it.color = color }
    drawContext.canvas.drawRect(
        x.toFloat(),
        y.toFloat(),
        (x + w).toFloat(),
        (y + h).toFloat(),
        paint
    )
}
private val ink = Color(0xFF243B42)
private val wood = Color(0xFFA47B50)
private val gold = Color(0xFFE6BE6A)
private val mint = Color(0xFF65BAAA)
private val pale = Color(0xFFD4D7B3)

@Composable
internal fun ApartmentScene(
    style: CustomizationState,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    SectionScene({ ApartmentPreview(style, ApartmentMode.FRIDGE) }, content)
}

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
        val unit = (size.height / 64).coerceAtLeast(0.1f)
        translate(center.x - 16 * unit, 4 * unit) {
            scale(unit, unit, Offset.Zero) { characterPixels(style) }
        }
    }
}

@Composable internal fun ApartmentOverlay(
    style: CustomizationState,
    modifier: Modifier,
    mode: ApartmentMode = ApartmentMode.HOME
) {
    val description = stringResource(R.string.style_furniture)
    Canvas(modifier.semantics { contentDescription = description }) {
        drawRect(Color(0xFF435D58))
        val unit = minOf(size.width / 354, size.height / 202).coerceAtLeast(0.1f)
        translate((size.width - 354 * unit) / 2, (size.height - 202 * unit) / 2) {
            scale(unit, unit, Offset.Zero) {
                apartmentSurfaces(style)
                px(0, 120, 354, 5, ink)
                px(15, 17, 65, 69, wood)
                px(18, 20, 59, 63, pale)
                px(21, 23, 53, 56, Color(0xFF638FBD))
                px(46, 23, 3, 56, pale)
                px(21, 49, 53, 3, pale)
                px(32, 63, 12, 16, Color(0xFF497384))
                px(57, 55, 12, 24, Color(0xFF497384))
                px(293, 32, 43, 92, wood)
                px(297, 36, 35, 85, Color(0xFFC3AD78))
                px(301, 77, 3, 3, gold)
                px(264, 50, 26, 71, ink)
                px(266, 52, 22, 67, pale)
                px(266, 75, 22, 2, ink)
                px(269, 62, 2, 8, ink)
                px(269, 83, 2, 10, ink)
                px(185, 92, 67, 29, wood)
                px(183, 89, 71, 5, pale)
                px(189, 98, 26, 19, Color(0xFFC3AD78))
                px(221, 98, 27, 19, Color(0xFFC3AD78))
                px(192, 84, 19, 5, ink)
                px(195, 83, 13, 4, mint)
                px(201, 77, 2, 7, ink)
                val positions = apartmentPositions
                style.layout.toSortedMap().forEach { (slot, id) ->
                    StyleCatalog.find(id)?.let { item ->
                        positions.getOrNull(slot)?.let { (x, y) ->
                            translate(x.toFloat(), y.toFloat()) { furniturePixels(item) }
                        }
                    }
                }
                if (mode == ApartmentMode.SLEEP) {
                    val bed = sleepingBed(style)
                    if (bed != null) {
                        translate(bed.avatarX, bed.avatarY) {
                            scale(bed.avatarScale, bed.avatarScale, Offset.Zero) {
                                characterPixels(style, true)
                            }
                        }
                        px(
                            bed.x + 5,
                            bed.y + 24,
                            29,
                            22,
                            if (bed.variant == 1) Color(0xFF6D96B1) else mint
                        )
                        px(bed.x + 7, bed.y + 25, 25, 2, pale)
                    } else {
                        translate(231f, 136f) {
                            scale(0.65f, 0.65f, Offset.Zero) { characterPixels(style, true) }
                        }
                    }
                } else {
                    px(231, 173, 25, 2, Color(0xFF8C9876))
                    translate(if (mode == ApartmentMode.FRIDGE) 246f else 231f, 136f) {
                        scale(0.75f, 0.75f, Offset.Zero) { characterPixels(style) }
                    }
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
    vehicleSideBody(id, customization)
}

internal fun DrawScope.raceCar(
    id: String,
    style: CustomizationState,
    centerX: Int,
    braking: Boolean
) {
    val shape = carGeometry(id)
    val parts = style.cars[id].orEmpty()
    val color = bodyColor(id, style)
    val w = shape.topWidth
    val h = shape.topLength
    val x = centerX - w / 2
    val y = 158 - h
    val rim = if (styleVariant(parts, "WHEELS") == 2) gold else pale
    for (axle in listOf(y + 5, y + h - 8)) {
        px(x - 2, axle, 2, 5, ink)
        px(x + w, axle, 2, 5, ink)
        if (styleVariant(parts, "WHEELS") > 0) {
            px(x - 2, axle + 1, 1, 3, rim)
            px(x + w + 1, axle + 1, 1, 3, rim)
        }
    }
    for (row in 0 until h) {
        val inset = when {
            row < 2 -> 2
            row < 4 || row >= h - 2 -> 1
            else -> 0
        }
        px(x + inset, y + row, w - 2 * inset, 1, ink)
        if (row > 0 && row < h - 1) {
            px(x + inset + 1, y + row, w - 2 * inset - 2, 1, color)
        }
    }
    px(x + 2, y + 4, w - 4, 4, Color(0xFFACD6D1))
    px(x + 2, y + h - 9, w - 4, 4, Color(0xFF50787B))
    if (styleVariant(parts, "FRONT_BUMPER") > 0) px(x, y - 1, w, 2, color)
    if (styleVariant(parts, "REAR_BUMPER") > 0) px(x, y + h - 1, w, 2, color)
    if (styleVariant(parts, "SPOILER") > 0) {
        px(x + 2, y + h - 5, 1, 3, ink)
        px(x + w - 3, y + h - 5, 1, 3, ink)
        px(x - 1, y + h - 5, w + 2, 2, color)
    }
    if (styleVariant(parts, "CAR_DECOR") == 1) px(x + w / 2, y + 1, 1, h - 2, gold)
    px(x + 1, y + h - 3, 2, 2, Color(if (braking) 0xFFFF7761 else 0xFFAE5A50))
    px(x + w - 3, y + h - 3, 2, 2, Color(if (braking) 0xFFFF7761 else 0xFFAE5A50))
    px(x + 1, y + 1, 2, 2, pale)
    px(x + w - 3, y + 1, 2, 2, pale)
}
