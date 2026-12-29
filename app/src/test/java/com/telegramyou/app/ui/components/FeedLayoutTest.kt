package com.telegramyou.app.ui.components

import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.FeedPreview
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedLayoutTest {
    private val chat = ChatPreview(1L, "Travel", "Hello", "12:30")

    @Test fun onlyEligibleCirclesReceiveRhythmicEmphasis() {
        assertEquals(true, liveFeedCandidate(chat, 0))
        assertEquals(false, liveFeedCandidate(chat, 1))
        val media = chat.copy(feedPreview = FeedPreview(photoPath = "cached"))
        assertEquals(true, liveFeedCandidate(media, 1))
        assertEquals(false, liveFeedCandidate(media.copy(draft = "Edit"), 1))
        assertEquals(false, liveFeedCandidate(chat.copy(lastMessage = "Story ".repeat(20)), 0))
    }

    @Test fun consecutiveMessagesVaryInSizeWithoutDependingOnAnimation() {
        val sizes = (0..4).map { feedDiameter(chat, it) }
        assertEquals(5, sizes.distinct().size)
        assertEquals(sizes, (0..4).map { feedDiameter(chat.copy(lastMessage = "Story ".repeat(20)), it) })
    }

    @Test fun typingKeepsTheAvatarStillAtTheSameSize() {
        val typing = chat.copy(isTyping = true)
        assertEquals(feedDiameter(chat, 0), feedDiameter(typing, 0))
        assertEquals(false, liveFeedCandidate(typing, 0))
        assertEquals(false, liveFeedCandidate(chat.copy(isSavedMessages = true), 0))
    }
}
