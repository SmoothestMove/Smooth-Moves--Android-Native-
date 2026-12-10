package com.smoothmoves.app.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

object QrCodeEncoder {
    private const val QUIET_ZONE_MODULES = 4
    private const val DEFAULT_BITMAP_SIZE_PX = 512

    private val cache = object : LruCache<String, Bitmap>(64) {}

    fun encodePayloadBitmap(
        payload: String,
        sizePx: Int = DEFAULT_BITMAP_SIZE_PX,
    ): Bitmap {
        val cacheKey = "$payload:$sizePx"
        cache.get(cacheKey)?.let { return it }

        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to QUIET_ZONE_MODULES,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) {
                    AndroidColor.BLACK
                } else {
                    AndroidColor.WHITE
                }
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
        cache.put(cacheKey, bitmap)
        return bitmap
    }

    fun decodePayloadFromBitmap(bitmap: Bitmap): String? =
        runCatching {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val binary = BinaryBitmap(HybridBinarizer(source))
            QRCodeReader().decode(binary).text
        }.getOrNull()
}

@Composable
fun QrCodeImage(
    shortCode: String,
    modifier: Modifier = Modifier,
) {
    val payload = remember(shortCode) {
        if (Codes.isValidShortCode(shortCode)) QrPayload.format(shortCode) else "SM1-00000000"
    }
    val formattedCode = remember(shortCode) { Codes.formatShortCode(shortCode) }
    val imageBitmap = remember(payload) {
        QrCodeEncoder.encodePayloadBitmap(payload).asImageBitmap()
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Color.White,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Box(
            modifier = Modifier.padding(SmoothMovesSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = stringResource(R.string.qr_content_description, formattedCode),
                modifier = Modifier.size(SmoothMovesTargets.qrDisplaySize),
            )
        }
    }
}
