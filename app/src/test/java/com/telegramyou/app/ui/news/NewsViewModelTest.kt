package com.telegramyou.app.ui.news

import com.telegramyou.app.telegram.messages.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    private class Source(var access: NewsAccess = NewsAccess.Available) : NewsSource {
        val calls = mutableListOf<Pair<NewsPosition?, Boolean>>()
        var read: NewsPosition? = null
        var fail = false
        var posts = emptyList<NewsPost>()
        override suspend fun newsAccess() = access
        override suspend fun newsPage(before: NewsPosition?, resume: Boolean): List<NewsPost> {
            calls.add(before to resume)
            check(!fail)
            return posts
        }
        override suspend fun markNewsRead(position: NewsPosition) { read = position }
    }

    private fun post(chat: Long) = NewsPost(NewsPosition(chat, 5, 42), "Channel", "Post")

    @Test fun noRequestsWhenUnavailable() = runTest(dispatcher) {
        for (access in listOf(NewsAccess.Unavailable, NewsAccess.PremiumRequired)) {
            val source = Source(access)
            val model = NewsViewModel(source)
            runCurrent()
            assertEquals(access, model.state.value.access)
            assertTrue(source.calls.isEmpty())
        }
    }

    @Test fun pagingRetriesWithoutDroppingChannelsOrMarkingPreviewsRead() = runTest(dispatcher) {
        val source = Source().apply { posts = listOf(post(1)) }
        val model = NewsViewModel(source)
        runCurrent()
        source.fail = true
        model.load(more = true)
        model.load(more = true)
        runCurrent()
        assertTrue(model.state.value.failed)
        assertEquals(2, source.calls.size)
        assertEquals(listOf(post(1)), model.state.value.posts)
        source.posts = listOf(post(1), post(2))
        source.fail = false
        model.retryPage()
        runCurrent()
        assertEquals(post(1).position, source.calls.last().first)
        assertEquals(source.posts, model.state.value.posts)
        model.load(more = true)
        runCurrent()
        assertTrue(model.state.value.exhausted)
        assertNull(source.read)
        model.opened(post(2).position)
        model.load(resume = true)
        runCurrent()
        assertEquals(post(2).position, source.read)
        assertTrue(source.calls.last().second)
    }

    @Test fun failedRefreshKeepsTheIndexAndSuccessfulRefreshReplacesIt() = runTest(dispatcher) {
        val source = Source().apply { posts = listOf(post(1), post(2)) }
        val model = NewsViewModel(source)
        runCurrent()
        source.fail = true
        model.load()
        runCurrent()
        assertTrue(model.state.value.failed)
        source.fail = false
        source.posts = listOf(post(2), post(3), post(3))
        model.load(more = true)
        runCurrent()
        assertEquals(listOf(post(1), post(2), post(3)), model.state.value.posts)
        model.load(resume = true)
        runCurrent()
        assertEquals(listOf(post(2), post(3)), model.state.value.posts)
        assertEquals(null to true, source.calls.last())
    }
}
