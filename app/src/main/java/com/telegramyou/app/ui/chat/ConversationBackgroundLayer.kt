package com.telegramyou.app.ui.chat

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.telegramyou.app.TelegramYouApp
import com.telegramyou.app.telegram.model.ChatPreview
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Transparent while loading, so the local Appearance wallpaper remains visible. */
@Composable
internal fun ConversationBackgroundLayer(chat: ChatPreview?, allowDownload: Boolean) {
    if (!LocalChatStyle.current.telegramBackgrounds) return
    val bg = chat?.background ?: return
    val dim = if (MaterialTheme.colorScheme.surface.luminance() < .5f) bg.dimPercent / 100f else 0f
    if (bg.colors.isNotEmpty()) {
        val colors = remember(bg.colors) { bg.colors.map { Color(it or 0xFF000000.toInt()) } }
        Box(Modifier.fillMaxSize().drawWithCache {
            val angle = Math.toRadians(bg.rotation.toDouble())
            val axis = Offset(-sin(angle).toFloat(), cos(angle).toFloat())
            val radius = (abs(axis.x) * size.width + abs(axis.y) * size.height) / 2f
            val brush = if (colors.size > 1) Brush.linearGradient(
                colors, size.center - axis * radius, size.center + axis * radius
            ) else null
            onDrawBehind {
                if (brush == null) drawRect(colors.first()) else drawRect(brush)
                if (dim > 0) drawRect(Color.Black.copy(alpha = dim))
            }
        })
        if (bg.patternIntensity == null || bg.patternIntensity == 0) return
    }

    val id = bg.fileId ?: return
    // Do not reveal an intentionally blurred photo on platforms without RenderEffect.
    if (bg.blurred && Build.VERSION.SDK_INT < 31) return
    val context = LocalContext.current
    val repository = (context.applicationContext as? TelegramYouApp)?.telegramRepository ?: return
    key(repository, chat.id, id, bg.path, allowDownload) {
        val path by produceState<String?>(null) {
            val cached = withContext(Dispatchers.IO) { bg.path?.takeIf { File(it).isFile } }
            value = cached ?: if (allowDownload) {
                try {
                    repository.downloadFile(id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            } else null
        }
        val file = path
        if (file != null && bg.patternIntensity != null) {
            val mask by produceState<android.graphics.Bitmap?>(null, file) {
                value = withContext(Dispatchers.IO) { readPattern(File(file)) }
            }
            mask?.let { bitmap ->
                val intensity = (bg.patternIntensity ?: 0) / 100f
                val inverted = bg.inverted && MaterialTheme.colorScheme.surface.luminance() < .5f
                Box(Modifier.fillMaxSize().drawWithCache {
                    val shader = ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)
                    val scale = 360.dp.toPx() / bitmap.width
                    shader.setLocalMatrix(android.graphics.Matrix().apply { setScale(scale, scale) })
                    val brush = ShaderBrush(shader)
                    // In dark inverted patterns only the motif lets the fill through.
                    val filter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                        0f,0f,0f,0f,0f, 0f,0f,0f,0f,0f, 0f,0f,0f,0f,0f,
                        0f,0f,0f,if (inverted) -intensity else intensity,if (inverted) 255f else 0f
                    )))
                    onDrawBehind { drawRect(brush, colorFilter = filter) }
                })
            }
        } else if (file != null) {
            val request = remember(context, file, bg.blurred) {
                ImageRequest.Builder(context).data(File(file)).apply {
                    if (bg.blurred) size(450, 450)
                }.build()
            }
            val filter = remember(dim) {
                val light = 1f - dim
                if (dim > 0) ColorFilter.colorMatrix(ColorMatrix().apply {
                    setToScale(light, light, light, 1f)
                }) else null
            }
            AsyncImage(
                model = request, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = filter,
                modifier = Modifier.fillMaxSize().then(
                    if (bg.blurred) Modifier.blur(12.dp, BlurredEdgeTreatment.Rectangle) else Modifier
                )
            )
        }
    }
}
