package com.lastpaycheck.presentation.game

internal data class CarGeometry(
    val left: Int,
    val width: Int,
    val roof: Int,
    val cabin: Int,
    val rearAxle: Int,
    val frontAxle: Int,
    val spoilerAnchor: Int,
    val topWidth: Int,
    val topLength: Int
)

internal fun carGeometry(id: String): CarGeometry = when (id) {
    "family-wagon" -> CarGeometry(4, 70, 3, 44, 11, 55, 6, 13, 27)
    "sport-coupe" -> CarGeometry(8, 64, 10, 28, 12, 51, 17, 12, 22)
    else -> CarGeometry(12, 56, 5, 29, 9, 44, 8, 11, 23)
}
