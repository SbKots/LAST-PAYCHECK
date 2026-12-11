package com.lastpaycheck.data.promo

import android.graphics.BitmapFactory
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.lastpaycheck.domain.repository.QrImageDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidQrImageDecoder : QrImageDecoder {
    override suspend fun decode(jpeg: ByteArray): String? = withContext(Dispatchers.Default) {
        if (jpeg.size !in 1..8_000_000) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1920) {
                inSampleSize *= 2
            }
        }
        val image = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
            ?: return@withContext null
        try {
            var width = image.width
            var height = image.height
            var pixels = IntArray(width * height)
            image.getPixels(pixels, 0, width, 0, 0, width, height)
            repeat(4) {
                val source = RGBLuminanceSource(width, height, pixels)
                for (inverted in listOf(false, true)) {
                    try {
                        val text = QRCodeReader().decode(
                            BinaryBitmap(
                                HybridBinarizer(if (inverted) source.invert() else source)
                            ),
                            mapOf(DecodeHintType.TRY_HARDER to true)
                        ).text
                        if (text.length <= 4096) return@withContext text
                    } catch (_: ReaderException) { }
                }
                val rotated = IntArray(pixels.size)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        rotated[(width - 1 - x) * height + y] = pixels[y * width + x]
                    }
                }
                pixels = rotated
                val oldWidth = width
                width = height
                height = oldWidth
            }
            null
        } finally {
            image.recycle()
        }
    }
}
