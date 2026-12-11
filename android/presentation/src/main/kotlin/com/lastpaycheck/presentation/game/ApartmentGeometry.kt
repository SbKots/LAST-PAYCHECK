package com.lastpaycheck.presentation.game

import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.StyleCatalog

internal val apartmentPositions =
    listOf(25 to 128, 127 to 77, 80 to 132, 263 to 134, 310 to 139, 185 to 18)

internal data class BedPlacement(val slot: Int, val x: Int, val y: Int, val variant: Int) {
    val avatarX get() = x + 9f
    val avatarY get() = y + 5f
    val avatarScale get() = 0.65f
}

internal fun sleepingBed(style: CustomizationState): BedPlacement? = style.layout.entries
    .filter { it.value == "bed_basic" || it.value == "bed_comfort" }
    .sortedWith(
        compareByDescending<Map.Entry<Int, String>> { it.value == "bed_comfort" }
            .thenBy { it.key }
    )
    .firstNotNullOfOrNull { (slot, id) ->
        apartmentPositions.getOrNull(slot)?.let { (x, y) ->
            BedPlacement(slot, x, y, checkNotNull(StyleCatalog.find(id)).variant)
        }
    }
