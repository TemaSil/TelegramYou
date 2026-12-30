package com.telegramyou.app.ui.news

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramyou.app.telegram.messages.NewsAccess
import com.telegramyou.app.telegram.messages.NewsPosition
import com.telegramyou.app.telegram.messages.NewsPost
import com.telegramyou.app.telegram.messages.NewsSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsState(
    val posts: List<NewsPost> = emptyList(),
    val access: NewsAccess? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val exhausted: Boolean = false,
    val generation: Int = 0,
    val readError: Boolean = false
)

class NewsViewModel(private val source: NewsSource) : ViewModel() {
    private val current = MutableStateFlow(NewsState())
    val state = current.asStateFlow()
    private var retry: () -> Unit = {}

    private val seen = hashSetOf<Pair<Long, Long>>()

    init { load() }

    fun retryPage() = retry()

    fun load(more: Boolean = false, resume: Boolean = false) {
        val old = current.value
        if (old.loading || more && (old.posts.isEmpty() || old.exhausted)) return
        retry = { load(more, resume) }
        current.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                val access = if (more) old.access else source.newsAccess()
                if (access != NewsAccess.Available) {
                    seen.clear()
                    current.value = NewsState(access = access)
                    return@launch
                }
                val previous = if (more) old.posts else emptyList()
                val page = source.newsPage(previous.lastOrNull()?.position, resume)
                // Message IDs are only unique within a channel. TDLib can repeat the boundary.
                // Keep the old page index intact if a refresh fails.
                if (!more) seen.clear()
                val fresh = page.filter { seen.add(it.position.chatId to it.position.messageId) }
                current.update {
                    it.copy(posts = previous + fresh, loading = false, access = access,
                        exhausted = fresh.isEmpty(), generation = if (more) old.generation else old.generation + 1)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                current.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    // Reading a preview or paging through results never marks the feed as read.
    fun opened(position: NewsPosition) {
        viewModelScope.launch {
            try {
                source.markNewsRead(position)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                current.update { it.copy(readError = true) }
            }
        }
    }

    fun dismissReadError() = current.update { it.copy(readError = false) }
}
