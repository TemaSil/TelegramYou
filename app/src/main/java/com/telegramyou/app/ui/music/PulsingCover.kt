package com.telegramyou.app.ui.music

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.telegramyou.app.ui.motion.LocalReduceMotion

/** Only the clip moves. The artwork and layout stay still. */
@Composable
fun Modifier.pulsingCover(
    corner: Dp,
    playing: Boolean,
    enabled: Boolean,
    beat: () -> Float,
    onWatched: (Boolean) -> Unit
): Modifier {
    val moving = enabled && !LocalReduceMotion.current
    val level = remember { mutableFloatStateOf(0f) }
    val phase = remember { mutableFloatStateOf(0f) }
    val currentBeat = rememberUpdatedState(beat)
    DisposableEffect(moving) {
        onWatched(moving)
        onDispose { onWatched(false) }
    }
    LaunchedEffect(moving, playing) {
        if (!moving) {
            level.floatValue = 0f
        } else if (!playing) {
            if (level.floatValue > 0f) {
                animate(level.floatValue, 0f, animationSpec = tween(320)) { value, _ -> level.floatValue = value }
            }
        } else {
            var previous = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    val ms = ((now - previous) / 1_000_000f).coerceIn(0f, 80f)
                    previous = now
                    level.floatValue = followCover(level.floatValue, currentBeat.value(), ms)
                    phase.floatValue = (phase.floatValue + ms / 6000f) % 3f
                }
            }
        }
    }
    val resting = remember(corner) { RoundedCornerShape(corner) }
    return graphicsLayer {
        val amount = level.floatValue
        shape = if (!moving || amount < 0.001f) resting else CoverShape(corner, amount, phase.floatValue)
        clip = true
    }
}

private class CoverShape(val corner: Dp, val level: Float, val phase: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = size.minDimension
        val base = with(density) { corner.toPx() }.coerceAtMost(side * 0.5f)
        val radius = base + (side * (0.15f + 0.065f * coverWeight(phase, 0)) - base).coerceAtLeast(0f) * level
        val broad = side * 0.032f * level * coverWeight(phase, 1)
        val twin = side * 0.022f * level * coverWeight(phase, 2)
        val path = Path()
        path.moveTo(radius, 0f)

        // Local x runs along the edge, y points inwards. Each quarter has
        // matching tangents at the joins and meets the corner horizontally.
        fun edge(x: Float, y: Float, dx: Float, dy: Float, length: Float) {
            fun curve(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) {
                path.cubicTo(x + dx * a - dy * b, y + dy * a + dx * b,
                    x + dx * c - dy * d, y + dy * c + dx * d,
                    x + dx * e - dy * f, y + dy * e + dx * f)
            }
            val q = (length - 2f * radius) / 4f
            val mid = broad / 2f + twin
            val tangent = broad / 4f
            fun quarter(i: Int, a: Float, b: Float, finish: Float) {
                val start = radius + i * q
                val end = start + q
                curve(start + q / 3f, a, end - q / 3f, b, end, finish)
            }
            quarter(0, 0f, mid - tangent, mid)
            quarter(1, mid + tangent, broad, broad)
            quarter(2, broad, mid + tangent, mid)
            quarter(3, mid - tangent, 0f, 0f)
            val inset = radius * 0.44771525f
            curve(length - inset, 0f, length, inset, length, radius)
        }
        edge(0f, 0f, 1f, 0f, size.width)
        edge(size.width, 0f, 0f, 1f, size.height)
        edge(size.width, size.height, -1f, 0f, size.width)
        edge(0f, size.height, 0f, -1f, size.height)
        path.close()
        return Outline.Generic(path)
    }
}
