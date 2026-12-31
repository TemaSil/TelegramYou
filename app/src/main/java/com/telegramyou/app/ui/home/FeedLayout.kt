package com.telegramyou.app.ui.home

/** Coordinates relative to the available pane. Each slot includes its badge and hit area. */
internal data class FeedSlot(val x: Float, val y: Float, val size: Float)

private val single = listOf(FeedSlot(.05f, 0f, .90f))
private val full = listOf(FeedSlot(.01f, 0f, .98f))
private val pair = listOf(FeedSlot(0f, .12f, .55f), FeedSlot(.59f, 0f, .41f))
private val duet = listOf(FeedSlot(0f, 0f, .48f), FeedSlot(.52f, .20f, .48f))
private val orbit = listOf(FeedSlot(0f, 0f, .62f), FeedSlot(.66f, .28f, .34f))
private val trio = listOf(FeedSlot(0f, .10f, .58f), FeedSlot(.62f, 0f, .38f), FeedSlot(.63f, .42f, .34f))
private val cascade = listOf(FeedSlot(.02f, 0f, .38f), FeedSlot(.44f, .18f, .56f), FeedSlot(0f, .42f, .40f))
private fun List<FeedSlot>.mirror() = map { it.copy(x = (1f - it.x - it.size).coerceAtLeast(0f)) }

// Stable across typing updates and pagination. Avoid a run of identical pairs
// at the end of short folders, including the final partial cluster.
private val rhythm = listOf(trio, full, pair.mirror(), cascade, duet, single, orbit.mirror(),
    trio.mirror(), pair, full, cascade.mirror(), orbit, duet.mirror(), single)

internal fun feedSlots(pattern: Int, remaining: Int, largeText: Boolean = false): List<FeedSlot> {
    if (largeText) return single
    val slots = rhythm[pattern % rhythm.size]
    return when {
        remaining == 1 -> single
        slots.size > remaining -> if (pattern % 2 == 0) pair else duet
        else -> slots
    }
}
