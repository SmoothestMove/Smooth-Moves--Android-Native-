package com.smoothmoves.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.Box as DomainBox
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

object BoxPhotoCodec {
    private const val EXTERIOR_ICON_TARGET_PX = 160
    private const val CONTENTS_PHOTO_MAX_EDGE_PX = 720

    fun encodeExteriorIconBase64(source: Bitmap): String {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val cropX = (source.width - side) / 2
        val cropY = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, cropX, cropY, side, side)
        val scaled = if (side != EXTERIOR_ICON_TARGET_PX) {
            Bitmap.createScaledBitmap(cropped, EXTERIOR_ICON_TARGET_PX, EXTERIOR_ICON_TARGET_PX, true)
        } else {
            cropped
        }
        return compressToBoundedBase64(
            bitmap = scaled,
            initialQuality = 75,
            maxChars = DomainBox.MAX_ICON_BASE64_LENGTH,
        )
    }

    fun encodeContentsPhotoBase64(source: Bitmap): String {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val scaled = if (longest > CONTENTS_PHOTO_MAX_EDGE_PX) {
            val targetW = ((source.width * CONTENTS_PHOTO_MAX_EDGE_PX) / longest).coerceAtLeast(1)
            val targetH = ((source.height * CONTENTS_PHOTO_MAX_EDGE_PX) / longest).coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }
        return compressToBoundedBase64(
            bitmap = scaled,
            initialQuality = 75,
            maxChars = DomainBox.MAX_CONTENTS_PHOTO_BASE64_LENGTH,
        )
    }

    fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 1440) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }.getOrNull()

    fun decodeImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    private fun compressToBoundedBase64(
        bitmap: Bitmap,
        initialQuality: Int,
        maxChars: Int,
    ): String {
        var quality = initialQuality
        while (quality >= 25) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= maxChars) {
                return encoded
            }
            quality -= 15
        }
        val fallbackOut = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 20, fallbackOut)
        return Base64.encodeToString(fallbackOut.toByteArray(), Base64.NO_WRAP).take(maxChars)
    }
}

@Composable
fun BoxExteriorIconBadge(
    base64: String?,
    boxLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = SmoothMovesTargets.boxIconSize,
) {
    val decoded = remember(base64) { BoxPhotoCodec.decodeImageBitmap(base64) }
    Surface(
        modifier = modifier.size(size),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        if (decoded != null) {
            Image(
                bitmap = decoded,
                contentDescription = stringResource(R.string.box_icon_content_desc, boxLabel),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium),
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    painter = painterResource(SmoothMovesIcons.Box),
                    contentDescription = null,
                    modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
                )
            }
        }
    }
}

@Composable
fun BoxContentsImagePreview(
    base64: String?,
    boxLabel: String,
    modifier: Modifier = Modifier,
) {
    val decoded = remember(base64) { BoxPhotoCodec.decodeImageBitmap(base64) } ?: return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(SmoothMovesTargets.contentsPhotoHeight),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Image(
            bitmap = decoded,
            contentDescription = stringResource(R.string.box_contents_image_content_desc, boxLabel),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.medium),
        )
    }
}
