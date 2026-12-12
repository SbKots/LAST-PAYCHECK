package com.lastpaycheck.presentation.game

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.lastpaycheck.domain.model.CustomizationState

internal fun DrawScope.vehicleSideBody(id: String, style: CustomizationState) {
    val shape = carGeometry(id)
    val parts = style.cars[id].orEmpty()
    val paint = bodyColor(id, style)
    val ink = Color(0xFF24343F)
    val highlight = Color(0xFFE4DEBD)
    val glass = Color(0xFF94C5C6)
    val left = shape.left
    val width = shape.width
    val roofRows = when (id) {
        "family-wagon" -> listOf(
            14..43, 10..47, 7..49, 6..50, 5..51, 5..52, 5..53,
            5..54, 5..55, 5..56, 5..57, 5..58, 5..59
        )
        "sport-coupe" -> listOf(29..42, 25..45, 22..47, 19..49, 16..51, 13..53, 11..55, 9..57)
        else -> listOf(
            14..33, 11..36, 9..38, 8..40, 7..41, 7..42, 6..43, 6..44, 6..45, 6..46, 6..47
        )
    }
    px(left + 3, 14, width - 11, 3, ink)
    px(left + 1, 17, width - 4, 10, ink)
    px(left, 20, width, 6, ink)
    px(left + 2, 17, width - 6, 8, paint)
    px(left + 4, 15, width - 14, 8, paint)
    px(left + width - 10, 16, 6, 2, paint)
    px(left + width - 5, 18, 3, 5, paint)
    roofRows.forEachIndexed { row, span ->
        val y = shape.roof + row
        px(left + span.first, y, span.last - span.first + 1, 1, ink)
        if (row > 0) px(left + span.first + 1, y, span.last - span.first - 1, 1, paint)
        if (row >= 3 && y <= 13) {
            px(left + span.first + 3, y, span.last - span.first - 5, 1, glass)
            if (row == 3) px(left + span.first + 4, y, span.last - span.first - 7, 1, highlight)
            val pillar = if (id == "sport-coupe") 40 else if (id == "family-wagon") 37 else 29
            if (pillar in (span.first + 3)..(span.last - 3)) px(left + pillar, y, 2, 1, ink)
            if (id == "family-wagon" && 20 in span) px(left + 20, y, 2, 1, ink)
        }
    }
    px(left + 4, 16, width - 13, 1, highlight)
    px(left + 4, 24, width - 7, 2, Color(0xFF3B5459))
    val door = left + if (id == "sport-coupe") 41 else 32
    px(door, 17, 1, 7, ink)
    px(door - 5, 18, 4, 1, ink)
    if (id == "family-wagon") {
        px(left + 20, 17, 1, 7, ink)
        px(left + 15, 18, 4, 1, ink)
    }
    if (styleVariant(parts, "CAR_DECOR") == 1) px(left + 4, 21, width - 9, 2, highlight)
    val front = styleVariant(parts, "FRONT_BUMPER")
    val rear = styleVariant(parts, "REAR_BUMPER")
    if (front > 0) {
        px(left + width - 3, 23, 5, 3, if (front == 2) highlight else paint)
        px(left + width - 5, 26, 7, 1, ink)
    }
    if (rear > 0) {
        px(left - 1, 23, 5, 3, if (rear == 2) highlight else paint)
        px(left - 1, 26, 7, 1, ink)
    }
    val rim = when (styleVariant(parts, "WHEELS")) {
        1 -> Color(0xFFB7CFD2)
        2 -> Color(0xFFE6BE6A)
        else -> Color(0xFF82989B)
    }
    for (axle in listOf(shape.rearAxle, shape.frontAxle)) {
        val center = left + axle
        for (row in 0..10) {
            val half = when (row) {
                0, 10 -> 2
                1, 9 -> 4
                else -> 5
            }
            px(center - half, 21 + row, 2 * half + 1, 1, ink)
        }
        px(center - 2, 23, 5, 7, rim)
        px(center - 3, 25, 7, 3, rim)
        px(center - 1, 25, 3, 3, ink)
        if (styleVariant(parts, "WHEELS") == 1) {
            px(center, 23, 1, 7, highlight)
            px(center - 3, 26, 7, 1, highlight)
        }
    }
    px(left + 1, 18, 2, 4, Color(0xFFD66C5C))
    px(left + width - 5, 18, 4, 2, Color(0xFFF0D190))
    px(left + width - 8, 23, 7, 1, ink)
    val spoiler = styleVariant(parts, "SPOILER")
    if (spoiler > 0) {
        val height = if (spoiler == 2) 5 else 2
        val mount = shape.spoilerAnchor
        px(left + 6, mount - height, 1, height + 1, ink)
        px(left + 12, mount - height, 1, height + 1, ink)
        px(left + 2, mount - height - 1, 14, 2, paint)
        px(left + 3, mount - height - 1, 12, 1, highlight)
    }
    if (styleVariant(parts, "CAR_DECOR") == 2) {
        px(left + width - 7, 14, 1, 3, ink)
        px(left + width - 8, 13, 3, 1, highlight)
    }
}
