package com.telegramyou.app.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicChatTest {
    @Test fun channelAndGroupIdsAreNotLocalQueues() {
        for (id in listOf(0L, -1L, -2L)) assertFalse(isMusicChat(id))
        for (id in listOf(101L, -9876L, -1001234567890L)) assertTrue(isMusicChat(id))
    }
}
