package com.telegramyou.app.ui.chat

import com.telegramyou.app.telegram.model.ChatSearchPage
import com.telegramyou.app.telegram.model.ChatSearchRequest
import com.telegramyou.app.telegram.model.FullRichMessage
import com.telegramyou.app.telegram.model.PartialRichMessage
import com.telegramyou.app.telegram.model.TelegramUser
import com.telegramyou.app.telegram.model.VideoContent
import com.telegramyou.app.telegram.model.GifItem
import androidx.lifecycle.SavedStateHandle
import com.telegramyou.app.navigation.Route
import com.telegramyou.app.telegram.FakeTelegramClient
import com.telegramyou.app.telegram.TelegramRepository
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.MessagePermissions
import com.telegramyou.app.telegram.model.MessageUpdate
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.MessageReaction
import com.telegramyou.app.telegram.model.ButtonAction
import com.telegramyou.app.telegram.model.CallbackAnswer
import com.telegramyou.app.telegram.model.InlineButton
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.telegram.model.PollContent
import com.telegramyou.app.telegram.model.PollOption
import com.telegramyou.app.telegram.model.ReplyKey
import com.telegramyou.app.telegram.model.ReplyKeyboard
import com.telegramyou.app.telegram.model.PollDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @Test fun historyReusesUnfilteredListAcrossDraftChanges() {
        val rows = listOf(message(1), message(2))
        val state = ChatUiState(detachedWindow = rows)
        org.junit.Assert.assertSame(rows, state.history.visible())
        assertEquals(state.history, state.copy(draft = "hi").history)
        val post = message(3)
        val thread = state.copy(threadPost = listOf(post, rows.first()), hasMoreOlder = false)
        assertEquals(listOf(post) + rows, thread.history.visible())
        assertEquals(rows, thread.copy(hasMoreOlder = true).history.visible())
    }


    /**
     * Held rather than created inline, so a test that has to advance virtual
     * time can share this scheduler. Without that, the debounce inside the
     * ViewModel runs on one clock and `advanceUntilIdle` moves another.
     */
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun installDispatcher() {
        // viewModelScope is Dispatchers.Main, which the JVM has no notion of.
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun removeDispatcher() = Dispatchers.resetMain()

    private fun message(id: Long, text: String = "m$id") = ChatMessage(
        id = id,
        chatId = CHAT_ID,
        text = text,
        isOutgoing = false,
        timeLabel = "",
        date = id
    )

    private fun viewModel(
        window: List<ChatMessage>,
        vararg olderPages: List<ChatMessage>
    ): Pair<ChatViewModel, FakeTelegramClient> {
        val client = FakeTelegramClient(window, olderPages.toMutableList())
        val vm = ChatViewModel(
            repository = TelegramRepository(client),
            savedStateHandle = SavedStateHandle(mapOf(Route.Chat.ARG_CHAT_ID to CHAT_ID))
        )
        return vm to client
    }

    @Test
    fun `an old unread target is marked only when its scroll completes`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.unreadTarget = 5
        client.aroundPage = listOf(message(4), message(5), message(6))

        vm.onNextUnread(reactions = true)
        advanceUntilIdle()

        assertEquals(5L, client.lastAroundId)
        assertEquals(5L, vm.uiState.value.scrollTarget)
        assertTrue(client.seenUnreadTargets.isEmpty())

        vm.onScrollTargetReached(10)
        assertEquals(5L, vm.uiState.value.scrollTarget)
        assertTrue(client.seenUnreadTargets.isEmpty())

        vm.onScrollTargetReached(5)
        vm.onScrollTargetReached(5)
        advanceUntilIdle()

        assertNull(vm.uiState.value.scrollTarget)
        assertEquals(listOf(5L), client.seenUnreadTargets)
    }

    @Test
    fun `a missing unread target leaves the chat in place and stays unread`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.unreadTarget = 5
        client.aroundPage = listOf(message(4), message(6))

        vm.onNextUnread(reactions = false)
        advanceUntilIdle()

        assertNull(vm.uiState.value.scrollTarget)
        assertEquals(listOf(10L), vm.uiState.value.messages.map { it.id })
        assertTrue(client.seenUnreadTargets.isEmpty())
        assertTrue(vm.uiState.value.errorMessage?.isNotBlank() == true)
    }

    @Test
    fun `a message that arrives is appended to the window`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()

        client.deliver(message(11, "arrived"))
        advanceUntilIdle()

        assertEquals(listOf(10L, 11L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `the same message arriving twice is drawn once`() = runTest {
        // TDLib repeats an update after a reconnect, and a duplicate message
        // is worse than a late one.
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()

        client.deliver(message(11))
        client.deliver(message(11))
        advanceUntilIdle()

        assertEquals(listOf(10L, 11L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `a message for another chat is ignored`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()

        client.deliver(message(11).copy(chatId = CHAT_ID + 1))
        advanceUntilIdle()

        assertEquals(listOf(10L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `older pages arrive before the opening window, oldest first`() = runTest {
        val (vm, _) = viewModel(
            listOf(message(10), message(11)),
            listOf(message(8), message(9))
        )

        vm.onLoadOlder()

        assertEquals(listOf(8L, 9L, 10L, 11L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `each page is asked for from the oldest message held`() = runTest {
        val (vm, client) = viewModel(
            listOf(message(10)),
            listOf(message(8), message(9)),
            listOf(message(6), message(7))
        )

        vm.onLoadOlder()
        assertEquals(10L, client.lastLoadOlderBefore)

        vm.onLoadOlder()
        assertEquals("the second page starts from the page before it, not from the window",
            8L, client.lastLoadOlderBefore)
        assertEquals(listOf(6L, 7L, 8L, 9L, 10L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `an empty page ends the history and stops further requests`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))

        vm.onLoadOlder()
        assertFalse(vm.uiState.value.hasMoreOlder)
        assertEquals(1, client.loadOlderCount)

        // A list sitting at the top asks on every frame; the guard is the only
        // thing between that and a request per frame, forever.
        repeat(5) { vm.onLoadOlder() }
        assertEquals(1, client.loadOlderCount)
    }

    @Test
    fun `nothing is asked for before the first window arrives`() = runTest {
        val (vm, client) = viewModel(emptyList())

        vm.onLoadOlder()

        assertEquals("there is no oldest message to page back from", 0, client.loadOlderCount)
        assertTrue(vm.uiState.value.hasMoreOlder)
    }

    @Test
    fun `a delayed date lookup cannot overwrite a more recent jump`() = runTest(mainDispatcher.scheduler) {
        val (vm, client) = viewModel(listOf(message(10), message(11)))
        advanceUntilIdle()
        client.dateResult = { kotlinx.coroutines.delay(500); 10L }
        vm.onJumpToDate(1L)
        vm.onJumpToMessage(11L)
        advanceUntilIdle()
        assertEquals(11L, vm.uiState.value.scrollTarget)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `jumping to a message already loaded only scrolls to it`() = runTest {
        val (vm, client) = viewModel((10L..20L).map { message(it) })
        advanceUntilIdle()

        vm.onJumpToMessage(12)
        advanceUntilIdle()

        assertNull("nothing had to be fetched", client.lastAroundId)
        assertEquals(12L, vm.uiState.value.scrollTarget)
        assertFalse(vm.uiState.value.isDetached)
    }

    @Test
    fun `jumping to an old message shows the history around it`() = runTest {
        val (vm, client) = viewModel((100L..110L).map { message(it) })
        advanceUntilIdle()
        client.aroundPage = (40L..60L).map { message(it) }

        vm.onJumpToMessage(50)
        // Lit at once — and, below, no longer once its moment has passed:
        // runTest shares Main's scheduler, so advancing runs out the timer.
        assertEquals(50L, vm.uiState.value.highlightedId)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(50L, client.lastAroundId)
        assertTrue(state.isDetached)
        assertEquals((40L..60L).toList(), state.messages.map { it.id })
        assertEquals(50L, state.scrollTarget)
        assertNull("the highlight fades", state.highlightedId)
    }

    @Test
    fun `newer pages carry a detached stretch forward until it rejoins the latest`() = runTest {
        val (vm, client) = viewModel((100L..110L).map { message(it) })
        advanceUntilIdle()
        client.aroundPage = (40L..60L).map { message(it) }
        vm.onJumpToMessage(50)
        advanceUntilIdle()

        client.newerPages += (61L..80L).map { message(it) }
        vm.onLoadNewer()
        advanceUntilIdle()
        assertEquals(60L, client.lastNewerAfter)
        assertTrue("still short of the latest", vm.uiState.value.isDetached)

        // The next page reaches into the window the chat opened with.
        client.newerPages += (81L..105L).map { message(it) }
        vm.onLoadNewer()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse("met the latest messages, so one conversation again", state.isDetached)
        assertEquals((40L..110L).toList(), state.messages.map { it.id })
    }

    @Test
    fun `back to the latest drops the stretch rather than paging through it`() = runTest {
        val (vm, client) = viewModel((100L..110L).map { message(it) })
        advanceUntilIdle()
        client.aroundPage = (40L..60L).map { message(it) }
        vm.onJumpToMessage(50)
        advanceUntilIdle()

        vm.onJumpToLatest()

        val state = vm.uiState.value
        assertFalse(state.isDetached)
        assertEquals((100L..110L).toList(), state.messages.map { it.id })
        assertTrue(state.hasMoreOlder)
        assertEquals("landing on the newest message", 110L, state.scrollTarget)
    }

    @Test
    fun `a missing reply reports only its own target and a retry clears it`() = runTest {
        val (vm, client) = viewModel(listOf(message(100)))
        advanceUntilIdle()
        client.aroundPage = listOf(message(49), message(51))
        vm.onJumpToMessage(50)
        advanceUntilIdle()
        assertEquals(50L, vm.uiState.value.failedJumpId)
        assertFalse(vm.uiState.value.isDetached)
        vm.onJumpToMessage(100)
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.failedJumpId)
        assertEquals(100L, vm.uiState.value.scrollTarget)
    }

    @Test
    fun `a message arriving while away from the latest waits there`() = runTest {
        val (vm, client) = viewModel((100L..110L).map { message(it) })
        advanceUntilIdle()
        client.aroundPage = (40L..60L).map { message(it) }
        vm.onJumpToMessage(50)
        advanceUntilIdle()

        client.deliver(message(111, "arrived"))
        advanceUntilIdle()
        assertTrue(
            "not dropped into the middle of the past",
            vm.uiState.value.messages.none { it.id == 111L }
        )

        vm.onJumpToLatest()
        assertEquals(111L, vm.uiState.value.messages.last().id)
    }

    @Test
    fun `sending from a stretch of the past goes back to the latest`() = runTest {
        val (vm, client) = viewModel((100L..110L).map { message(it) })
        advanceUntilIdle()
        client.aroundPage = (40L..60L).map { message(it) }
        vm.onJumpToMessage(50)
        advanceUntilIdle()

        vm.onDraftChange("hello")
        vm.onSend()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isDetached)
    }

    @Test
    fun `sending keeps what was paged in`() = runTest {
        val (vm, client) = viewModel(
            listOf(message(10)),
            listOf(message(9))
        )
        vm.onLoadOlder()
        val opened = client.openChatCount

        vm.onDraftChange("hello")
        vm.onSend()

        // Nothing is fetched again: the history scrolled back through is
        // still there, and the list has nothing to jump over.
        assertEquals(opened, client.openChatCount)
        assertEquals(listOf(9L, 10L), vm.uiState.value.messages.map { it.id })
        assertEquals(listOf("hello"), client.sentTexts)
        assertEquals("", vm.uiState.value.draft)

        // The message itself arrives the way every message does.
        client.deliver(message(11, "hello").copy(isOutgoing = true))
        assertEquals(listOf(9L, 10L, 11L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `a refused send puts the draft back and says why`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.failWith = TdLibLikeException("Too Many Requests: retry after 17")

        vm.onDraftChange("hello")
        vm.onReplyTo(message(10))
        vm.onSend()

        assertEquals("hello", vm.uiState.value.draft)
        assertEquals(10L, vm.uiState.value.replyTo?.id)
        assertEquals(
            "Could not send: Too Many Requests: retry after 17",
            vm.uiState.value.errorMessage
        )

        vm.onErrorShown()
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `a confirmed send moves the message to its real id`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.deliver(message(9_000_001, "hi").copy(isOutgoing = true))
        vm.onReplyTo(message(9_000_001, "hi"))

        client.announce(MessageUpdate.Replaced(9_000_001, message(11, "hi")))

        assertEquals(listOf(10L, 11L), vm.uiState.value.messages.map { it.id })
        assertEquals(
            "the banner follows the message, or the reply would aim at nothing",
            11L,
            vm.uiState.value.replyTo?.id
        )
    }

    @Test
    fun `deleting takes the message off at once, and a refusal brings the window back`() =
        runTest {
            val (vm, client) = viewModel(listOf(message(10), message(11)))

            client.failWith = TdLibLikeException("MESSAGE_DELETE_FORBIDDEN")
            val opened = client.openChatCount
            vm.onDeleteConfirmed(message(11), forEveryone = true)

            assertEquals("the server's copy is fetched again", opened + 1, client.openChatCount)
            assertEquals(listOf(10L, 11L), vm.uiState.value.messages.map { it.id })
            assertEquals(
                "Could not delete: Message delete forbidden",
                vm.uiState.value.errorMessage
            )

            client.failWith = null
            vm.onDeleteConfirmed(message(11), forEveryone = true)
            assertEquals(listOf(10L), vm.uiState.value.messages.map { it.id })
        }

    @Test
    fun `reacting redraws the message before the client is told`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11)))

        vm.onReactionToggled(message(10), "🔥")

        val reacted = vm.uiState.value.messages.first { it.id == 10L }
        assertEquals(
            listOf(MessageReaction("🔥", count = 1, isChosen = true)),
            reacted.reactions
        )
        assertEquals(
            "the other message is left alone",
            emptyList<MessageReaction>(),
            vm.uiState.value.messages.first { it.id == 11L }.reactions
        )
        assertEquals(listOf(Triple(CHAT_ID, 10L, "🔥")), client.reactionCalls)
    }

    @Test
    fun `reacting to a message paged in updates it where it lives`() = runTest {
        val (vm, _) = viewModel(listOf(message(10)), listOf(message(9)))
        vm.onLoadOlder()

        vm.onReactionToggled(message(9), "👍")

        // The older page is a separate list from the opening window, and a
        // caller holding a message has no reason to know which one it is in.
        assertEquals(
            listOf(MessageReaction("👍", count = 1, isChosen = true)),
            vm.uiState.value.messages.first { it.id == 9L }.reactions
        )
    }

    @Test
    fun `picking a reaction closes the picker`() = runTest {
        val (vm, _) = viewModel(listOf(message(10)))

        vm.onReactionsRequested(message(10))
        assertEquals(10L, vm.uiState.value.reactingTo?.id)

        vm.onReactionToggled(message(10), "🔥")
        assertEquals(null, vm.uiState.value.reactingTo)
    }

    @Test
    fun `opening a chat asks what it permits`() = runTest {
        val (vm, _) = viewModel(listOf(message(10)))

        assertEquals(listOf("👍", "🔥"), vm.uiState.value.availableReactions)
    }

    @Test
    fun `selecting and deselecting raises and lowers the toolbar`() = runTest {
        val (vm, _) = viewModel(listOf(message(10), message(11)))

        vm.onSelectionToggled(message(10))
        assertTrue(vm.uiState.value.selection.isActive)
        assertEquals(listOf(10L), vm.uiState.value.selectedMessages.map { it.id })

        vm.onSelectionToggled(message(10))
        assertFalse(vm.uiState.value.selection.isActive)
    }

    @Test
    fun `deleting a selection removes every message in it`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11), message(12)))
        vm.onSelectionToggled(message(10))
        vm.onSelectionToggled(message(12))

        vm.onSelectionDeleted(forEveryone = false)

        assertEquals(listOf(10L, 12L), client.deletedIds)
        assertFalse("the toolbar goes as the messages do",
            vm.uiState.value.selection.isActive)
    }

    @Test
    fun `a chat on screen is marked read once per newer message`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11)))
        val reads = { client.chatCalls.count { it == "markChatRead:$CHAT_ID" } }

        vm.onSeen()
        vm.onSeen()
        assertEquals("once for what is on screen, however often it is looked at", 1, reads())

        client.deliver(message(12))
        vm.onSeen()
        assertEquals("again for the message that arrived", 2, reads())

        client.deliver(message(13).copy(isOutgoing = true))
        vm.onSeen()
        assertEquals("our own message is not something to read", 2, reads())
    }

    @Test
    fun `the chat is held open from the first moment`() = runTest {
        val (_, client) = viewModel(listOf(message(10)))

        assertEquals(1, client.chatCalls.count { it == "retainChat:$CHAT_ID" })
    }

    @Test
    fun `a selected message deleted elsewhere drops out of the selection`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11)))
        vm.onSelectionToggled(message(10))
        vm.onSelectionToggled(message(11))

        // Someone else deleted 11, and the server says so.
        client.announce(MessageUpdate.Deleted(CHAT_ID, setOf(11L)))

        assertEquals(setOf(10L), vm.uiState.value.selection.ids)
        assertEquals(listOf(10L), vm.uiState.value.messages.map { it.id })
    }

    @Test
    fun `an edit from another device is drawn where the message is`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)), listOf(message(9)))
        vm.onLoadOlder()

        client.announce(MessageUpdate.Edited(CHAT_ID, 9, "fixed"))

        val edited = vm.uiState.value.messages.first { it.id == 9L }
        assertEquals("fixed", edited.text)
        assertTrue(edited.isEdited)
    }

    @Test
    fun `search crosses page boundaries by arrow and by list`() = runTest(mainDispatcher.scheduler) {
        val (vm, client) = viewModel((1L..125L).map { message(it, "hit") })
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("hit")
        advanceUntilIdle()
        assertEquals(50, vm.uiState.value.search.results.size)
        vm.onSearchHit(76L)
        vm.onSearchStep(true)
        advanceUntilIdle()
        assertEquals(75L, vm.uiState.value.scrollTarget)
        vm.onSearchAsList(true)
        vm.onSearchMore()
        advanceUntilIdle()
        vm.onSearchMore()
        assertEquals(3, client.chatSearchCount)
        assertEquals((125L downTo 1L).toList(), vm.uiState.value.search.results.map { it.id })
        assertEquals(0L, vm.uiState.value.search.next)
        assertTrue(vm.uiState.value.search.asList)
    }

    @Test
    fun `sender alone can search a specific forum topic`() = runTest(mainDispatcher.scheduler) {
        val rows = listOf(message(1).copy(topicId = 3, senderId = 5),
            message(2).copy(topicId = 4, senderId = 5), message(3).copy(topicId = 3, senderId = 6))
        val vm = ChatViewModel(TelegramRepository(FakeTelegramClient(rows)),
            SavedStateHandle(mapOf<String, Any>(Route.Chat.ARG_CHAT_ID to CHAT_ID, Route.Chat.ARG_TOPIC_ID to 3)))
        vm.onSearchOpenChange(true)
        vm.onSenderChange(TelegramUser(5L, "A"))
        advanceUntilIdle()
        assertEquals(listOf(1L), vm.uiState.value.search.results.map { it.id })
        vm.onSenderChange(null)
        assertFalse(vm.uiState.value.search.active)
        val q = ChatSearchRequest(CHAT_ID, "m")
        assertEquals(1L, q.copy(threadId = 9).page(listOf(rows[0].copy(threadId = 9), rows[1])).hits.single().id)
        assertEquals(2L, q.copy(savedTopicId = 7).page(listOf(rows[0], rows[1].copy(savedTopicId = 7))).hits.single().id)
        assertEquals(0L, q.page((1L..50L).map { message(it) }).next)
    }

    @Test
    fun `failed page can retry and overlapping hits and stuck cursor terminate`() = runTest(mainDispatcher.scheduler) {
        val (vm, client) = viewModel(listOf(message(1), message(2)))
        client.searchPage = { if (it.cursor == 0L) ChatSearchPage(listOf(message(2)), 1L) else error("offline") }
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("m")
        advanceUntilIdle()
        vm.onSearchStep(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.search.failed)
        assertFalse(vm.uiState.value.search.isEmpty)
        client.searchPage = { ChatSearchPage(listOf(message(2), message(1)), 1L) }
        vm.onSearchMore()
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L), vm.uiState.value.search.results.map { it.id })
        assertEquals(0L, vm.uiState.value.search.next)
        assertFalse(vm.uiState.value.search.failed)
    }

    @Test
    fun `a rich edit with the same prefix invalidates the previous load`() = runTest(mainDispatcher.scheduler) {
        val original = message(7, "begin").copy(partialRich = PartialRichMessage())
        val (vm, client) = viewModel(listOf(original))
        assertFalse(vm.expandRich(original))
        assertEquals("begin", vm.uiState.value.messages.single().text)
        client.richResponse = {
            client.announce(MessageUpdate.Edited(CHAT_ID, 7L, "begin", partialRich = PartialRichMessage()))
            FullRichMessage("outdated", emptyList())
        }
        vm.expandRich(original)
        val edited = vm.uiState.value.messages.single()
        assertEquals("begin", edited.text)
        assertTrue(edited.partialRich !== original.partialRich)
        client.richResponse = { FullRichMessage("complete", emptyList()) }
        assertTrue(vm.expandRich(edited))
        assertEquals("complete", vm.uiState.value.messages.single().text)
        assertNull(vm.uiState.value.messages.single().partialRich)
    }

    @Test
    fun `typing a word is one search, not five`() = runTest(mainDispatcher.scheduler) {
        val (vm, client) = viewModel(listOf(message(10, text = "needle here")))
        vm.onSearchOpenChange(true)

        "needle".forEachIndexed { index, _ ->
            vm.onSearchQueryChange("needle".take(index + 1))
        }
        // Each keystroke cancels the job the one before it started; only the
        // last survives the debounce.
        advanceUntilIdle()

        assertEquals(1, client.chatSearchCount)
        assertEquals(listOf(10L), vm.uiState.value.search.results.map { it.id })
    }

    @Test
    fun `a list hit keeps the query and arrows continue from that hit`() = runTest(mainDispatcher.scheduler) {
        val (vm, _) = viewModel((10L..12L).map { message(it, "needle") })
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("needle")
        advanceUntilIdle()
        vm.onSearchAsList(true)
        val hits = vm.uiState.value.search.results
        assertEquals(listOf(12L, 11L, 10L), hits.map { it.id })
        assertEquals(12L, vm.uiState.value.scrollTarget)
        vm.onSearchHit(hits[1].id)
        val state = vm.uiState.value
        assertTrue(state.search.isOpen)
        assertFalse(state.search.asList)
        assertEquals("needle", state.search.query)
        assertEquals(1, state.search.current)
        assertEquals(hits[1].id, state.scrollTarget)
        vm.onSearchStep(true)
        assertEquals(10L, vm.uiState.value.scrollTarget)
        vm.onSearchStep(false)
        assertEquals(11L, vm.uiState.value.scrollTarget)
    }

    @Test
    fun `an edited query cannot jump to a previous match`() = runTest(mainDispatcher.scheduler) {
        val (vm, _) = viewModel((10L..12L).map { message(it, "needle") })
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("needle")
        advanceUntilIdle()
        vm.onSearchStep(true)
        val hit = vm.uiState.value.scrollTarget!!
        vm.onScrollTargetReached(hit)
        vm.onSearchQueryChange("missing")
        vm.onSearchStep(false)
        vm.onSearchHit(hit)
        assertNull(vm.uiState.value.scrollTarget)
        assertEquals(0, vm.uiState.value.search.current)
        assertTrue(vm.uiState.value.search.results.isEmpty())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.search.isEmpty)
    }

    @Test
    fun `closing search throws the query away`() = runTest(mainDispatcher.scheduler) {
        val (vm, _) = viewModel(listOf(message(10, text = "needle here")))
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("needle")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.search.results.isNotEmpty())

        vm.onSearchOpenChange(false)

        // A query left behind would still be filtering the next time the
        // field is opened, with nothing on screen saying so.
        assertEquals("", vm.uiState.value.search.query)
        assertTrue(vm.uiState.value.search.results.isEmpty())
    }

    @Test
    fun `clearing the query stops searching without asking again`() = runTest(mainDispatcher.scheduler) {
        val (vm, client) = viewModel(listOf(message(10, text = "needle here")))
        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("needle")
        advanceUntilIdle()

        vm.onSearchQueryChange("")
        advanceUntilIdle()

        assertEquals("a blank field is not a request for everything",
            1, client.chatSearchCount)
        assertTrue(vm.uiState.value.search.results.isEmpty())
    }

    @Test
    fun `forwarding sends the selection on and clears it`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11)))
        client.setChats(
            listOf(
                ChatPreview(id = CHAT_ID, title = "this one", lastMessage = "", timestampLabel = ""),
                ChatPreview(id = 99, title = "somewhere else", lastMessage = "", timestampLabel = "")
            )
        )
        vm.onSelectionToggled(message(10))
        vm.onSelectionToggled(message(11))

        val target = vm.uiState.value.forwardTargets.single()
        assertEquals("the chat being read is not a place to forward to", 99L, target.id)

        vm.onForwardTo(target)

        assertEquals(Triple(CHAT_ID, listOf(10L, 11L), 99L), client.forwarded)
        assertFalse(vm.uiState.value.selection.isActive)
        assertFalse(vm.uiState.value.forwardSheetOpen)
    }

    @Test
    fun `a message's menu asks what may be done to it`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.permissions = MessagePermissions(
            canEdit = true, canDeleteForSelf = true, canDeleteForEveryone = true, canForward = true
        )
        // As TDLib's messages arrive now: nothing on the message says Edit or
        // Delete may be offered, so the live client offered neither.
        assertFalse(vm.uiState.value.messages.first { it.id == 10L }.canBeDeletedForSelf)

        vm.onMessageActionsNeeded(message(10))

        val asked = vm.uiState.value.messages.first { it.id == 10L }
        assertTrue(asked.canBeEdited)
        assertTrue(asked.canBeDeletedForSelf)
        assertTrue(asked.canBeDeletedForEveryone)
    }

    @Test
    fun `a backend that answers nothing leaves the message as it came`() = runTest {
        val own = message(10).copy(isOutgoing = true, canBeEdited = true, canBeDeletedForSelf = true)
        val (vm, _) = viewModel(listOf(own))
        vm.onMessageActionsNeeded(own)
        assertTrue(vm.uiState.value.messages.first { it.id == 10L }.canBeEdited)
    }

    @Test
    fun `forward from a message's menu takes that message alone`() = runTest {
        val (vm, _) = viewModel(listOf(message(10), message(11)))
        vm.onSelectionToggled(message(11))

        vm.onForwardOne(message(10))

        assertEquals(setOf(10L), vm.uiState.value.selection.ids)
        assertTrue(vm.uiState.value.forwardSheetOpen)
    }

    @Test
    fun `a played voice or video message is reported once`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        vm.onContentOpened(10)
        vm.onContentOpened(10)
        assertEquals(listOf(10L), client.openedContent)
    }

    @Test
    fun `a voice message with no file yet is fetched on the tap`() = runTest {
        val voice = message(10).copy(voiceFileId = 77)
        val (vm, client) = viewModel(listOf(voice))
        client.downloadedPath = "/cache/voice.ogg"

        vm.onVoiceToggled(voice)

        // Fetched on the tap, not on arrival in the window: a conversation of
        // voice notes would otherwise download every one of them to play none.
        // The path is kept so a second tap does not fetch it again.
        assertEquals(
            "/cache/voice.ogg",
            vm.uiState.value.messages.first { it.id == 10L }.voicePath
        )
        assertEquals(null, vm.uiState.value.loadingVoiceId)
    }

    @Test
    fun `a voice message with neither a file nor an id is left alone`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))

        vm.onVoiceToggled(message(10))

        assertEquals(null, client.downloadedPath)
        assertEquals(null, vm.uiState.value.loadingVoiceId)
        assertEquals(null, vm.uiState.value.playingVoiceId)
    }

    @Test
    fun `a vote is drawn at once and sent by position`() = runTest {
        val poll = PollContent(
            id = 5, question = "Which?",
            options = listOf(PollOption("A", voterCount = 1, percentage = 100), PollOption("B")),
            totalVoters = 1
        )
        val asked = message(10).copy(contentType = MessageContentType.Poll, poll = poll)
        val (vm, client) = viewModel(listOf(asked))
        advanceUntilIdle()

        vm.onVote(asked, setOf(1))
        advanceUntilIdle()

        val drawn = vm.uiState.value.messages.single().poll!!
        assertEquals(listOf(1, 1), drawn.options.map { it.voterCount })
        assertTrue(drawn.options[1].isChosen)
        assertEquals(listOf(Triple(CHAT_ID, 10L, listOf(1))), client.votes)
    }

    @Test
    fun `a bot's answer to a button is kept until shown`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.callbackAnswer = CallbackAnswer(text = "Done")
        advanceUntilIdle()

        vm.onBotButton(message(10), InlineButton("Go", ButtonAction.Callback("Z28=")))
        advanceUntilIdle()
        assertEquals("Done", vm.uiState.value.botAnswer?.text)

        vm.onBotAnswerShown()
        assertNull(vm.uiState.value.botAnswer)
    }

    @Test
    fun `the chat's bot keyboard follows the client, and a key sends its text`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()
        val keyboard = ReplyKeyboard(rows = listOf(listOf(ReplyKey("Status"))))

        client.mutableReplyKeyboards.value = mapOf(CHAT_ID to keyboard, CHAT_ID + 1 to ReplyKeyboard(emptyList()))
        advanceUntilIdle()
        assertEquals(keyboard, vm.uiState.value.replyKeyboard)

        vm.onReplyKey("Status")
        advanceUntilIdle()
        assertEquals(listOf("Status"), client.sentTexts)

        client.mutableReplyKeyboards.value = emptyMap()
        advanceUntilIdle()
        assertNull(vm.uiState.value.replyKeyboard)
    }

    @Test
    fun `a poll that can go is sent and its form closes`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()
        vm.onPollOpen()
        vm.onPollChange(PollDraft(question = "Lunch?", options = listOf("Soup", "Salad", "")))

        vm.onPollSend()
        advanceUntilIdle()

        assertNull(vm.uiState.value.pollDraft)
        assertEquals(listOf("Soup", "Salad"), client.sentPolls.single().filledOptions)
    }

    @Test
    fun `a poll that cannot go stays in its form`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        vm.onPollOpen()
        vm.onPollChange(PollDraft(question = "Lunch?"))

        vm.onPollSend()
        advanceUntilIdle()

        assertTrue(client.sentPolls.isEmpty())
        assertEquals("Lunch?", vm.uiState.value.pollDraft?.question)
    }

    @Test
    fun `scheduling takes the draft, sends it for later and says when`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        advanceUntilIdle()
        vm.onDraftChange("later")
        val now = 1_000_000L

        vm.onSchedule(now + 3600, nowSeconds = now)
        advanceUntilIdle()

        assertEquals(listOf("later" to now + 3600), client.scheduledTexts)
        assertTrue("nothing went now", client.sentTexts.isEmpty())
        assertEquals("", vm.uiState.value.draft)
        assertTrue(vm.uiState.value.notice.orEmpty().startsWith("Scheduled for"))
    }

    @Test
    fun `a time in the past is refused and the draft kept`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        vm.onDraftChange("too late")

        vm.onSchedule(900, nowSeconds = 1_000)
        advanceUntilIdle()

        assertTrue(client.scheduledTexts.isEmpty())
        assertEquals("too late", vm.uiState.value.draft)
        assertEquals("Pick a time in the future", vm.uiState.value.errorMessage)
    }

    @Test
    fun `a scheduled message sent now leaves the list`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        val waiting = message(50, "soon").copy(scheduledAt = 2_000_000L, isOutgoing = true)
        client.scheduled = listOf(waiting)
        vm.onScheduledOpen()
        advanceUntilIdle()
        assertEquals(listOf(50L), vm.uiState.value.scheduled?.map { it.id })

        vm.onScheduledSendNow(waiting)
        advanceUntilIdle()

        assertEquals(listOf(50L), client.sentNow)
        assertEquals(emptyList<Long>(), vm.uiState.value.scheduled?.map { it.id })
        vm.onScheduledDismiss()
        assertNull(vm.uiState.value.scheduled)
    }

    @Test
    fun `pinning shows in the message and the bar at once`() = runTest {
        val (vm, client) = viewModel(listOf(message(10), message(11)))
        advanceUntilIdle()

        vm.onPinToggled(message(11))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.messages.first { it.id == 11L }.isPinned)
        assertEquals(11L, vm.uiState.value.detail?.pinnedMessage?.id)
        assertEquals(listOf(11L to true), client.pinned)

        vm.onPinToggled(vm.uiState.value.messages.first { it.id == 11L })
        advanceUntilIdle()
        assertNull(vm.uiState.value.detail?.pinnedMessage)
    }

    @Test
    fun `the panel opens on emoji, and again on the tab it was left on`() = runTest {
        val (vm, _) = viewModel(listOf(message(10)))
        advanceUntilIdle()

        vm.onExpressionsOpen()
        assertEquals(ExpressionTab.Emoji, vm.uiState.value.expressions)
        vm.onExpressionTab(ExpressionTab.Stickers)
        vm.onExpressionsClose()
        assertNull(vm.uiState.value.expressions)

        vm.onExpressionsOpen()
        assertEquals(ExpressionTab.Stickers, vm.uiState.value.expressions)
    }

    @Test
    fun `the GIF tab shows saved GIFs, searches once typing pauses, and sends`() =
        runTest(mainDispatcher.scheduler) {
            val (vm, client) = viewModel(listOf(message(10)))
            val gif = GifItem(id = "g1", video = VideoContent(fileId = 5), width = 320, height = 240)
            client.gifs = listOf(gif)
            advanceUntilIdle()

            vm.onExpressionsOpen()
            vm.onExpressionTab(ExpressionTab.Gifs)
            advanceUntilIdle()
            assertEquals(listOf(gif), vm.uiState.value.gifPicker?.gifs)
            assertTrue("saved GIFs are not a search", client.gifQueries.isEmpty())

            "cats".forEachIndexed { index, _ -> vm.onGifQueryChange("cats".take(index + 1)) }
            advanceUntilIdle()
            assertEquals(listOf("cats"), client.gifQueries)

            vm.onGifPicked(gif)
            advanceUntilIdle()
            assertEquals(listOf(gif), client.sentGifs)
            assertEquals("the panel stays up", ExpressionTab.Gifs, vm.uiState.value.expressions)
        }

    @Test
    fun `a message's menu offers what the chat permits to react with`() = runTest {
        val (vm, client) = viewModel(listOf(message(10)))
        client.permittedReactions = listOf("👍", "🔥", "🎉")
        advanceUntilIdle()

        vm.onMessageActionsNeeded(message(10))
        advanceUntilIdle()
        assertEquals(listOf("👍", "🔥", "🎉"), vm.uiState.value.reactionOptions.map { it.emoji })
    }

    private companion object {
        const val CHAT_ID = 1L
    }
}

/**
 * What a refusal from TDLib looks like to the view model: an exception whose
 * message is the server's own words. The real TdLibException lives with the
 * TDLib client, which loads a native library these tests cannot.
 */
private class TdLibLikeException(message: String) : Exception(message)
