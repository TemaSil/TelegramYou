package com.telegramyou.app.ui.home

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Rotate only the mask. Faces and captions stay upright.
internal object Diagonal : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        outline(size, layoutDirection, 1f)

    fun outline(size: Size, layoutDirection: LayoutDirection, progress: Float): Outline {
        val radius = size.minDimension * (.5f - .19f * progress)
        val halfLength = radius + (size.minDimension / 2 - radius) * 1.4142136f
        val path = Path().apply {
            addRoundRect(RoundRect(-radius, -halfLength, radius, halfLength, CornerRadius(radius)))
            transform(Matrix().apply {
                translate(size.width / 2, size.height / 2)
                scale(size.width / size.minDimension, size.height / size.minDimension)
                rotateZ(if (layoutDirection == LayoutDirection.Ltr) 45f else -45f)
            })
        }
        return Outline.Generic(path)
    }
}

internal val SoftTile = RoundedCornerShape(28)

internal class FeedOrigin {
    var chatId: Long? = null
    var mask: Shape = CircleShape
}
internal val LocalFeedOrigin = staticCompositionLocalOf<FeedOrigin?> { null }

// Both shared overlays use the same end radius, even for a wide or tall avatar.
internal class FeedMask(private val height: Dp, private val shape: Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val target = with(density) { height.toPx() }
        val t = (1f - (size.height - target) / target.coerceAtLeast(1f)).coerceIn(0f, 1f)
        if (shape == Diagonal && t >= .75f && size.minDimension > 0f) {
            return Diagonal.outline(size, layoutDirection, (t - .75f) * 4f)
        }
        val end = size.minDimension * if (shape == SoftTile) .28f else .5f
        val start = with(density) { 20.dp.toPx() }.coerceAtMost(end)
        val fraction = if (shape == Diagonal) t / .75f else t
        val r = start + (end - start) * fraction * fraction * (3 - 2 * fraction)
        if (shape == Diagonal) {
            val rx = r * (1f + fraction * (size.width / size.minDimension.coerceAtLeast(1f) - 1f))
            val ry = r * (1f + fraction * (size.height / size.minDimension.coerceAtLeast(1f) - 1f))
            return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rx, ry)))
        }
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r)))
    }
}
