package com.telegramyou.app.ui.home

/** Coordinates relative to the available pane. Each slot includes its badge and hit area. */
internal data class FeedSlot(val x: Float, val y: Float, val size: Float)

private val single = listOf(FeedSlot(.05f, 0f, .90f))
private val pair = listOf(FeedSlot(0f, .12f, .55f), FeedSlot(.59f, 0f, .41f))
private val trio = listOf(FeedSlot(0f, .10f, .58f), FeedSlot(.62f, 0f, .38f), FeedSlot(.63f, .42f, .34f))
private fun List<FeedSlot>.mirror() = map { it.copy(x = (1f - it.x - it.size).coerceAtLeast(0f)) }
private val rhythm = listOf(trio, single, pair.mirror(), trio.mirror(), pair, single, pair.mirror())

internal fun feedSlots(pattern: Int, remaining: Int, largeText: Boolean = false): List<FeedSlot> {
    if (largeText) return single
    val slots = rhythm[pattern % rhythm.size]
    return when {
        remaining == 1 -> single
        slots.size > remaining -> pair
        else -> slots
    }
}
