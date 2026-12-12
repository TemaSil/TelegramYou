package com.telegramyou.app.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation
import com.telegramyou.app.media.MiniThumbnail

/** Fills the space around a fitted preview with a softened copy of the same frame. */
@Composable
internal fun BoxScope.MediaPreviewBackdrop(path: String?) {
    if (path == null) return
    val context = LocalContext.current
    val request = remember(context, path) {
        ImageRequest.Builder(context)
            .data(path)
            .size(48)
            .scale(Scale.FIT)
            .allowHardware(false)
            .transformations(PreviewBlur)
            .build()
    }
    Box(Modifier.matchParentSize().clipToBounds()) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = 0.14f))
            }
        )
    }
}

private object PreviewBlur : Transformation() {
    override val cacheKey: String = "telegramyou:preview-backdrop-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        val pixels = IntArray(width * height)
        input.getPixels(pixels, 0, width, 0, 0, width, height)
        val blurred = MiniThumbnail.blur(pixels, width, height, radius = 4)
        return Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888)
    }
}
