package com.telegramyou.app.telegram.messages

data class NewsPosition(val chatId: Long, val messageId: Long, val date: Long)

data class NewsPost(
    val position: NewsPosition,
    val channel: String,
    val text: String,
    val photo: String? = null,
    val avatar: String? = null
)

enum class NewsAccess { Available, Unavailable, PremiumRequired }

interface NewsSource {
    suspend fun newsAccess(): NewsAccess = NewsAccess.Unavailable
    suspend fun newsPage(before: NewsPosition?, resume: Boolean): List<NewsPost> = emptyList()
    suspend fun markNewsRead(position: NewsPosition) {}
}
