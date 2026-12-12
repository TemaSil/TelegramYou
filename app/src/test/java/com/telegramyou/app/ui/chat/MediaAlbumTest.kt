package com.telegramyou.app.ui.chat

import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.telegram.model.VideoContent
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaAlbumTest {
    @Test fun mixedAlbumKeepsVideoInOrderAndLeavesUnsupportedMessagesVisible() {
        val video = ChatMessage(
            id = 1, chatId = 10, text = "Video", isOutgoing = false, timeLabel = "",
            contentType = MessageContentType.Video, albumId = 20, video = VideoContent()
        )
        val photo = video.copy(id = 2, contentType = MessageContentType.Photo, video = null)
        val secondPhoto = photo.copy(id = 3)
        val unreadableVideo = video.copy(id = 4, video = null)
        val standalonePhoto = photo.copy(id = 5, albumId = 30)
        val messages = listOf(video, photo, secondPhoto, unreadableVideo, standalonePhoto)

        val albums = mediaAlbumsByMessage(messages)

        assertEquals(setOf(1L, 2L, 3L), albums.keys)
        assertEquals(listOf(1L, 2L, 3L), albums[video.id]?.map { it.id })
    }
}
