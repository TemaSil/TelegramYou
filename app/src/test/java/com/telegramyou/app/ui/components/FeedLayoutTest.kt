package com.telegramyou.app.ui.components

import com.telegramyou.app.ui.home.feedSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedLayoutTest {
    @Test fun largeTextUsesTheFullPaneForEveryBadge() {
        for (index in 0..12) assertTrue(feedSlots(index, 20, largeText = true).single().size >= .9f)
    }

    @Test fun everyChatHasOneNonOverlappingTarget() {
        for (total in 1..100) {
            var remaining = total
            var pattern = 0
            while (remaining > 0) {
                val slots = feedSlots(pattern++, remaining)
                assertTrue(slots.size in 1..remaining)
                slots.forEachIndexed { index, a ->
                    assertTrue(a.x >= 0 && a.x + a.size <= 1.00001f && a.y >= 0 && a.size >= .34f)
                    for (b in slots.drop(index + 1)) {
                        assertTrue(a.x + a.size <= b.x || b.x + b.size <= a.x ||
                            a.y + a.height <= b.y || b.y + b.height <= a.y)
                    }
                }
                remaining -= slots.size
            }
            assertEquals(0, remaining)
        }
    }

    @Test fun alternatesPortraitLandscapeAndDistinctMasks() {
        val slots = (0..13).flatMap { feedSlots(it, 50) }
        assertTrue(slots.any { it.size > .9f && it.height < .7f })
        assertTrue(slots.any { it.height > it.size * 1.25f })
        assertTrue(slots.map { it.shape }.distinct().size >= 3)
    }

    @Test fun mixesFullWidthPicturesWithPairsAndClusters() {
        assertEquals(setOf(1, 2, 3), (0..6).map { feedSlots(it, 20).size }.toSet())
        assertTrue(feedSlots(1, 10).single().size >= .9f)
    }

    @Test fun consecutiveGroupsChangeSilhouetteIncludingShortFolders() {
        assertTrue((0..13).map { feedSlots(it, 30) }.distinct().size >= 12)
        for (total in 2..80) {
            var remaining = total
            var pattern = 0
            var previous = emptyList<com.telegramyou.app.ui.home.FeedSlot>()
            while (remaining > 0) {
                val next = feedSlots(pattern++, remaining)
                assertTrue(next != previous || next.size == 1)
                remaining -= next.size
                previous = next
            }
        }
    }
}
