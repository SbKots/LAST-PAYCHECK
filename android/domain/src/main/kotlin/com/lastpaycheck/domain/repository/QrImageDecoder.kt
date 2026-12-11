package com.lastpaycheck.domain.repository

interface QrImageDecoder {
    suspend fun decode(jpeg: ByteArray): String?
}
