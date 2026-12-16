package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.MotionEvent
import kotlinx.coroutines.flow.Flow

/**
 * Platform-independent motion stream. Implementations must release the sensor listener when collection
 * is cancelled and report unavailable hardware as a value instead of crashing the game.
 */
interface MotionSensorSource {
    val available: Boolean
    fun observe(): Flow<MotionEvent>
}
