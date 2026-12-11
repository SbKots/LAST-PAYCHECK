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
    "family-wagon" -> CarGeometry(2, 78, 2, 49, 14, 63, 7, 12, 28)
    "sport-coupe" -> CarGeometry(5, 74, 7, 35, 15, 60, 16, 12, 24)
    else -> CarGeometry(10, 64, 4, 33, 12, 51, 8, 11, 23)
}
