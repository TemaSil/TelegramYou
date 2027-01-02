package com.telegramyou.app.telegram.model

data class ChatSearchRequest(
    val chatId: Long,
    val query: String,
    val topicId: Int = 0,
    val threadId: Long = 0,
    val savedTopicId: Long = 0,
    val senderId: Long? = null,
    val cursor: Long = 0,
    val limit: Int = 50
) {
    /** Demo histories are oldest first. Like TDLib, the cursor names the next hit. */
    fun page(history: List<ChatMessage>): ChatSearchPage {
        val hits = history.asReversed().asSequence().filter {
            (topicId == 0 || it.topicId == topicId) &&
                (threadId == 0L || it.threadId == threadId) &&
                (savedTopicId == 0L || it.savedTopicId == savedTopicId) &&
                (senderId == null || it.senderId == senderId) &&
                (query.isBlank() || it.text.contains(query, ignoreCase = true))
        }.dropWhile { cursor != 0L && it.id != cursor }.take(limit + 1).toList()
        return ChatSearchPage(hits.take(limit), hits.getOrNull(limit)?.id ?: 0L)
    }
}

data class ChatSearchPage(val hits: List<ChatMessage>, val next: Long = 0L)

// Identity changes on each partial update, even when the visible prefix is identical.
class PartialRichMessage
data class FullRichMessage(val text: String, val blocks: List<RichBlock>)
