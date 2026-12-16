package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.CameraResult

/**
 * Camera capability boundary used by warehouse UI. Permission and lifecycle are owned by the platform
 * adapter; domain code must not retain an Android camera or Activity.
 */
interface WorkCameraSource {
    val available: Boolean
    suspend fun capture(): CameraResult
}
