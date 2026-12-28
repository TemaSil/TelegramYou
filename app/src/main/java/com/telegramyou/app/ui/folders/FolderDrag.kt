package com.telegramyou.app.ui.folders

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Row centres in content coordinates. Labels may wrap at large font sizes. */
internal fun folderDestination(heights: List<Int>, gap: Int, from: Int, delta: Float): Int {
    if (from !in heights.indices || heights.any { it <= 0 }) return from
    var boundary = (heights[from] + gap) / 2f
    var to = from
    val step = if (delta > 0) 1 else -1
    while (to + step in heights.indices && kotlin.math.abs(delta) >= boundary) {
        to += step
        boundary += heights[to] + gap
    }
    return to
}

private class FolderDrag(val index: Int, val scrollStart: Int, startY: Float) {
    var pointerY by mutableFloatStateOf(startY)
    var motion by mutableFloatStateOf(0f)
}

/** The list stays in server order until drop. Only the drawn positions move. */
@Composable
internal fun folderDragModifiers(ids: List<Int>, scroll: ScrollState, move: (Int, Int) -> Unit): Pair<Modifier, List<Modifier>> {
    val haptics = LocalHapticFeedback.current
    val gap = with(LocalDensity.current) { 2.dp.roundToPx() }
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    val heights = remember(ids) { List(ids.size) { mutableIntStateOf(0) } }
    val tops = remember(ids) { FloatArray(ids.size) }
    var viewport by remember { mutableFloatStateOf(0f) }
    var active by remember(ids) { mutableStateOf<FolderDrag?>(null) }
    val onMove by rememberUpdatedState(move)
    fun FolderDrag.offset() = motion + (scroll.value - scrollStart)
    fun FolderDrag.target() = folderDestination(heights.map { it.intValue }, gap, index, offset())
    val destination by remember(ids, gap, scroll) { derivedStateOf { active?.target() } }
    LaunchedEffect(active) {
        val drag = active ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val y = drag.pointerY - viewport
            val speed = when {
                y < edge -> y - edge
                y > scroll.viewportSize - edge -> y - scroll.viewportSize + edge
                else -> 0f
            }
            if (speed != 0f) scroll.scrollBy(speed.coerceIn(-edge, edge) * .16f)
        }
    }
    val bounds = Modifier.onGloballyPositioned { viewport = it.positionInWindow().y }
    return bounds to ids.mapIndexed { i, id ->
        if (ids.size < 2) return@mapIndexed Modifier
        Modifier.onSizeChanged { heights[i].intValue = it.height }
            .onGloballyPositioned { tops[i] = it.positionInWindow().y }
            .zIndex(if (active?.index == i) 1f else 0f)
            .pointerInput(ids, gap) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        active = FolderDrag(i, scroll.value, tops[i] + it.y)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragCancel = { active = null },
                    onDragEnd = {
                        val target = active?.target() ?: i
                        active = null
                        if (target != i) onMove(id, target - i)
                    }
                ) { change, amount ->
                    change.consume()
                    active?.let {
                        it.motion += amount.y
                        it.pointerY += amount.y
                    }
                }
            }
            .graphicsLayer {
                val drag = active
                translationY = if (drag == null) 0f else {
                    val target = destination ?: drag.index
                    val stride = (heights[drag.index].intValue + gap).toFloat()
                    when {
                        i == drag.index -> drag.offset()
                        i > drag.index && i <= target -> -stride
                        i < drag.index && i >= target -> stride
                        else -> 0f
                    }
                }
                shadowElevation = if (drag?.index == i) 6.dp.toPx() else 0f
            }
    }
}
