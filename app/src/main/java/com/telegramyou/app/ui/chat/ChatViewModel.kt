package com.telegramyou.app.ui.chat

import com.telegramyou.app.telegram.model.ChatSearchRequest
import com.telegramyou.app.telegram.model.ReactionSenders

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.telegram.model.SendOptions
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.combine
import com.telegramyou.app.settings.AutoTranslate
import com.telegramyou.app.telegram.model.CommentThread
import com.telegramyou.app.telegram.model.toggled
import com.telegramyou.app.telegram.model.checklistDraft
import com.telegramyou.app.settings.MessageExtra
import com.telegramyou.app.telegram.model.downloadedFileId
import com.telegramyou.app.telegram.model.TelegramUser
import com.telegramyou.app.telegram.model.ContactContent
import com.telegramyou.app.notifications.ChatNotificationSettings
import com.telegramyou.app.telegram.model.StickerSetPreview
import com.telegramyou.app.telegram.model.SavedTag
import com.telegramyou.app.ui.saved.savedTopicTitle
import com.telegramyou.app.telegram.model.movedSet
import com.telegramyou.app.telegram.model.StickerContent
import com.telegramyou.app.telegram.model.GifItem
import com.telegramyou.app.telegram.model.ReactionOption
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telegramyou.app.navigation.Route
import com.telegramyou.app.telegram.TelegramRepository
import com.telegramyou.app.telegram.model.AttachmentDraft
import com.telegramyou.app.telegram.model.PickedEmoji
import com.telegramyou.app.telegram.model.ChatDetail
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.ui.media.FileTransfer
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.PersonProfile
import com.telegramyou.app.telegram.model.withPermissions
import com.telegramyou.app.telegram.model.MessagePermissions
import com.telegramyou.app.telegram.model.MessageUpdate
import com.telegramyou.app.telegram.model.ButtonAction
import com.telegramyou.app.telegram.model.CallbackAnswer
import com.telegramyou.app.telegram.model.InlineButton
import com.telegramyou.app.telegram.model.ReplyKeyboard
import com.telegramyou.app.telegram.model.PollDraft
import com.telegramyou.app.telegram.model.isValidSchedule
import com.telegramyou.app.telegram.model.scheduleLabel
import java.time.ZoneId
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.telegramyou.app.telegram.model.toggleReaction
import com.telegramyou.app.ui.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.coroutineScope
import com.telegramyou.app.telegram.model.InlineBot
import com.telegramyou.app.telegram.model.ReportStep
import com.telegramyou.app.telegram.model.ReadInfo
import com.telegramyou.app.telegram.model.InlineQuery
import com.telegramyou.app.telegram.model.InlineResult
import com.telegramyou.app.telegram.model.WebAppSession
import com.telegramyou.app.telegram.model.WebAppTheme
import com.telegramyou.app.telegram.model.inlineQueryOf

/**
 * Searching inside one conversation.
 *
 * [results] are whole messages rather than ids: a hit may be older than
 * anything loaded, and the result row has to render without the conversation
 * having reached it.
 */
data class ChatSearchState(
    val isOpen: Boolean = false,
    val query: String = "",
    val results: List<ChatMessage> = emptyList(),
    val isSearching: Boolean = false,
    val sender: TelegramUser? = null,
    val next: Long = 0L,
    val failed: Boolean = false,
    /**
     * The hits as a list, rather than gone through in the conversation
     * (2.9.1): Telegram shows the newest at once, with "1 of 22" and arrows
     * for the rest, and a list on asking.
     */
    val asList: Boolean = false,
    /** Which hit is on screen, newest first. */
    val current: Int = 0
) {
    /** A query that found nothing, as opposed to one not yet typed. */
    val active: Boolean get() = query.isNotBlank() || sender != null
    val isEmpty: Boolean get() = active && !failed && !isSearching && results.isEmpty() && next == 0L
}

/**
 * State for one conversation.
 *
 * [replyTo] and [editing] are alternatives, never both at once — the composer
 * shows one banner, and choosing either cancels the other. [pendingDelete]
 * being non-null is what puts the confirmation dialog on screen.
 */
/**
 * One message's text in another language, as the translation dialog shows
 * it: [text] is null while Telegram is still working on it.
 */
data class Translation(
    val messageId: Long,
    /** The language it is put into, as an ISO 639 code. */
    val language: String,
    val text: String? = null
)

data class ChatUiState(
    val detail: ChatDetail? = null,
    /** The forum topic this screen is on, by name; null in any other chat. */
    val topicName: String? = null,
    val forumTopic: com.telegramyou.app.telegram.model.ForumTopic? = null,
    /** A file in a bubble being fetched before it opens, by message id. */
    val openingFileIds: Set<Long> = emptySet(),
    val pausedDocuments: Set<Int> = emptySet(),
    /** A file fetched and waiting for the screen to open it. */
    val fileToOpen: FileToOpen? = null,
    val draft: String = "",
    val pendingAttachment: AttachmentDraft? = null,
    val replyTo: ChatMessage? = null,
    val editing: ChatMessage? = null,
    val pendingDelete: ChatMessage? = null,
    /** Older messages fetched by scrolling, oldest first, ahead of [detail]. */
    val olderMessages: List<ChatMessage> = emptyList(),
    val isLoadingOlder: Boolean = false,
    /**
     * False once the client has answered a request with nothing, which is the
     * only way it says a conversation has no more history.
     */
    val hasMoreOlder: Boolean = true,
    /**
     * A stretch of history away from the latest messages — where a jump to a
     * search hit or a pinned message older than anything loaded lands. While
     * it is set, it is what is on screen instead of [ChatDetail.messages],
     * with [olderMessages] paging above it as usual and newer pages below it
     * until it meets the latest ones again and is folded back in.
     */
    val detachedWindow: List<ChatMessage>? = null,
    /**
     * People this account has blocked whose messages a group leaves out —
     * Settings → For geeks → Hide blocked people in groups; empty otherwise.
     */
    val hiddenSenders: Set<Long> = emptySet(),
    val isLoadingNewer: Boolean = false,
    /**
     * A message the list should bring on screen, once it is there — set by a
     * jump and cleared by the screen when it has scrolled.
     */
    val scrollTarget: Long? = null,
    val failedJumpId: Long? = null,
    val markScrollTargetSeen: Boolean = false,
    val canJumpToChatUnread: Boolean = true,
    /** The message a jump landed on, lit for a moment so the eye finds it. */
    val highlightedId: Long? = null,
    /**
     * Files moving right now, by file id — see `TelegramMessages`.
     *
     * Handed to the bubbles whole rather than matched to messages here: a
     * bubble knows its own file id, and threading the lookup through the
     * state would mean rebuilding the message list on every tick of every
     * bar.
     */
    val transfers: Map<Int, FileTransfer> = emptyMap(),
    /** Non-null while the reaction picker is open, naming what it reacts to. */
    val reactingTo: ChatMessage? = null,
    /** What this chat permits, fetched once — see TelegramMessages. */
    val availableReactions: List<String> = emptyList(),
    /**
     * What the message whose menu is open may be reacted with, with
     * Telegram's animations — asked for as the menu opens. Empty until
     * then, and the chat's list stands in.
     */
    val reactionOptions: List<ReactionOption> = emptyList(),
    /** Empty until someone chooses Select; non-empty puts the toolbar up. */
    val selection: MessageSelection = MessageSelection(),
    /** True while the confirmation for deleting the selection is on screen. */
    val confirmingSelectionDelete: Boolean = false,
    /** Search inside this conversation; see ChatSearchState. */
    val search: ChatSearchState = ChatSearchState(),
    /** The voice message currently playing, if any. */
    val playingVoiceId: Long? = null,
    /** The round video playing (2.9.1): one at a time, the next after it when it ends. */
    val playingNoteId: Long? = null,
    /** The speed voice messages play at, which round ones share. */
    val voiceSpeed: Float = 1f,
    /** A voice message whose file is still arriving. */
    val loadingVoiceId: Long? = null,
    /** How far through the playing message is, 0..1. */
    val voiceProgress: Float = 0f,
    /** The photo open full-screen, if one is. */
    val viewingPhoto: ChatMessage? = null,
    /**
     * The video open full-screen, if one is.
     *
     * The message rather than the file, because the player wants the caption
     * and the shape as well — and because the file may still be arriving
     * while the dialog is already up.
     */
    val viewingVideo: ChatMessage? = null,
    /** True while the "what would you like to attach" sheet is up. */
    val attachmentSheetOpen: Boolean = false,
    /** True while the chat picker for forwarding a selection is up. */
    val forwardSheetOpen: Boolean = false,
    /** Somewhere to forward to; every chat but this one. */
    val forwardTargets: List<ChatPreview> = emptyList(),
    /** The account's contacts, for the forward sheet's search (1.7). */
    val forwardContacts: List<TelegramUser> = emptyList(),
    /**
     * The chat's invite link, for the info screen. Null for a private chat
     * and for a group this account may not invite to — see `chatInviteLink`.
     */
    val inviteLink: String? = null,
    /**
     * The person behind a private chat, for the info screen: their bio,
     * number and username, and whether they are blocked. Null for groups,
     * channels and Saved Messages, and until loadPerson answers.
     */
    val person: PersonProfile? = null,
    /** True while the "leave this group" confirmation is up. */
    val confirmingLeave: Boolean = false,
    /**
     * Set once leaving has gone through, so the info screen can navigate out
     * of a conversation that is no longer this account's.
     *
     * A flag the screen clears rather than a navigation from here: the view
     * model has no navigator, and a screen that left on its own would have
     * to guess when.
     */
    val hasLeft: Boolean = false,
    /**
     * What the last request that failed has to say, for a snackbar; null once
     * it has been shown.
     *
     * The server refuses things this client cannot predict — an edit past its
     * time limit, a message in a channel this account may not post to, a
     * flood wait — and every one of those used to escape the view model's
     * scope and take the app down with it.
     */
    val errorMessage: String? = null,
    /**
     * Which tab of the emoji, GIF and sticker panel is up in the keyboard's
     * place; null while it is down.
     */
    val expressions: ExpressionTab? = null,
    /** The sticker tab's sets and stickers, once it has been opened. */
    val stickerPicker: StickerPickerState? = null,
    /** A sticker set's sheet, opened from one of its stickers (2.6); its info null while it loads. */
    val openStickerSet: OpenStickerSet? = null,
    /** The GIF tab's search and results, once it has been opened. */
    val gifPicker: GifPickerState? = null,
    /** The emoji tab's custom-emoji sets, once it has been opened; see CustomEmojiState. */
    val customEmoji: CustomEmojiState? = null,
    /** The account's contacts, while the sheet to send one is up. */
    val contactPicker: List<TelegramUser>? = null,
    /** The bot's keyboard under the composer, in a chat that has one. */
    val replyKeyboard: ReplyKeyboard? = null,
    /** What a bot said back to a pressed button, until it has been shown. */
    val botAnswer: CallbackAnswer? = null,
    /** The poll being written, while its form is open. */
    val pollDraft: PollDraft? = null,
    /**
     * This chat's scheduled messages, while their sheet is open; null when it
     * is closed. Fetched each time it opens, since they leave on their own.
     */
    val scheduled: List<ChatMessage>? = null,
    /** Something done that is worth a line in a snackbar, until shown. */
    val notice: String? = null,
    /** A message being translated, or shown translated; see onTranslate. */
    val translation: Translation? = null,
    /**
     * Incoming messages put into the phone's language, by id, while the
     * chat's Translate messages is on (2.0); see AutoTranslate.
     */
    val translations: Map<Long, String> = emptyMap(),
    /** In Saved Messages, its tags (2.7); empty anywhere else, and without Premium. */
    val savedTags: List<SavedTag> = emptyList(),
    /** The tag chosen to show only its messages, and those messages; null for all. */
    val selectedTag: String? = null,
    val taggedMessages: List<ChatMessage>? = null,
    /** The tag being named, from a long press on it. */
    val namingTag: SavedTag? = null,
    /** Whether this is Saved Messages as a whole, which can be opened by chat. */
    val canOpenSavedTopics: Boolean = false,
    /** Voice messages shown written down (2.7), by id; see onTranscribe. */
    val transcripts: Map<Long, String> = emptyMap(),
    /** Voice messages Telegram is writing down right now. */
    val transcribing: Set<Long> = emptySet(),
    /** An inline bot's answers to what is typed after its name (2.0); null when none is being asked. */
    val inline: InlinePanel? = null,
    /** A bot's Mini App, while it is open (2.0). */
    val webApp: OpenWebApp? = null,
    /** Who has read the account's own messages, by id, asked when a menu opens (2.0). */
    val readInfo: Map<Long, ReadInfo> = emptyMap(),
    /** A report under way (2.0): what is reported and the server's last question. */
    val report: ReportFlow? = null,
    /** The part of [replyTo] quoted, and where it starts in it; null for a plain reply (2.0). */
    val replyQuote: Pair<String, Int>? = null,
    /**
     * Quotes fetched for replies whose original is not in the window, by
     * the replying message's id (2.0) — what drew "Reply / Message".
     */
    val fetchedQuotes: Map<Long, FetchedQuote> = emptyMap(),
    /**
     * In a comment thread, the post it hangs from, to stand above the
     * comments (2.0.3); empty anywhere else. See [messages] for when.
     */
    val threadPost: List<ChatMessage> = emptyList()
) {
    /** Polls go to groups and channels, as in every Telegram client. */
    val canSendPolls: Boolean get() = detail?.chat?.let { it.isGroup || it.isChannel } == true

    // Key only the inputs that can change the visible history. Drafts, player
    // progress and downloads can update far more often than the conversation.
    internal val history get() = MessageWindow(
        taggedMessages, olderMessages, detachedWindow ?: detail?.messages.orEmpty(),
        hiddenSenders, threadPost, hasMoreOlder, detail != null && detachedWindow == null
    )

    val messages: List<ChatMessage> get() = history.visible()

    /** Whether what is on screen is away from the latest messages. */
    val isDetached: Boolean get() = detachedWindow != null

    val selectedMessages: List<ChatMessage> get() = if (!selection.isActive) emptyList() else messages.filter { it.id in selection }

    /**
     * What the toolbar may offer, computed rather than stored: it is a
     * function of the selection and the messages, and storing it means two
     * things that can disagree. Named apart from the `selectionActions`
     * function it calls so neither reads as the other.
     */
    val availableActions: SelectionActions get() = selectionActions(selectedMessages)
}

internal data class MessageWindow(
    val tagged: List<ChatMessage>?,
    val older: List<ChatMessage>,
    val current: List<ChatMessage>,
    val hidden: Set<Long>,
    val threadPost: List<ChatMessage>,
    val hasMoreOlder: Boolean,
    val atLiveWindow: Boolean
) {
    fun visible(): List<ChatMessage> {
        tagged?.let { return it }
        val all = if (older.isEmpty()) current else older + current
        val shown = if (hidden.isEmpty()) all else all.filter { it.senderId !in hidden }
        // A thread post belongs above the first comment, never above a gap.
        if (threadPost.isEmpty() || (hasMoreOlder && !(atLiveWindow && shown.isEmpty()))) return shown
        val post = threadPost.filter { p -> shown.none { it.id == p.id } }
        return if (post.isEmpty()) shown else post + shown
    }
}

class ChatViewModel(
    private val repository: TelegramRepository,
    savedStateHandle: SavedStateHandle,
    /** The app's voice messages, which outlive this screen; its own where none is given, as in tests. */
    private val voice: com.telegramyou.app.music.VoicePlayback = com.telegramyou.app.music.VoicePlayback({ repository }, null)
) : ViewModel() {

    /**
     * Read from the saved state rather than passed in, so the chat being
     * shown survives process death along with everything else here.
     */
    private val chatId: Long = requireNotNull(savedStateHandle[Route.Chat.ARG_CHAT_ID]) {
        "ChatViewModel needs a ${Route.Chat.ARG_CHAT_ID} argument"
    }

    /**
     * The forum topic this screen is on, or 0 for a whole chat. Said to the
     * repository before anything loads, so that the history, the sends and
     * the paging are all the topic's; see TelegramGroups.setOpenTopic.
     */
    private val topicId: Int = savedStateHandle[Route.Chat.ARG_TOPIC_ID] ?: 0

    /**
     * The comment thread this screen is on, in a channel's discussion group,
     * or 0 (2.0). The same arrangement as [topicId]: said to the repository
     * first, so the history and the sends are the thread's.
     */
    private val threadId: Long = savedStateHandle[Route.Chat.ARG_THREAD_ID] ?: 0L

    /**
     * The Saved Messages topic this screen is on — one chat's saved
     * messages, or My notes — or 0 (2.7); said to the repository first, as
     * a forum topic is.
     */
    private val savedTopicId: Long = savedStateHandle[Route.Chat.ARG_SAVED_TOPIC_ID] ?: 0L

    private val _uiState = MutableStateFlow(
        ChatUiState(canJumpToChatUnread = topicId == 0 && threadId == 0L && savedTopicId == 0L)
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        // Held open for as long as this state holder lives; released in
        // onCleared. See TelegramChats.retainChat for why it is counted.
        repository.retainChat(chatId)
        if (savedTopicId != 0L) {
            repository.setOpenSavedTopic(chatId, savedTopicId)
            viewModelScope.launch {
                val topic = runCatching { repository.savedTopics() }.getOrNull()?.firstOrNull { it.id == savedTopicId }
                _uiState.update { it.copy(topicName = topic?.let(::savedTopicTitle) ?: tr("Saved Messages", "Избранное")) }
            }
        } else if (threadId != 0L) {
            repository.setOpenThread(chatId, threadId)
            // Comments keep no draft of their own here: the group's draft is
            // the group's, and a thread's is not worth a request per pause —
            // draftRestored stays false, which keeps the saving off.
            _uiState.update { it.copy(topicName = tr("Comments", "Комментарии")) }
            viewModelScope.launch {
                val post = runCatching { repository.commentPost(chatId, threadId) }.getOrNull().orEmpty()
                if (post.isNotEmpty()) _uiState.update { it.copy(threadPost = post) }
            }
        } else if (topicId != 0) {
            repository.setOpenTopic(chatId, topicId)
            viewModelScope.launch {
                val topic = runCatching { repository.forumTopics(chatId) }.getOrNull()
                    ?.firstOrNull { it.id == topicId }
                // The topic's own draft back in the field, once and only if
                // nothing has been typed yet; from then on it is kept as the
                // chat's is, but as the topic's.
                val draft = topic?.draft.orEmpty()
                keptDraft = draft
                draftRestored = true
                _uiState.update {
                    it.copy(
                        topicName = topic?.name ?: tr("Topic", "Тема"),
                        forumTopic = topic,
                        draft = if (it.draft.isEmpty()) draft else it.draft
                    )
                }
            }
        } else {
            // Messages from the first frame, where the tap fetched them ahead
            // of the screen; the reload below still replaces them with a
            // fresh window. The whole chat's, so never for a topic.
            repository.takeWarmChat(chatId)?.let { warm ->
                _uiState.update { it.copy(detail = warm) }
            }
        }
        reload()
        // Opened without a connection, the chat shows what this device holds
        // (TdLibTelegramClient.firstPage); when the connection comes back, the
        // server's copy, without being asked (2.2).
        viewModelScope.launch {
            repository.isConnected.drop(1).filter { it }.collect { reload() }
        }
        // The draft, kept as it is typed: a pause of a second and it is on
        // the server, where the chat list and the account's other devices
        // see it. Not while editing a message — the field holds the edit
        // then, which is not a draft of anything.
        viewModelScope.launch {
            _uiState
                .map { state -> state.draft.takeIf { state.editing == null } }
                .distinctUntilChanged()
                .collectLatest { text ->
                    if (text == null || !draftRestored) return@collectLatest
                    delay(DRAFT_SAVE_MS)
                    keepDraft(text)
                }
        }
        viewModelScope.launch {
            // Forwarding needs somewhere to forward to, and the chat list is
            // already a flow the repository keeps current — asking for it per
            // tap would put a request between the button and the sheet.
            repository.observeChats().collect { chats ->
                // The same list carries this chat's own changing state — who
                // is typing, its picture once downloaded — which the header
                // used to take once from openChat and never again. So in the
                // live client the header never said anyone was typing.
                val here = chats.firstOrNull { it.id == chatId }
                _uiState.update { state ->
                    state.copy(
                        // This chat is excluded: forwarding a message into the
                        // conversation it came from is a copy of itself.
                        forwardTargets = chats.filter { it.id != chatId },
                        detail = state.detail?.let { detail ->
                            if (here == null) detail
                            else detail.copy(chat = here, isTyping = here.isTyping)
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            // Everything that happens to this chat's messages while it is on
            // screen — arrivals, our own sends as the server confirms them,
            // edits, deletions, reactions, the other side reading. Without
            // this the conversation is whatever openChat returned, and the
            // only way to see a change was to fetch the whole window again.
            repository.messageUpdates
                .filter { it.chatId == chatId && inThisTopic(it) }
                .collect { update -> applyUpdate(update) }
        }
        viewModelScope.launch {
            // The bot keyboard is chat state and changes on the bot's say-so,
            // so it is followed rather than read once.
            repository.replyKeyboards
                .map { it[chatId] }
                .distinctUntilChanged()
                .collect { keyboard -> _uiState.update { it.copy(replyKeyboard = keyboard) } }
        }
        viewModelScope.launch {
            // Every file in flight, for every bubble that has one. The map is
            // usually empty; when it is not, it ticks several times a second
            // and each tick is a new state — which is why nothing else is
            // recomputed from it.
            repository.observeTransfers().collect { transfers ->
                _uiState.update { it.copy(transfers = transfers) }
            }
        }
    }

    /**
     * Applies one change to the window on screen, wherever the message is.
     *
     * Patched rather than reloaded, because a reload discards the history
     * paged in above and jumps the list. A new message goes on the end of the
     * newest page only. What points at a message — the reply and edit
     * banners, the selection — follows it when its id changes and lets go
     * when it is deleted, or the next action would aim at nothing.
     */
    private fun applyUpdate(update: MessageUpdate) = _uiState.update { state ->
        val detail = state.detail ?: return@update state
        val patched = state.copy(
            detail = detail.copy(messages = detail.messages.applying(update)),
            olderMessages = state.olderMessages.applying(update, appendNew = false),
            // New messages belong to the latest window, not to a stretch of
            // the past; edits and deletions reach wherever the message is.
            detachedWindow = state.detachedWindow?.applying(update, appendNew = false),
            taggedMessages = state.taggedMessages?.applying(update, appendNew = false),
            threadPost = state.threadPost.applying(update, appendNew = false)
        )
        when (update) {
            is MessageUpdate.Deleted -> patched.copy(
                replyTo = patched.replyTo?.takeIf { it.id !in update.messageIds },
                editing = patched.editing?.takeIf { it.id !in update.messageIds },
                draft = if (patched.editing?.id in update.messageIds) "" else patched.draft,
                selection = patched.selection.retaining(patched.messages)
            )
            // Said as well as drawn: the bubble's mark is easy to miss, and
            // what the server said is the only clue to what went wrong.
            is MessageUpdate.SendFailed -> patched.copy(
                errorMessage = failureText(tr("Could not send", "Не удалось отправить"), update.error),
                selection = patched.selection.retaining(patched.messages)
            )
            // The bar follows: a message pinned now is the one it shows,
            // and the one it showed going unpinned takes the bar with it.
            is MessageUpdate.PinChanged -> patched.copy(
                detail = patched.detail?.let { chat ->
                    when {
                        update.isPinned -> patched.messages.firstOrNull { it.id == update.messageId }
                            ?.let { chat.copy(pinnedMessage = it) } ?: chat
                        chat.pinnedMessage?.id == update.messageId -> chat.copy(pinnedMessage = null)
                        else -> chat
                    }
                }
            )
            is MessageUpdate.Replaced -> patched.copy(
                replyTo = patched.replyTo?.let {
                    if (it.id == update.oldId) update.message else it
                },
                editing = patched.editing?.let {
                    if (it.id == update.oldId) update.message else it
                },
                selection = patched.selection.retaining(patched.messages)
            )
            else -> patched
        }
    }

    /**
     * Runs one request, and turns a refusal into a message on screen rather
     * than an exception out of the scope — which, uncaught, is a crash.
     *
     * Cancellation is let through: it is the screen going away, not the
     * server saying no.
     */
    private suspend fun attempt(failure: String, request: suspend () -> Unit): Boolean =
        try {
            request()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = failureText(failure, e.message)) }
            false
        }

    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    /** The newest message already marked read from here; see [onSeen]. */
    private var markedUpTo = 0L

    /**
     * The conversation is on screen, showing everything up to its newest
     * message — so that much is read.
     *
     * Called by the screen while it is in front, again whenever a newer
     * message arrives, and never from the background: a message landing in
     * a chat left open on a phone in a pocket has not been read by anybody.
     * Only what came from someone else counts, and only once per message.
     * Opening a chat used to leave its badge where it was until "Mark as
     * read" was chosen from the list.
     */
    fun onSeen() {
        // Ghost mode: read here, and not said to have been (2.8).
        if (com.telegramyou.app.settings.GhostMode.hideReading) return
        val newest = _uiState.value.messages.lastOrNull { !it.isOutgoing } ?: return
        if (newest.id <= markedUpTo) return
        markedUpTo = newest.id
        viewModelScope.launch {
            // Quietly: a read receipt that did not go is not worth a snackbar,
            // and the next message on screen will try again.
            try {
                repository.markChatRead(chatId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                markedUpTo = 0L
            }
        }
    }

    // ── composing ────────────────────────────────────────────────────────

    fun onDraftChange(text: String) {
        // An emptied field takes the picked custom emoji with it.
        if (text.isEmpty()) picked.clear()
        _uiState.update { it.copy(draft = text) }
        // An edit is not a new message, so no bot is asked for one — and
        // nobody is told this account is typing one.
        val editing = _uiState.value.editing != null
        inlineQuery.value = if (!editing) inlineQueryOf(text) else null
        if (!editing) onOwnActivity(if (text.isBlank()) OwnActivity.None else OwnActivity.Typing)
    }

    /** See OwnActivityPacer: what this account is doing, told to the chat no more often than it needs. */
    private val ownActivity = OwnActivityPacer()

    /**
     * Typing, recording a voice message or a round video, or none of them
     * (2.2) — from the field as it changes, and from the screen while a
     * recording runs, which says so again every few seconds for as long as
     * it lasts.
     */
    fun onOwnActivity(activity: OwnActivity) {
        if (com.telegramyou.app.settings.GhostMode.hideTyping) return
        val say = ownActivity.update(activity, System.currentTimeMillis()) ?: return
        viewModelScope.launch { runCatching { repository.sendChatAction(chatId, say) } }
    }

    /**
     * The custom emoji picked into the draft, in order; placed back onto the
     * text as it is sent (placePickedEmoji). Not in the UI state: nothing
     * draws it, and the field shows their plain emoji.
     */
    private val picked = mutableListOf<PickedEmoji>()

    /**
     * A custom emoji from the emoji tab, into the draft as its plain emoji
     * and remembered as the custom one. Sending one needs Premium; without
     * it the tab says so rather than sending a plain emoji in its place.
     */
    fun onCustomEmojiPicked(sticker: StickerContent) {
        if (sticker.customEmojiId == 0L) return
        if (repository.authState.value.me?.isPremium != true) {
            _uiState.update { it.copy(notice = tr("Custom emoji need Telegram Premium", "Для своих эмодзи нужен Telegram Premium")) }
            return
        }
        val emoji = sticker.emoji.ifBlank { "🙂" }
        picked += PickedEmoji(emoji, sticker.customEmojiId)
        _uiState.update { it.copy(draft = it.draft + emoji) }
    }

    /** A custom-emoji set chosen in the emoji tab, or null for the standard emoji. */
    fun onCustomEmojiSetSelected(setId: Long?) {
        _uiState.update { state ->
            state.copy(
                customEmoji = state.customEmoji?.copy(
                    selected = setId,
                    emoji = emptyList(),
                    isLoading = setId != null
                )
            )
        }
        if (setId == null) return
        viewModelScope.launch {
            var emoji = emptyList<StickerContent>()
            attempt(tr("Could not load the emoji", "Не удалось загрузить эмодзи")) { emoji = repository.stickerSet(setId) }
            _uiState.update { state ->
                val current = state.customEmoji
                if (current?.selected != setId) state
                else state.copy(customEmoji = current.copy(emoji = emoji, isLoading = false))
            }
        }
    }

    private fun loadCustomEmojiSets() {
        _uiState.update { it.copy(customEmoji = CustomEmojiState()) }
        viewModelScope.launch {
            var sets = emptyList<StickerSetPreview>()
            // Quietly: an account with none, or a backend without them, has
            // the standard emoji and nothing to be told about.
            try {
                sets = repository.customEmojiSets()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            _uiState.update { state -> state.copy(customEmoji = state.customEmoji?.copy(sets = sets)) }
        }
    }

    // ── notifications ────────────────────────────────────────────────────

    /**
     * The chat's notification settings, drawn changed at once and then sent.
     * A refusal says so; the server's own copy comes back through the chat
     * list either way and settles the switches.
     */
    fun onNotificationsChange(settings: ChatNotificationSettings) {
        val now = System.currentTimeMillis() / 1000
        _uiState.update { state ->
            state.copy(
                detail = state.detail?.let { detail ->
                    detail.copy(chat = detail.chat.copy(notifications = settings, isMuted = settings.isMuted(now)))
                }
            )
        }
        viewModelScope.launch {
            attempt(tr("Could not change the notifications", "Не удалось изменить уведомления")) {
                repository.setChatNotifications(chatId, settings)
            }
        }
    }

    /**
     * Mute or Unmute at the foot of a channel this account only reads
     * (2.4): drawn changed at once, then sent.
     */
    fun onChannelMuteToggle() {
        val chat = _uiState.value.detail?.chat ?: return
        val muted = !chat.isMuted
        _uiState.update { state ->
            state.copy(detail = state.detail?.let { it.copy(chat = it.chat.copy(isMuted = muted)) })
        }
        viewModelScope.launch {
            attempt(if (muted) tr("Could not mute the channel", "Не удалось выключить звук канала") else tr("Could not unmute the channel", "Не удалось включить звук канала")) {
                repository.setChatMuted(chatId, muted)
            }
        }
    }

    /** Join, at the foot of a channel this account is not in (2.4). */
    fun onChannelJoin() {
        viewModelScope.launch {
            val joined = attempt(tr("Could not join the channel", "Не удалось вступить в канал")) { repository.joinChat(chatId) }
            if (joined) {
                _uiState.update { state ->
                    state.copy(
                        detail = state.detail?.let {
                            it.copy(chat = it.chat.copy(channelStanding = com.telegramyou.app.telegram.model.ChannelStanding.Reads))
                        }
                    )
                }
            }
        }
    }

    // ── emoji, GIFs and stickers ─────────────────────────────────────────

    /** The tab the panel opened on last, so it comes back where it was left. */
    private var lastExpressionTab = ExpressionTab.Emoji

    /** The panel, in the keyboard's place, on the tab it was left on. */
    fun onExpressionsOpen() = onExpressionTab(lastExpressionTab)

    fun onExpressionsClose() = _uiState.update { it.copy(expressions = null) }

    /** A tab chosen; stickers and GIFs are fetched the first time theirs opens. */
    fun onExpressionTab(tab: ExpressionTab) {
        lastExpressionTab = tab
        _uiState.update { it.copy(expressions = tab) }
        val state = _uiState.value
        when (tab) {
            ExpressionTab.Stickers -> if (state.stickerPicker == null) loadStickers()
            ExpressionTab.Gifs -> if (state.gifPicker == null) {
                _uiState.update { it.copy(gifPicker = GifPickerState()) }
                searchGifs("")
            }
            ExpressionTab.Emoji -> if (state.customEmoji == null) loadCustomEmojiSets()
        }
    }

    /**
     * The sticker tab, opening on what was sent lately — or on the first
     * set, for an account that has sent none yet, rather than on an empty
     * tab explaining why it is empty.
     */
    private fun loadStickers() {
        _uiState.update { it.copy(stickerPicker = StickerPickerState()) }
        viewModelScope.launch {
            var sets = emptyList<StickerSetPreview>()
            var recent = emptyList<StickerContent>()
            attempt(tr("Could not load stickers", "Не удалось загрузить стикеры")) {
                sets = repository.stickerSets()
                recent = repository.recentStickers()
            }
            val first = if (recent.isEmpty()) sets.firstOrNull()?.id else null
            _uiState.update { state ->
                state.copy(
                    stickerPicker = state.stickerPicker?.copy(
                        sets = sets,
                        selected = first ?: RECENT_STICKERS,
                        stickers = recent,
                        isLoading = first != null
                    )
                )
            }
            if (first != null) onStickerSetSelected(first)
        }
    }

    /** A sticker in the chat tapped: its set's sheet, filled in once fetched. */
    fun onStickerSetOpened(setId: Long) {
        if (setId == 0L) return
        _uiState.update { it.copy(openStickerSet = OpenStickerSet(setId)) }
        viewModelScope.launch {
            val info = try {
                repository.stickerSetInfo(setId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _uiState.update { state ->
                when {
                    state.openStickerSet?.setId != setId -> state
                    info == null -> state.copy(
                        openStickerSet = null,
                        errorMessage = tr("Could not open the sticker set", "Не удалось открыть набор стикеров")
                    )
                    else -> state.copy(openStickerSet = OpenStickerSet(setId, info))
                }
            }
        }
    }

    fun onStickerSetClosed() = _uiState.update { it.copy(openStickerSet = null) }

    /** The open set added to the account or taken off. */
    fun onStickerSetInstalledChange(installed: Boolean) {
        val open = _uiState.value.openStickerSet ?: return
        onStickerSetInstalledChange(open.setId, installed)
    }

    /**
     * A set added or taken off — from its sheet, or from the picker's own
     * page for it — and the picker's sets read again with the change, on
     * the tab it was on.
     */
    fun onStickerSetInstalledChange(setId: Long, installed: Boolean) {
        viewModelScope.launch {
            val done = attempt(tr("Could not change your stickers", "Не удалось изменить стикеры")) {
                repository.setStickerSetInstalled(setId, installed)
            }
            if (!done) return@launch
            _uiState.update { state ->
                state.copy(
                    openStickerSet = null,
                    notice = if (installed) tr("Stickers added", "Стикеры добавлены") else tr("Stickers removed", "Стикеры удалены")
                )
            }
            val picker = _uiState.value.stickerPicker ?: return@launch
            if (picker.selected == MANAGE_STICKERS) refreshManagedSets() else loadStickers()
        }
    }

    /** One of the account's sets moved [by] places, from the picker's page; the whole order goes to Telegram. */
    fun onStickerSetMoved(setId: Long, by: Int) {
        val sets = _uiState.value.stickerPicker?.sets ?: return
        val order = movedSet(sets.map { it.id }, setId, by)
        if (order == sets.map { it.id }) return
        val byId = sets.associateBy { it.id }
        _uiState.update { state ->
            state.copy(stickerPicker = state.stickerPicker?.copy(sets = order.mapNotNull(byId::get)))
        }
        viewModelScope.launch {
            val done = attempt(tr("Could not move the set", "Не удалось переместить набор")) {
                repository.reorderStickerSets(order)
            }
            if (!done) refreshManagedSets()
        }
    }

    /** The picker's sets and Telegram's suggestions, read for its last page. */
    private suspend fun refreshManagedSets() {
        var sets: List<StickerSetPreview>? = null
        var trending = emptyList<StickerSetPreview>()
        attempt(tr("Could not load stickers", "Не удалось загрузить стикеры")) {
            sets = repository.stickerSets()
            trending = repository.trendingStickerSets()
        }
        _uiState.update { state ->
            val picker = state.stickerPicker ?: return@update state
            val mine = sets ?: picker.sets
            val ids = mine.map { it.id }.toSet()
            state.copy(
                stickerPicker = picker.copy(
                    sets = mine,
                    trending = trending.filterNot { it.id in ids },
                    isLoading = if (picker.selected == MANAGE_STICKERS) false else picker.isLoading
                )
            )
        }
    }

    fun onStickerSetSelected(setId: Long) {
        _uiState.update { state ->
            state.copy(stickerPicker = state.stickerPicker?.copy(selected = setId, isLoading = true))
        }
        viewModelScope.launch {
            if (setId == MANAGE_STICKERS) {
                refreshManagedSets()
                return@launch
            }
            var stickers = emptyList<StickerContent>()
            attempt(tr("Could not load stickers", "Не удалось загрузить стикеры")) {
                stickers = if (setId == RECENT_STICKERS) {
                    repository.recentStickers()
                } else {
                    repository.stickerSet(setId)
                }
            }
            _uiState.update { state ->
                // Only if that is still the tab: a quick run across the tabs
                // must not end on the stickers of the one passed through.
                if (state.stickerPicker?.selected != setId) state
                else state.copy(stickerPicker = state.stickerPicker.copy(stickers = stickers, isLoading = false))
            }
        }
    }

    /**
     * Sent at once, answering the message being replied to, if any. The
     * panel stays up, as it does in every Telegram client: stickers are
     * often sent two at a time.
     */
    fun onStickerPicked(sticker: StickerContent) {
        val answering = _uiState.value.replyTo
        _uiState.update { it.copy(replyTo = null) }
        viewModelScope.launch {
            attempt(tr("Could not send the sticker", "Не удалось отправить стикер")) {
                repository.sendSticker(chatId, sticker, answering?.id)
            }
        }
    }

    /**
     * A still sticker, made into a picture by the screen, sent as a photo —
     * answering the message being replied to, as a sticker would.
     */
    fun onStickerImage(path: String?) {
        if (path == null) {
            _uiState.update { it.copy(errorMessage = tr("This sticker cannot be sent as an image", "Этот стикер нельзя отправить картинкой")) }
            return
        }
        val answering = _uiState.value.replyTo
        _uiState.update { it.copy(replyTo = null) }
        viewModelScope.launch {
            attempt(tr("Could not send the image", "Не удалось отправить картинку")) {
                repository.sendMessage(chatId, "", AttachmentDraft.Photos(listOf("file://$path")), answering?.id)
            }
        }
    }

    private var gifSearch: Job? = null

    /**
     * What is typed into the GIF search, asked of Telegram once typing
     * pauses — each letter a request to a bot would be most of them wasted.
     * Empty goes back to the saved GIFs.
     */
    fun onGifQueryChange(query: String) {
        _uiState.update { it.copy(gifPicker = (it.gifPicker ?: GifPickerState()).copy(query = query)) }
        searchGifs(query, pause = GIF_SEARCH_PAUSE_MILLIS)
    }

    private fun searchGifs(query: String, pause: Long = 0) {
        gifSearch?.cancel()
        gifSearch = viewModelScope.launch {
            delay(pause)
            _uiState.update { it.copy(gifPicker = it.gifPicker?.copy(isLoading = true)) }
            var gifs = emptyList<GifItem>()
            attempt(tr("Could not load GIFs", "Не удалось загрузить GIF")) {
                gifs = if (query.isBlank()) repository.savedGifs() else repository.searchGifs(query)
            }
            _uiState.update { state ->
                if (state.gifPicker?.query != query) state
                else state.copy(gifPicker = state.gifPicker.copy(gifs = gifs, isLoading = false))
            }
        }
    }

    /** A GIF on screen: its poster and its clip fetched, and put in its place. */
    fun onGifVisible(gif: GifItem) {
        val video = gif.video
        if (video.path != null) return
        viewModelScope.launch {
            val thumb = video.thumbPath ?: video.thumbFileId?.let { repository.downloadFile(it) }
            val clip = video.fileId?.let { repository.downloadFile(it) }
            _uiState.update { state ->
                val picker = state.gifPicker ?: return@update state
                state.copy(
                    gifPicker = picker.copy(
                        gifs = picker.gifs.map {
                            if (it.id != gif.id) it
                            else it.copy(video = it.video.copy(thumbPath = thumb ?: it.video.thumbPath, path = clip))
                        }
                    )
                )
            }
        }
    }

    /** Sent at once, like a sticker, and the panel stays up. */
    fun onGifPicked(gif: GifItem) {
        val answering = _uiState.value.replyTo
        _uiState.update { it.copy(replyTo = null) }
        viewModelScope.launch {
            attempt(tr("Could not send the GIF", "Не удалось отправить GIF")) {
                repository.sendGif(chatId, gif, answering?.id)
            }
        }
    }

    /** A file by TDLib's id, for what draws one without a state holder; see LocalFileLoader. */
    suspend fun loadFile(fileId: Int): String? = repository.downloadFile(fileId)

    /** A custom emoji's sticker, for a Premium reaction; see LocalCustomEmojiLoader. */
    suspend fun loadCustomEmoji(id: Long): StickerContent? =
        try {
            repository.customEmoji(listOf(id))[id]
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    fun onAttachmentSheetOpenChange(open: Boolean) =
        _uiState.update { it.copy(attachmentSheetOpen = open) }

    fun onAttachmentPicked(draft: AttachmentDraft) =
        // Closing here rather than where the picker is launched: the sheet has
        // to stay up while the system picker is in front of it, or coming back
        // from a cancelled pick lands on the composer with nothing explained.
        // Photos join the ones already waiting (2.0), up to an album's ten.
        _uiState.update { it.copy(pendingAttachment = it.pendingAttachment.plus(draft), attachmentSheetOpen = false) }

    fun onAttachmentCleared() = _uiState.update { it.copy(pendingAttachment = null) }

    /**
     * Something shared from another app (2.1): its words after whatever is
     * typed already, its things as the attachment — in the composer, to be
     * looked at and sent, never sent unseen.
     */
    fun onShareReceived(text: String, draft: AttachmentDraft?) {
        if (text.isNotBlank()) {
            val typed = _uiState.value.draft
            onDraftChange(if (typed.isBlank()) text else "$typed\n$text")
        }
        if (draft != null) onAttachmentPicked(draft)
    }

    /** One photo or file taken out of the tray above the composer. */
    fun onAttachmentRemoved(index: Int) =
        _uiState.update { it.copy(pendingAttachment = it.pendingAttachment?.without(index)) }

    /** One dragged to another place in the tray, which is its place in the album. */
    fun onAttachmentMoved(from: Int, to: Int) =
        _uiState.update { it.copy(pendingAttachment = it.pendingAttachment?.moved(from, to)) }

    /** Answering a message cancels an edit in progress, and vice versa. */
    fun onReplyTo(message: ChatMessage) =
        _uiState.update { it.copy(replyTo = message, editing = null, replyQuote = null) }

    /**
     * Answering with part of a message quoted (2.0): [start] to [end] of its
     * text, chosen in the Quote dialog. The whole of it is an ordinary reply.
     */
    fun onQuote(message: ChatMessage, start: Int, end: Int) {
        val from = start.coerceIn(0, message.text.length)
        val to = end.coerceIn(from, message.text.length)
        val part = message.text.substring(from, to)
        val quote = if (part.isBlank() || part.length == message.text.length) null else part to from
        _uiState.update { it.copy(replyTo = message, editing = null, replyQuote = quote) }
    }

    fun onEdit(message: ChatMessage) =
        _uiState.update { it.copy(editing = message, replyTo = null, replyQuote = null, draft = message.text) }

    fun onComposerBannerCancelled() = _uiState.update {
        // Cancelling an edit throws the draft away too: it was the old text,
        // put there to be amended, not something the person typed.
        if (it.editing != null) it.copy(editing = null, replyTo = null, replyQuote = null, draft = "")
        else it.copy(replyTo = null, replyQuote = null)
    }

    /**
     * Sends the draft, or saves the edit.
     *
     * The composer is cleared before the request rather than after it, so a
     * second tap while the first is on its way has nothing to send twice.
     * Nothing is fetched afterwards: the message arrives through
     * [TelegramRepository.messageUpdates] like any other, and an edit is
     * drawn at once and confirmed the same way. A refusal puts back what was
     * typed, unless something new has been typed since.
     */
    fun onSend(options: SendOptions = SendOptions()) {
        val state = _uiState.value
        val text = state.draft
        val attachment = state.pendingAttachment
        if (text.isBlank() && attachment == null) return
        val amending = state.editing
        val answering = state.replyTo
        val quoting = state.replyQuote
        val withEmoji = picked.toList()
        picked.clear()

        _uiState.update {
            it.copy(draft = "", pendingAttachment = null, replyTo = null, replyQuote = null, editing = null)
        }
        ownActivity.sent()
        // A new message goes at the end of the conversation, so that is where
        // the list has to be to show it — not in a stretch of the past.
        if (amending == null) onJumpToLatest()
        if (amending != null) applyUpdate(MessageUpdate.Edited(chatId, amending.id, text))

        viewModelScope.launch {
            val sent = if (amending != null) {
                attempt(tr("Could not save the edit", "Не удалось сохранить изменение")) {
                    repository.editMessage(chatId, amending.id, text)
                }
            } else {
                attempt(tr("Could not send", "Не удалось отправить")) {
                    repository.sendMessage(chatId, text, attachment, answering?.id, picked = withEmoji, quote = quoting, options = options)
                }
            }
            if (sent) return@launch
            _uiState.update {
                if (it.draft.isNotEmpty() || it.pendingAttachment != null) it
                else it.copy(
                    draft = text,
                    pendingAttachment = attachment,
                    replyTo = answering,
                    replyQuote = quoting,
                    editing = amending
                )
            }
            // The edit was drawn before it was refused; the server's copy is
            // the one to show.
            if (amending != null) reload()
        }
    }

    /**
     * A photo waiting in the tray, edited (2.2): [edited] takes its place,
     * when there is a new picture, and the spoiler is set on whichever one
     * stands there now.
     */
    fun onPhotoEdited(original: String, edited: String?, spoiler: Boolean) = _uiState.update { state ->
        val photos = state.pendingAttachment as? AttachmentDraft.Photos ?: return@update state
        val replaced = if (edited != null) photos.replaced(original, edited) else photos
        state.copy(pendingAttachment = replaced.withSpoiler(edited ?: original, spoiler))
    }

    /**
     * The photos waiting, sent as files — uncompressed, as "Send as files"
     * in the send button's menu has it (2.2) — with whatever was typed.
     */
    fun onSendAsFiles() {
        val photos = _uiState.value.pendingAttachment as? AttachmentDraft.Photos ?: return
        _uiState.update { it.copy(pendingAttachment = photos.asFiles()) }
        onSend()
    }

    // ── reacting ─────────────────────────────────────────────────────────

    fun onReactionsRequested(message: ChatMessage) =
        _uiState.update { it.copy(reactingTo = message) }

    suspend fun reactionSenders(message: ChatMessage, emoji: String, offset: String): ReactionSenders =
        repository.reactionSenders(chatId, message.id, emoji, offset)

    fun onReactionPickerDismissed() = _uiState.update { it.copy(reactingTo = null) }

    /**
     * Redraws the row immediately and tells the server afterwards.
     *
     * No reload follows. The optimistic result is what the backends apply to
     * their own copy as well, so re-opening the chat agrees with it; reloading
     * here would replace a correct row with an identical one and flicker for
     * nothing.
     */
    fun onReactionToggled(message: ChatMessage, emoji: String) {
        _uiState.update { state ->
            state.copy(reactingTo = null).mapMessage(message.id) {
                it.copy(reactions = toggleReaction(it.reactions, emoji))
            }
        }
        viewModelScope.launch {
            val done = attempt(tr("Could not react", "Не удалось поставить реакцию")) {
                repository.toggleReaction(chatId, message.id, emoji)
            }
            // In Saved Messages a reaction is a tag: the row of them follows.
            if (done && _uiState.value.detail?.chat?.isSavedMessages == true) loadSavedTags()
            // Toggling is its own inverse, so a refusal is undone by drawing
            // the same tap again.
            if (!done) _uiState.update { state ->
                state.mapMessage(message.id) {
                    it.copy(reactions = toggleReaction(it.reactions, emoji))
                }
            }
        }
    }

    /**
     * Rewrites one message wherever it happens to live.
     *
     * A message is in [ChatUiState.detail] or in [ChatUiState.olderMessages]
     * depending on whether it arrived with the chat or was paged in, and a
     * caller that has one in hand has no reason to know which.
     */
    private fun ChatUiState.mapMessage(
        messageId: Long,
        transform: (ChatMessage) -> ChatMessage
    ): ChatUiState = copy(
        // let rather than ?.copy(detail.messages): a safe call smart-casts its
        // receiver, not the same property named again in the arguments.
        detail = detail?.let { chat ->
            chat.copy(
                messages = chat.messages.map {
                    if (it.id == messageId) transform(it) else it
                }
            )
        },
        olderMessages = olderMessages.map { if (it.id == messageId) transform(it) else it },
        detachedWindow = detachedWindow?.map { if (it.id == messageId) transform(it) else it }
    )

    // ── polls and bots ───────────────────────────────────────────────────

    /**
     * Votes, drawing the result at once the way a reaction is drawn. A
     * refusal puts the poll back as it was; an acceptance needs nothing,
     * since the server's counts arrive as a [MessageUpdate.PollChanged].
     */
    /** A checklist's task ticked or unticked (2.9.1), drawn at once and undone if Telegram refuses. */
    fun onChecklistToggle(message: ChatMessage, taskId: Int) {
        val before = message.checklist ?: return
        val task = before.tasks.firstOrNull { it.id == taskId } ?: return
        if (!before.canMarkDone) return
        _uiState.update { state ->
            state.mapMessage(message.id) { it.copy(checklist = before.toggled(taskId, tr("You", "Вы"))) }
        }
        viewModelScope.launch {
            val done = attempt(tr("Could not tick it off", "Не удалось отметить")) {
                repository.markChecklistTask(chatId, message.id, taskId, !task.isDone)
            }
            if (!done) _uiState.update { state -> state.mapMessage(message.id) { it.copy(checklist = before) } }
        }
    }

    /**
     * A checklist sent (2.9.1): a title and a task a line. Making one is
     * Premium on Telegram's side, which the error says when it is not.
     */
    fun onSendChecklist(title: String, lines: String) {
        val (name, tasks) = checklistDraft(title, lines) ?: return
        viewModelScope.launch {
            runCatching { repository.sendChecklist(chatId, name, tasks) }.onFailure { failure ->
                _uiState.update {
                    it.copy(
                        errorMessage = if (failure.message.orEmpty().contains("PREMIUM", ignoreCase = true)) {
                            tr("Checklists need Telegram Premium", "Чек-листы — в Telegram Premium")
                        } else {
                            tr("Could not send the checklist", "Не удалось отправить чек-лист")
                        }
                    )
                }
            }
        }
    }

    fun onVote(message: ChatMessage, chosen: Set<Int>) {
        val before = message.poll ?: return
        _uiState.update { state ->
            state.mapMessage(message.id) { it.copy(poll = before.withVote(chosen)) }
        }
        viewModelScope.launch {
            val done = attempt(if (chosen.isEmpty()) tr("Could not retract the vote", "Не удалось отозвать голос") else tr("Could not vote", "Не удалось проголосовать")) {
                repository.votePoll(chatId, message.id, chosen.sorted())
            }
            if (!done) _uiState.update { state ->
                state.mapMessage(message.id) { it.copy(poll = before) }
            }
        }
    }

    /**
     * A bot button that needs the bot. Links and copying never reach here —
     * the screen does those itself.
     */
    fun onBotButton(message: ChatMessage, button: InlineButton) {
        when (val action = button.action) {
            is ButtonAction.Callback -> viewModelScope.launch {
                attempt(tr("The bot did not answer", "Бот не ответил")) {
                    val answer = repository.pressButton(chatId, message.id, action.data)
                    if (answer != null) _uiState.update { it.copy(botAnswer = answer) }
                }
            }
            else -> Unit
        }
    }

    fun onBotAnswerShown() = _uiState.update { it.copy(botAnswer = null) }

    /** A key of the bot's keyboard: its text goes out as a message. */
    fun onReplyKey(text: String) {
        if (text.isBlank()) return
        onJumpToLatest()
        viewModelScope.launch {
            attempt(tr("Could not send", "Не удалось отправить")) { repository.sendMessage(chatId, text) }
        }
    }

    // ── pinning ──────────────────────────────────────────────────────────

    /** Pins or unpins, drawn at once and put back if the server refuses. */
    fun onPinToggled(message: ChatMessage) {
        val pin = !message.isPinned
        applyUpdate(MessageUpdate.PinChanged(chatId, message.id, pin))
        viewModelScope.launch {
            val done = attempt(if (pin) tr("Could not pin", "Не удалось закрепить") else tr("Could not unpin", "Не удалось открепить")) {
                repository.setMessagePinned(chatId, message.id, pin)
            }
            if (!done) applyUpdate(MessageUpdate.PinChanged(chatId, message.id, !pin))
        }
    }

    // ── writing a poll ───────────────────────────────────────────────────

    fun onPollOpen() = _uiState.update { it.copy(pollDraft = PollDraft(), attachmentSheetOpen = false) }

    fun onPollChange(draft: PollDraft) = _uiState.update { it.copy(pollDraft = draft) }

    fun onPollDismiss() = _uiState.update { it.copy(pollDraft = null) }

    /** Sends the poll being written; a refusal keeps the form as it was. */
    fun onPollSend() {
        val draft = _uiState.value.pollDraft ?: return
        if (!draft.canSend) return
        _uiState.update { it.copy(pollDraft = null) }
        onJumpToLatest()
        viewModelScope.launch {
            val sent = attempt(tr("Could not send the poll", "Не удалось отправить опрос")) { repository.sendPoll(chatId, draft) }
            if (!sent) _uiState.update { it.copy(pollDraft = draft) }
        }
    }

    // ── scheduled messages ───────────────────────────────────────────────

    /**
     * Schedules what is typed for [sendAt], epoch seconds. The composer is
     * cleared as for a send; the message goes to the scheduled list, not
     * the conversation, and a snackbar says when it will go.
     */
    fun onSchedule(sendAt: Long, nowSeconds: Long = System.currentTimeMillis() / 1000) {
        val state = _uiState.value
        val text = state.draft
        if (text.isBlank() || state.pendingAttachment != null || state.editing != null) return
        if (!isValidSchedule(sendAt, nowSeconds)) {
            _uiState.update { it.copy(errorMessage = tr("Pick a time in the future", "Выберите время в будущем")) }
            return
        }
        val answering = state.replyTo
        _uiState.update { it.copy(draft = "", replyTo = null) }
        viewModelScope.launch {
            val done = attempt(tr("Could not schedule", "Не удалось запланировать")) {
                repository.sendMessage(chatId, text, replyToId = answering?.id, sendAt = sendAt)
            }
            _uiState.update {
                if (done) it.copy(notice = tr("Scheduled for ${scheduleLabel(sendAt, nowSeconds, ZoneId.systemDefault())}", "Запланировано на ${scheduleLabel(sendAt, nowSeconds, ZoneId.systemDefault())}"))
                else if (it.draft.isEmpty()) it.copy(draft = text, replyTo = answering)
                else it
            }
        }
    }

    /**
     * A note in Saved Messages as a reminder (2.9): its words sent to Saved
     * Messages again at [sendAt], epoch seconds — Telegram's scheduled
     * message, which arrives with a notification, as the official client's
     * reminders do. A note with no words is reminded of by what it holds.
     */
    fun onRemind(note: List<ChatMessage>, sendAt: Long, nowSeconds: Long = System.currentTimeMillis() / 1000) {
        if (!isValidSchedule(sendAt, nowSeconds)) {
            _uiState.update { it.copy(errorMessage = tr("Pick a time in the future", "Выберите время в будущем")) }
            return
        }
        val words = noteBody(note).ifEmpty { note.firstNotNullOfOrNull(::noteAttachment) ?: tr("Note", "Заметка") }
        val text = "⏰ $words"
        viewModelScope.launch {
            val done = attempt(tr("Could not set the reminder", "Не удалось поставить напоминание")) {
                repository.sendMessage(chatId, text, sendAt = sendAt)
            }
            if (done) {
                _uiState.update {
                    it.copy(notice = tr("Reminder for ${scheduleLabel(sendAt, nowSeconds, ZoneId.systemDefault())}", "Напомню ${scheduleLabel(sendAt, nowSeconds, ZoneId.systemDefault())}"))
                }
            }
        }
    }

    fun onScheduledOpen() {
        _uiState.update { it.copy(scheduled = it.scheduled ?: emptyList()) }
        refreshScheduled()
    }

    fun onScheduledDismiss() = _uiState.update { it.copy(scheduled = null) }

    private fun refreshScheduled() {
        viewModelScope.launch {
            val waiting = runCatching { repository.scheduledMessages(chatId) }.getOrDefault(emptyList())
            _uiState.update { if (it.scheduled == null) it else it.copy(scheduled = waiting) }
        }
    }

    fun onScheduledSendNow(message: ChatMessage) {
        _uiState.update { state -> state.copy(scheduled = state.scheduled?.filterNot { it.id == message.id }) }
        viewModelScope.launch {
            attempt(tr("Could not send", "Не удалось отправить")) { repository.sendScheduledNow(chatId, message.id) }
            refreshScheduled()
        }
    }

    fun onScheduledDelete(message: ChatMessage) {
        _uiState.update { state -> state.copy(scheduled = state.scheduled?.filterNot { it.id == message.id }) }
        viewModelScope.launch {
            attempt(tr("Could not delete", "Не удалось удалить")) { repository.deleteMessage(chatId, message.id, forEveryone = true) }
            refreshScheduled()
        }
    }

    fun onNoticeShown() = _uiState.update { it.copy(notice = null) }

    // ── contacts and places ──────────────────────────────────────────────

    /** A contact card's Add: into this account's contacts, by its number. */
    fun onContactAdd(contact: ContactContent) {
        viewModelScope.launch {
            var added: Long? = null
            val done = attempt(tr("Could not add the contact", "Не удалось добавить контакт")) {
                added = repository.addContact(contact.phoneNumber, contact.firstName, contact.lastName)
            }
            if (done) {
                val name = contact.displayName.ifBlank { contact.phoneNumber }
                _uiState.update {
                    it.copy(notice = if (added != null) tr("$name added to contacts", "$name в контактах") else tr("$name is not on Telegram", "$name нет в Telegram"))
                }
            }
        }
    }

    /** Where this phone is, sent as a place, answering the reply if there is one. */
    fun onSendLocation(latitude: Double, longitude: Double, accuracyMeters: Double) {
        val answering = _uiState.value.replyTo
        _uiState.update { it.copy(replyTo = null) }
        viewModelScope.launch {
            attempt(tr("Could not send the location", "Не удалось отправить геопозицию")) {
                repository.sendLocation(chatId, latitude, longitude, accuracyMeters, answering?.id)
            }
        }
    }

    /** The sheet of contacts to send one of, from the attachment sheet. */
    fun onContactPickerOpen() {
        _uiState.update { it.copy(attachmentSheetOpen = false, contactPicker = emptyList()) }
        viewModelScope.launch {
            var contacts = emptyList<TelegramUser>()
            attempt(tr("Could not load contacts", "Не удалось загрузить контакты")) { contacts = repository.contacts() }
            _uiState.update { state -> if (state.contactPicker == null) state else state.copy(contactPicker = contacts) }
        }
    }

    fun onContactPickerDismiss() = _uiState.update { it.copy(contactPicker = null) }

    /** Sends [user]'s card, answering the message being replied to, if any. */
    fun onContactPicked(user: TelegramUser) {
        val answering = _uiState.value.replyTo
        _uiState.update { it.copy(contactPicker = null, replyTo = null) }
        viewModelScope.launch {
            attempt(tr("Could not send the contact", "Не удалось отправить контакт")) {
                repository.sendContact(
                    chatId,
                    ContactContent(
                        firstName = user.firstName,
                        lastName = user.lastName,
                        phoneNumber = user.phoneNumber.orEmpty(),
                        userId = user.id
                    ),
                    answering?.id
                )
            }
        }
    }

    /**
     * The chat's invite link revoked and a new one made — or the first made,
     * where there was none. Only an admin who may invite can; anyone else
     * hears the server's no.
     */
    fun onRenewInviteLink() {
        viewModelScope.launch {
            var link: String? = null
            val done = attempt(tr("Could not make an invite link", "Не удалось создать ссылку-приглашение")) { link = repository.renewInviteLink(chatId) }
            if (done && link != null) _uiState.update { it.copy(inviteLink = link) }
        }
    }

    /**
     * A message's text in the phone's own language (1.8), by Telegram's
     * translator — the one the official client uses, so the result is the
     * same. The dialog opens at once and fills when the answer comes.
     */
    fun onTranslate(message: ChatMessage, language: String) {
        if (message.text.isBlank()) return
        _uiState.update { it.copy(translation = Translation(message.id, language)) }
        viewModelScope.launch {
            var translated: String? = null
            val done = attempt(tr("Could not translate it", "Не удалось перевести")) {
                translated = repository.translateMessage(message.chatId, message.id, language)
            }
            _uiState.update { state ->
                val open = state.translation?.takeIf { it.messageId == message.id } ?: return@update state
                val text = translated
                when {
                    done && text != null -> state.copy(translation = open.copy(text = text))
                    // A failure has said so through the notice already.
                    done -> state.copy(translation = null, notice = tr("Nothing to translate", "Нечего переводить"))
                    else -> state.copy(translation = null)
                }
            }
        }
    }

    /**
     * Saved Messages' tags, read once the chat is known to be Saved Messages
     * and again when a reaction changes; nothing for any other chat.
     */
    private fun loadSavedTags() {
        viewModelScope.launch {
            val tags = runCatching { repository.savedTags(savedTopicId) }.getOrDefault(emptyList())
            _uiState.update { state ->
                val selected = state.selectedTag?.takeIf { chosen -> tags.any { it.reaction == chosen } }
                state.copy(
                    savedTags = tags,
                    selectedTag = selected,
                    taggedMessages = if (selected == null) null else state.taggedMessages
                )
            }
        }
    }

    /** A tag chosen to show only its messages, or chosen again to show them all. */
    fun onSavedTagSelected(reaction: String) {
        if (_uiState.value.selectedTag == reaction) {
            _uiState.update { it.copy(selectedTag = null, taggedMessages = null) }
            return
        }
        _uiState.update { it.copy(selectedTag = reaction) }
        viewModelScope.launch {
            var tagged: List<ChatMessage>? = null
            attempt(tr("Could not show the tag", "Не удалось показать тег")) {
                tagged = repository.savedMessagesTagged(reaction, savedTopicId)
            }
            _uiState.update { state ->
                if (state.selectedTag != reaction) state
                else if (tagged == null) state.copy(selectedTag = null)
                else state.copy(taggedMessages = tagged)
            }
        }
    }

    fun onSavedTagNaming(tag: SavedTag?) = _uiState.update { it.copy(namingTag = tag) }

    fun onSavedTagNamed(label: String) {
        val tag = _uiState.value.namingTag ?: return
        _uiState.update { it.copy(namingTag = null) }
        viewModelScope.launch {
            val done = attempt(tr("Could not name the tag", "Не удалось назвать тег")) {
                repository.setSavedTagLabel(tag.reaction, label)
            }
            if (done) loadSavedTags()
        }
    }

    /**
     * A voice message written down (2.7), or the words put away again. The
     * words are Telegram's — asked for once, then kept with the message —
     * and a refusal (Premium's, past the free tries) comes back as a notice.
     */
    fun onTranscribe(message: ChatMessage) {
        val id = message.id
        val state = _uiState.value
        when {
            id in state.transcribing -> return
            id in state.transcripts -> {
                _uiState.update { it.copy(transcripts = it.transcripts - id) }
                return
            }
        }
        message.transcript?.let { known ->
            _uiState.update { it.copy(transcripts = it.transcripts + (id to known)) }
            return
        }
        _uiState.update { it.copy(transcribing = it.transcribing + id) }
        viewModelScope.launch {
            val heard = runCatching { repository.recognizeSpeech(message.chatId, id) }
            _uiState.update { now ->
                val text = heard.getOrNull()
                val done = now.copy(transcribing = now.transcribing - id)
                when {
                    text != null -> done.copy(transcripts = done.transcripts + (id to text))
                    heard.isFailure && heard.exceptionOrNull()?.message.orEmpty().contains("PREMIUM", ignoreCase = true) ->
                        done.copy(notice = tr("Voice to text needs Telegram Premium", "Расшифровка голосовых — в Telegram Premium"))
                    else -> done.copy(notice = tr("Could not write it down", "Не удалось расшифровать"))
                }
            }
        }
    }

    /**
     * A channel post's comments (2.0): where they live is asked for — the
     * discussion group and the thread in it — and [open] goes there.
     */
    fun onOpenComments(message: ChatMessage, open: (CommentThread) -> Unit) {
        viewModelScope.launch {
            val thread = runCatching { repository.commentThread(message.chatId, message.id) }.getOrNull()
            if (thread == null) {
                _uiState.update { it.copy(notice = tr("Comments could not be opened", "Не удалось открыть комментарии")) }
            } else {
                open(thread)
            }
        }
    }

    // ── inline bots and Mini Apps (2.0) ──────────────────────────────────

    /** "@bot query" as typed, or null; see onDraftChange. */
    private val inlineQuery = MutableStateFlow<InlineQuery?>(null)

    /**
     * Asks the bot named at the start of the composer, as the typing settles:
     * each new keystroke cancels the question before it, and the pause
     * before asking is what keeps one question per word rather than per
     * letter. Thumbnails are fetched after the answers are shown.
     */
    private fun askInlineBots() {
        viewModelScope.launch {
            inlineQuery.collectLatest { query ->
                if (query == null) {
                    _uiState.update { it.copy(inline = null) }
                    return@collectLatest
                }
                delay(INLINE_PAUSE_MS)
                val bot = runCatching { repository.inlineBot(query.botUsername) }.getOrNull()
                if (bot == null) {
                    _uiState.update { it.copy(inline = null) }
                    return@collectLatest
                }
                _uiState.update { state ->
                    val before = state.inline?.takeIf { it.bot.userId == bot.userId }
                    state.copy(inline = InlinePanel(bot, query.query, results = before?.results.orEmpty(), isLoading = true))
                }
                val answer = runCatching { repository.inlineResults(bot.userId, chatId, query.query) }.getOrNull()
                _uiState.update {
                    it.copy(
                        inline = InlinePanel(
                            bot = bot,
                            query = query.query,
                            results = answer?.results.orEmpty(),
                            queryId = answer?.queryId ?: 0L,
                            nextOffset = answer?.nextOffset.orEmpty()
                        )
                    )
                }
                fetchInlineThumbs(answer?.results.orEmpty())
            }
        }
    }

    private suspend fun fetchInlineThumbs(results: List<InlineResult>) = coroutineScope {
        results.filter { it.thumbPath == null && it.thumbFileId != null }.take(INLINE_THUMBS).forEach { result ->
            launch {
                val path = runCatching { repository.downloadFile(result.thumbFileId!!) }.getOrNull() ?: return@launch
                _uiState.update { state ->
                    val panel = state.inline ?: return@update state
                    state.copy(
                        inline = panel.copy(
                            results = panel.results.map { if (it.id == result.id) it.copy(thumbPath = path) else it }
                        )
                    )
                }
            }
        }
    }

    /** The end of the panel was reached: the bot's next page, when it has one. */
    fun onInlineMore() {
        val panel = _uiState.value.inline ?: return
        if (panel.nextOffset.isEmpty() || panel.isLoading) return
        _uiState.update { it.copy(inline = panel.copy(isLoading = true)) }
        viewModelScope.launch {
            val more = runCatching {
                repository.inlineResults(panel.bot.userId, chatId, panel.query, panel.nextOffset)
            }.getOrNull()
            _uiState.update { state ->
                val now = state.inline?.takeIf { it.queryId == panel.queryId } ?: return@update state
                state.copy(
                    inline = now.copy(
                        results = (now.results + more?.results.orEmpty()).distinctBy { it.id },
                        nextOffset = more?.nextOffset.orEmpty(),
                        isLoading = false
                    )
                )
            }
            fetchInlineThumbs(more?.results.orEmpty())
        }
    }

    /** A result picked: it goes into the chat as the bot made it, and the composer empties. */
    fun onInlineResultPicked(result: InlineResult) {
        val state = _uiState.value
        val panel = state.inline ?: return
        val answering = state.replyTo
        inlineQuery.value = null
        _uiState.update { it.copy(draft = "", replyTo = null, inline = null) }
        onJumpToLatest()
        viewModelScope.launch {
            attempt(tr("Could not send", "Не удалось отправить")) {
                repository.sendInlineResult(chatId, panel.queryId, result.id, answering?.id)
            }
        }
    }

    /**
     * A Mini App button: opened inside the client when Telegram allows it,
     * as a link through [fallback] when it does not — a bot that is not the
     * message's sender, or a server that refuses.
     */
    fun onOpenWebApp(message: ChatMessage, url: String, theme: WebAppTheme, fallback: (String) -> Unit) {
        val botId = message.senderId?.takeIf { it > 0 }
        if (botId == null) {
            fallback(url)
            return
        }
        viewModelScope.launch {
            val session = runCatching { repository.openWebApp(chatId, botId, url, theme) }.getOrNull()
            if (session == null) {
                fallback(url)
            } else {
                _uiState.update { it.copy(webApp = OpenWebApp(session, message.senderName?.ifBlank { null } ?: tr("Mini App", "Мини-приложение"))) }
            }
        }
    }

    fun onWebAppClosed() {
        val open = _uiState.value.webApp ?: return
        _uiState.update { it.copy(webApp = null) }
        viewModelScope.launch { repository.closeWebApp(open.session.launchId) }
    }

    /** Messages already asked to be translated, so each is asked once. */
    private val autoTranslated = mutableSetOf<Long>()

    /** Replies whose original has been asked for, so each is asked once. */
    private val askedQuotes = mutableSetOf<Long>()

    // Started here, below every field the three read, and not in the first
    // init: viewModelScope runs on Main.immediate, so a launch made while
    // the view model is being built runs at once — before any property
    // declared further down has been given its value. Started from the top
    // init, the first collect found autoTranslated still null.
    init {
        translateAsTheyCome()
        askInlineBots()
        fetchMissingQuotes()
    }

    /**
     * A reply whose original is outside the loaded window had nothing to
     * show but "Reply / Message" (seen on the owner's phone, 7 October).
     * Each such reply now has its original fetched by itself — once — and
     * the quote drawn from it; one that is gone says so.
     */
    private fun fetchMissingQuotes() {
        viewModelScope.launch {
            _uiState.map { it.history }.distinctUntilChanged()
                .collect { history ->
                    for (reply in history.visible()) {
                        if (reply.replyToId == null || reply.replyToSender != null || !askedQuotes.add(reply.id)) continue
                        val id = reply.id
                        launch {
                            val original = runCatching { repository.repliedMessage(chatId, id) }.getOrNull()
                            val quote = if (original == null) {
                                FetchedQuote(sender = null, text = tr("Deleted message", "Удалённое сообщение"))
                            } else {
                                FetchedQuote(
                                    sender = if (original.isOutgoing) tr("You", "Вы") else original.senderName,
                                    text = original.text.ifBlank { tr("Attachment", "Вложение") }
                                )
                            }
                            _uiState.update { it.copy(fetchedQuotes = it.fetchedQuotes + (id to quote)) }
                        }
                    }
                }
        }
    }

    /**
     * The chat's Translate messages (2.0): while it is on, every incoming
     * text in the window — the newest [AUTO_TRANSLATE_WINDOW] — and each one
     * that arrives is put into the phone's language, one at a time. Telegram
     * refusing (it can, without Premium) turns it off and says so.
     */
    private fun translateAsTheyCome() {
        viewModelScope.launch {
            combine(
                combine(AutoTranslate.chats, AutoTranslate.allowed) { chats, allowed -> allowed && chatId in chats }
                    .distinctUntilChanged(),
                _uiState.map { it.history }.distinctUntilChanged()
            ) { on, history -> if (on) history else null }
                .distinctUntilChanged()
                .conflate()
                .collect { history ->
                    if (history == null) {
                        autoTranslated.clear()
                        if (_uiState.value.translations.isNotEmpty()) {
                            _uiState.update { it.copy(translations = emptyMap()) }
                        }
                        return@collect
                    }
                    val language = java.util.Locale.getDefault().language.ifBlank { "en" }
                    val ids = history.visible().asReversed().asSequence()
                        .filter { !it.isOutgoing && it.text.isNotBlank() }
                        .take(AUTO_TRANSLATE_WINDOW).map { it.id }.toList()
                    for (id in ids.asReversed()) {
                        if (!autoTranslated.add(id)) continue
                        val message = _uiState.value.messages.firstOrNull { it.id == id } ?: continue
                        val text = try {
                            repository.translateMessage(message.chatId, id, language)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            AutoTranslate.set(chatId, false)
                            _uiState.update { it.copy(notice = tr("Telegram would not translate this chat", "Telegram не стал переводить этот чат")) }
                            return@collect
                        }
                        if (text != null && text != message.text) {
                            _uiState.update { it.copy(translations = it.translations + (id to text)) }
                        }
                    }
                }
        }
    }

    fun onTranslationDismissed() {
        _uiState.update { it.copy(translation = null) }
    }

    /**
     * For geeks → Hide blocked people in groups (1.8, after Nekogram): their
     * messages left out of a group's history, as if they were not there.
     * Asked again on every change of the setting, so someone blocked since
     * the chat opened goes when it is next switched on.
     */
    fun onHideBlocked(on: Boolean) {
        val isGroup = _uiState.value.detail?.chat?.isGroup == true
        if (!on || !isGroup) {
            _uiState.update { it.copy(hiddenSenders = emptySet()) }
            return
        }
        viewModelScope.launch {
            val blocked = runCatching { repository.blockedPeople() }.getOrNull() ?: return@launch
            _uiState.update { it.copy(hiddenSenders = blocked.mapTo(HashSet()) { person -> person.id }) }
        }
    }

    /**
     * For geeks → More in a message's menu (1.8, after Nekogram): the
     * message again in this chat, as a copy; into Saved Messages, as a
     * forward that says where it came from; or its file off the phone.
     */
    fun onMessageExtra(message: ChatMessage, extra: MessageExtra) {
        viewModelScope.launch {
            when (extra) {
                MessageExtra.Repeat -> attempt(tr("Could not repeat it", "Не удалось повторить")) {
                    repository.forwardMessages(chatId, listOf(message.id), chatId, true)
                }
                MessageExtra.SaveToSavedMessages -> {
                    val me = repository.observeAuth().value.me ?: return@launch
                    val done = attempt(tr("Could not save it", "Не удалось сохранить")) {
                        val saved = repository.openPrivateChat(me.id)
                        repository.forwardMessages(chatId, listOf(message.id), saved, false)
                    }
                    if (done) _uiState.update { it.copy(notice = tr("Saved to Saved Messages", "Сохранено в Избранное")) }
                }
                MessageExtra.DeleteFile -> {
                    val fileId = message.downloadedFileId() ?: return@launch
                    val done = attempt(tr("Could not delete the file", "Не удалось удалить файл")) { repository.deleteDownloadedFile(fileId) }
                    if (done) _uiState.update { it.copy(notice = tr("Deleted from this phone", "Удалено с этого телефона")) }
                }
            }
        }
    }

    /**
     * A GIF from a message kept among the saved ones, as the official
     * client's "Add to GIFs" does. The GIF tab is loaded again when it next
     * opens, so it is there.
     */
    fun onSaveGif(message: ChatMessage) {
        val video = message.video ?: return
        viewModelScope.launch {
            val done = attempt(tr("Could not add the GIF", "Не удалось добавить GIF")) { repository.saveGif(video) }
            if (done) _uiState.update { it.copy(notice = tr("Added to GIFs", "Добавлено в GIF"), gifPicker = null) }
        }
    }

    // ── voice ────────────────────────────────────────────────────────────

    // Voice messages play in the app's VoicePlayback, so they go on when
    // this chat is closed; the bubbles here show what it is doing.
    init {
        viewModelScope.launch {
            voice.state.collect { now ->
                val here = now.messageId != null && now.chatId == chatId
                _uiState.update {
                    it.copy(
                        playingVoiceId = if (here && now.isPlaying) now.messageId else null,
                        voiceProgress = if (here) now.progress else 0f,
                        voiceSpeed = now.speed,
                        // A voice message started stops a round video.
                        playingNoteId = if (now.isPlaying) null else it.playingNoteId
                    )
                }
            }
        }
    }

    /**
     * Plays a voice message, stops it, or fetches it first.
     *
     * Tapping the one that is playing stops it, which is the same gesture
     * meaning the opposite thing — the button shows which of the two it is.
     * A message whose file has not arrived is downloaded on the tap rather
     * than on arrival in the window: a conversation of voice notes would
     * otherwise fetch every one of them to play none.
     */
    fun onVoiceToggled(message: ChatMessage) {
        // The one under way, playing or paused from the bar: pause or go on.
        val now = voice.state.value
        if (now.messageId == message.id && now.chatId == chatId) {
            voice.toggle()
            return
        }

        val local = message.voicePath
        if (local != null) {
            start(message.id, local)
            return
        }

        val fileId = message.voiceFileId ?: return
        _uiState.update { it.copy(loadingVoiceId = message.id) }
        viewModelScope.launch {
            val path = repository.downloadFile(fileId)
            _uiState.update { it.copy(loadingVoiceId = null) }
            if (path != null) {
                // Kept on the message too, so a second play does not fetch it
                // again for as long as the window lives.
                _uiState.update { state ->
                    state.mapMessage(message.id) { it.copy(voicePath = path) }
                }
                start(message.id, path)
            }
        }
    }

    /**
     * A round video tapped (2.9.1): it plays, in place of a voice message or
     * another circle, or stops if it was the one playing.
     */
    fun onVideoNoteToggled(message: ChatMessage) {
        if (_uiState.value.playingNoteId == message.id) {
            _uiState.update { it.copy(playingNoteId = null) }
            return
        }
        if (voice.state.value.isPlaying) voice.stop()
        _uiState.update { it.copy(playingNoteId = message.id) }
        onContentOpened(message.id)
    }

    /**
     * A round video played to its end: the next one below it plays, as in
     * Telegram's own app — a run of circles is watched as one.
     */
    fun onVideoNoteEnded(message: ChatMessage) {
        val next = nextVideoNote(_uiState.value.messages, message.id)
        _uiState.update { if (it.playingNoteId == message.id) it.copy(playingNoteId = next?.id) else it }
        next?.let { onContentOpened(it.id) }
    }

    /**
     * The oldest unseen mention here, or with [reactions] the oldest of our
     * messages with an unseen reaction, gone to (2.9.1). Telegram counts it
     * seen once it is on screen.
     */
    fun onNextUnread(reactions: Boolean) {
        if (!_uiState.value.canJumpToChatUnread) return
        jumpJob?.cancel()
        jumpJob = viewModelScope.launch {
            val failure = tr("Could not find unread messages", "Не удалось найти непрочитанные сообщения")
            var target: Long? = null
            if (attempt(failure) { target = repository.nextUnread(chatId, reactions) }) {
                val messageId = target
                if (messageId != null) {
                    jumpToMessage(messageId, markSeen = true)
                } else {
                    _uiState.update {
                        it.copy(errorMessage = if (reactions) {
                            tr("No unread reactions found", "Непрочитанных реакций нет")
                        } else {
                            tr("No unread mentions found", "Непрочитанных упоминаний нет")
                        })
                    }
                }
            }
        }
    }

    /** Voice and round videos one step faster: 1×, 1.5×, 2×. */
    fun onVoiceSpeed() = voice.cycleSpeed()

    /**
     * Moves playback within the message that is playing.
     *
     * A tap on a bar of any other message means play that one instead — the
     * bar is where the finger landed, not a request to seek something that is
     * silent.
     */
    fun onVoiceSeek(message: ChatMessage, fraction: Float) {
        if (voice.state.value.messageId != message.id) {
            onVoiceToggled(message)
            return
        }
        voice.seekTo(fraction)
    }

    /**
     * [messageId] plays, and the chat's voice messages below it after it —
     * a run of five is heard as five, not one and a tap four times more.
     */
    private fun start(messageId: Long, path: String) {
        val messages = _uiState.value.messages
        val message = messages.firstOrNull { it.id == messageId }?.copy(voicePath = path) ?: return
        val after = messages
            .filter { it.id > messageId && it.contentType == MessageContentType.Voice }
            .sortedBy { it.id }
        voice.play(message, after)
        if (voice.state.value.messageId == messageId) onContentOpened(messageId)
    }

    /** Messages whose content has been reported opened, so each is told once. */
    private val openedContent = mutableSetOf<Long>()

    /**
     * A voice or video message was played: tell Telegram, so its sender sees
     * it listened to. Nothing said this before, and friends saw their voice
     * messages unplayed however many times they had been heard.
     */
    fun onContentOpened(messageId: Long) {
        if (!openedContent.add(messageId)) return
        viewModelScope.launch {
            try {
                repository.openMessageContent(chatId, messageId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** The draft the server holds, as far as this chat knows; null until read. */
    private var keptDraft: String? = null
    private var draftRestored = false

    /** The chat's draft, or in a topic the topic's own. */
    private suspend fun saveDraftHere(text: String) {
        if (topicId == 0) repository.saveDraft(chatId, text) else repository.saveTopicDraft(chatId, topicId, text)
    }

    private suspend fun keepDraft(text: String) {
        if (text == keptDraft) return
        keptDraft = text
        try {
            saveDraftHere(text)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A draft that did not save is still in the field; the next
            // keystroke or leaving the chat tries again.
            keptDraft = null
        }
    }

    /**
     * Whether an update belongs on this screen: in a topic, a new message
     * only if it was written in the topic. Anything addressed by id — an
     * edit, a deletion — is about a message already here, or about nothing.
     */
    private fun inThisTopic(update: MessageUpdate): Boolean {
        if (savedTopicId != 0L) {
            return when (update) {
                is MessageUpdate.Added -> update.message.savedTopicId == savedTopicId
                is MessageUpdate.Replaced -> update.message.savedTopicId == savedTopicId
                else -> true
            }
        }
        if (threadId != 0L) {
            return when (update) {
                is MessageUpdate.Added -> update.message.threadId == threadId
                is MessageUpdate.Replaced -> update.message.threadId == threadId
                else -> true
            }
        }
        if (topicId == 0) return true
        return when (update) {
            is MessageUpdate.Added -> update.message.topicId == topicId
            is MessageUpdate.Replaced -> update.message.topicId == topicId
            else -> true
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCleared() {
        // Leaving within the second after the last keystroke would lose it,
        // and this scope is already gone — so the last save outlives it.
        val state = _uiState.value
        if (draftRestored && state.editing == null && state.draft != keptDraft) {
            val text = state.draft
            GlobalScope.launch { runCatching { saveDraftHere(text) } }
        }
        repository.releaseChat(chatId)
        if (topicId != 0) repository.closeOpenTopic(chatId, topicId)
        if (savedTopicId != 0L) repository.closeOpenSavedTopic(chatId, savedTopicId)
        if (threadId != 0L) repository.closeOpenThread(chatId, threadId)
        // Voice messages are not stopped: they are the app's, and go on
        // after the chat is closed, with the bar to stop them.
    }

    /**
     * Fetches a photo the first time its bubble is on screen.
     *
     * Unlike a voice note, a photo is meant to be seen without being asked
     * for, so this is driven by the bubble appearing rather than by a tap. The
     * set of ids already asked for is what stops a message being fetched again
     * every time it scrolls back into view.
     */
    fun onPhotoVisible(message: ChatMessage) {
        // A video's poster, when this is one: the same fetch with a different
        // file behind it, and the same guard against asking twice. A video
        // itself is not fetched here — see onVideoOpened — but a GIF and a
        // round video message are: they are seconds long and meant to be
        // seen without asking, a GIF playing by itself.
        message.video?.let { video ->
            if (message.contentType == MessageContentType.Animation ||
                message.contentType == MessageContentType.VideoNote
            ) {
                fetchVideo(message)
            }
            val thumbId = video.thumbFileId ?: return
            if (video.thumbPath != null || !requestedPhotos.add(thumbId)) return
            viewModelScope.launch {
                val path = repository.downloadFile(thumbId)
                if (path == null) {
                    // Forgotten, so the next time it scrolls into view asks
                    // again — a dropped connection is not a missing poster.
                    requestedPhotos.remove(thumbId)
                    return@launch
                }
                _uiState.update { state ->
                    state.mapMessage(message.id) {
                        it.copy(video = it.video?.copy(thumbPath = path))
                    }
                }
            }
            return
        }
        val fileId = message.photoFileId ?: return
        if (message.photoPath != null || !requestedPhotos.add(fileId)) return
        viewModelScope.launch {
            val path = repository.downloadFile(fileId)
            if (path == null) {
                // See the poster above: failing once must not mean never.
                requestedPhotos.remove(fileId)
                return@launch
            }
            _uiState.update { state ->
                state.mapMessage(message.id) { it.copy(photoPath = path) }
            }
        }
    }

    /** File ids already asked for, so scrolling does not re-request them. */
    private val requestedPhotos = mutableSetOf<Int>()

    /**
     * Opens a photo full-screen.
     *
     * Only one that has arrived: tapping a bubble still loading would open a
     * black screen and a spinner, which is a worse answer than the bubble the
     * finger is already on.
     */
    fun onPhotoOpened(message: ChatMessage) {
        if (message.photoPath == null) return
        _uiState.update { it.copy(viewingPhoto = message) }
    }

    fun onPhotoClosed() = _uiState.update { it.copy(viewingPhoto = null) }

    /**
     * A page of the gallery came into view: a video's file is fetched, as
     * opening it would, and a photo still at its thumbnail gets its full size.
     */
    fun onGalleryPage(message: ChatMessage) {
        when {
            message.video != null && message.contentType == MessageContentType.Video -> fetchVideo(message)
            message.photoPath == null -> onPhotoVisible(message)
        }
    }

    /**
     * Opens a video full-screen, fetching it if it is not here yet.
     *
     * Unlike a photo, this opens before the file has arrived. A video is tens
     * of megabytes and is deliberately not downloaded on sight, so the tap is
     * the first moment anyone asked for it — and a button that sat dead for
     * the length of a download would read as broken. The dialog shows a
     * spinner and starts playing when the bytes land.
     */
    /**
     * A file in a bubble tapped: opened at once when it is on the phone,
     * fetched first when it is not, the bubble showing the wait.
     */
    private val documentJobs = mutableMapOf<Long, Job>()
    // A batch finishes quietly so viewers do not interrupt each other.
    private var autoOpenDocument: Long? = null

    fun onDocumentPaused(message: ChatMessage) {
        val id = message.documentFileId ?: return
        viewModelScope.launch {
            try {
                repository.setDownloadPaused(id, true)
                documentJobs.remove(message.id)?.cancel()
                _uiState.update { it.copy(openingFileIds = it.openingFileIds - message.id, pausedDocuments = it.pausedDocuments + id) }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { _uiState.update { it.copy(errorMessage = tr("Could not pause download", "Не удалось приостановить загрузку")) } }
        }
    }

    fun onDocumentOpened(message: ChatMessage) {
        message.documentPath?.let { path ->
            _uiState.update { it.copy(fileToOpen = FileToOpen(path, message.mimeType, message.fileName)) }
            return
        }
        val fileId = message.documentFileId ?: return
        val active = _uiState.value.openingFileIds
        if (message.id in active) return
        autoOpenDocument = message.id.takeIf { active.isEmpty() }
        _uiState.update { it.copy(openingFileIds = it.openingFileIds + message.id, pausedDocuments = it.pausedDocuments - fileId) }
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            // Through the download list, so it is in Downloads — and keeps
            // coming if this chat is closed before it has.
            val outcome = try {
                repository.setDownloadPaused(fileId, false)
                repository.downloadToList(message.chatId, message.id, fileId)
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { com.telegramyou.app.telegram.model.DownloadOutcome.Failed }
            val path = (outcome as? com.telegramyou.app.telegram.model.DownloadOutcome.Done)?.path
            val open = autoOpenDocument == message.id
            if (open) autoOpenDocument = null
            documentJobs.remove(message.id)
            _uiState.update { state ->
                val kept = if (path == null) state else state.mapMessage(message.id) { original ->
                    if (original.richBlocks.isEmpty()) original.copy(documentPath = path)
                    else original.copy(richBlocks = original.richBlocks.map { block ->
                        val file = block.file
                        if (file?.id == fileId) block.copy(file = file.copy(path = path)) else block
                    })
                }
                kept.copy(
                    openingFileIds = kept.openingFileIds - message.id,
                    fileToOpen = kept.fileToOpen ?: if (open && path != null) FileToOpen(path, message.mimeType, message.fileName) else null,
                    // Paused or cancelled in Downloads is not a failure.
                    errorMessage = if (outcome == com.telegramyou.app.telegram.model.DownloadOutcome.Failed) {
                        tr("Could not download ${message.fileName ?: "the file"}", "Не удалось скачать ${message.fileName ?: "файл"}")
                    } else {
                        kept.errorMessage
                    }
                )
            }
        }
        documentJobs[message.id] = job
        job.start()
    }

    fun onFileOpened() = _uiState.update { it.copy(fileToOpen = null) }

    fun onFileRefused(name: String?) = _uiState.update {
        it.copy(fileToOpen = null, errorMessage = tr("No app on this phone opens ${name ?: "this file"}", "На этом телефоне нет приложения, которое откроет ${name ?: "этот файл"}"))
    }

    fun onVideoOpened(message: ChatMessage) {
        if (message.video == null) return
        _uiState.update { it.copy(viewingVideo = message) }
        fetchVideo(message)
    }

    /** The video file itself, once, into the message and into the open player. */
    private fun fetchVideo(message: ChatMessage) {
        // A video plays as it downloads where the backend can (VideoPage):
        // fetching it whole here as well would compete with the stream for
        // the connection. A GIF and a round video play in their bubble from
        // a file, and are fetched whatever the backend can; see
        // fetchesVideoWhole.
        if (!fetchesVideoWhole(message.contentType, repository.canStream)) return
        val video = message.video ?: return
        val fileId = video.fileId ?: return
        if (video.path != null || !requestedVideos.add(fileId)) return
        viewModelScope.launch {
            val path = repository.downloadFile(fileId)
            if (path == null) {
                // Forgotten, so opening it again tries again rather than
                // spinning on a download nobody is running.
                requestedVideos.remove(fileId)
                return@launch
            }
            _uiState.update { state ->
                val withFile: (ChatMessage) -> ChatMessage = {
                    when {
                        it.video?.fileId == fileId -> it.copy(video = it.video?.copy(path = path))
                        it.linkPreview?.video?.fileId == fileId -> it.copy(
                            linkPreview = it.linkPreview?.copy(video = video.copy(path = path))
                        )
                        else -> it
                    }
                }
                state.mapMessage(message.id, withFile).copy(
                    // The open dialog holds its own copy of the message from
                    // before the file arrived, and it may have been opened
                    // from the media grid — whose messages need not be in
                    // the conversation's window at all. Patched directly, or
                    // it would keep its spinner until closed and reopened.
                    viewingVideo = state.viewingVideo
                        ?.takeIf { it.id == message.id }
                        ?.let(withFile)
                        ?: state.viewingVideo
                )
            }
        }
    }

    fun onVideoClosed() = _uiState.update { it.copy(viewingVideo = null) }

    /** Video file ids already asked for, so reopening does not re-request. */
    private val requestedVideos = mutableSetOf<Int>()

    // ── searching ────────────────────────────────────────────────────────

    /** Cancelled on each keystroke, which is what makes the delay a debounce. */
    private var searchJob: Job? = null

    private var searchJump: Job? = null

    private fun cancelSearch() {
        searchJob?.cancel()
        searchJump?.cancel()
        searchJump = null
    }

    fun onSearchOpenChange(open: Boolean) {
        cancelSearch()
        _uiState.update { it.copy(search = ChatSearchState(isOpen = open)) }
    }

    suspend fun findSenders(query: String): List<TelegramUser> {
        val recent = _uiState.value.messages.asReversed().asSequence().mapNotNull { msg ->
            val id = msg.senderId?.takeIf { it != 0L } ?: return@mapNotNull null
            val name = msg.senderName ?: return@mapNotNull null
            if (name.contains(query, ignoreCase = true)) TelegramUser(id, name) else null
        }
        val members = repository.searchGroupMembers(chatId, query).map { it.user }
        return (members.asSequence() + recent).distinctBy { it.id }.take(50).toList()
    }

    suspend fun expandRich(message: ChatMessage): Boolean {
        val revision = message.partialRich ?: return true
        val full = try {
            repository.fullRichMessage(message.chatId, message.id)
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            null
        } ?: return false
        currentCoroutineContext().ensureActive()
        _uiState.update { state ->
            fun expand(old: ChatMessage) = if (old.partialRich !== revision) old else old.copy(
                text = full.text.ifBlank { old.text }, richBlocks = full.blocks, partialRich = null
            )
            state.mapMessage(message.id, ::expand).copy(
                threadPost = state.threadPost.map(::expand),
                taggedMessages = state.taggedMessages?.map(::expand)
            )
        }
        return true
    }

    fun onSearchQueryChange(query: String) = startSearch(query, _uiState.value.search.sender)

    fun onSenderChange(sender: TelegramUser?) = startSearch(_uiState.value.search.query, sender)

    private fun startSearch(query: String, sender: TelegramUser?) {
        cancelSearch()
        val active = query.isNotBlank() || sender != null
        _uiState.update {
            it.copy(search = ChatSearchState(isOpen = true, query = query, sender = sender,
                isSearching = active, asList = active && it.search.asList))
        }
        if (active) loadSearchPage(debounce = true)
    }

    fun onSearchMore() {
        val search = _uiState.value.search
        if (!search.isSearching && (search.failed || search.next != 0L)) loadSearchPage()
    }

    private fun loadSearchPage(debounce: Boolean = false) {
        val start = _uiState.value.search
        _uiState.update { it.copy(search = it.search.copy(isSearching = true, failed = false)) }
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            val hits = start.results.toMutableList()
            val ids = hits.mapTo(mutableSetOf()) { it.id }
            val visited = mutableSetOf<Long>()
            var cursor = start.next
            try {
                do {
                    visited.add(cursor)
                    val page = repository.searchChatMessages(ChatSearchRequest(
                        chatId, start.query, topicId, threadId, savedTopicId, start.sender?.id, cursor
                    ))
                    currentCoroutineContext().ensureActive()
                    page.hits.filterTo(hits) { ids.add(it.id) }
                    cursor = page.next.takeUnless { it in visited } ?: 0L
                } while (cursor != 0L && hits.size == start.results.size)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                _uiState.update { it.copy(search = it.search.copy(isSearching = false, failed = true)) }
                return@launch
            }
            val current = _uiState.value.search
            _uiState.update { it.copy(search = it.search.copy(results = hits, next = cursor, isSearching = false)) }
            if (!start.asList && !current.asList && current.current == start.current && hits.size > start.results.size) {
                openSearchHit(start.results.size)
            }
        }
    }

    fun onSearchStep(older: Boolean) {
        val search = _uiState.value.search
        if (older && search.current == search.results.lastIndex && search.next != 0L) {
            onSearchMore()
            return
        }
        val next = searchStep(search.current, search.results.size, older)
        if (next != search.current) openSearchHit(next)
    }

    fun onSearchHit(messageId: Long) {
        openSearchHit(_uiState.value.search.results.indexOfFirst { it.id == messageId })
    }

    private fun openSearchHit(index: Int) {
        val hit = _uiState.value.search.results.getOrNull(index) ?: return
        _uiState.update { it.copy(search = it.search.copy(current = index, asList = false)) }
        onJumpToMessage(hit.id)
        searchJump = jumpJob
    }

    /** The hits as a list, or back to going through them in the conversation. */
    fun onSearchAsList(asList: Boolean) {
        _uiState.update { it.copy(search = it.search.copy(asList = asList)) }
        if (asList) searchJump?.cancel() else openSearchHit(_uiState.value.search.current)
    }

    // ── selecting ────────────────────────────────────────────────────────

    /**
     * Adds or removes one message.
     *
     * The same call starts a selection and ends it: the first message chosen
     * raises the toolbar and deselecting the last one puts it away, so there
     * is no separate mode to enter or leave.
     */
    fun onSelectionToggled(message: ChatMessage) {
        _uiState.update { it.copy(selection = it.selection.toggle(message.id)) }
        // The selection bar offers Delete from what the selected messages
        // allow, so what they allow has to be known.
        onMessageActionsNeeded(message)
    }

    /**
     * A message's menu is opening, or it is being selected: ask what may be
     * done to it. TDLib keeps that apart from the message (see
     * MessagePermissions); the demo's messages carry it and answer null.
     */
    fun onMessageActionsNeeded(message: ChatMessage) {
        viewModelScope.launch {
            val options = try {
                repository.messageReactions(chatId, message.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _uiState.update { it.copy(reactionOptions = options) }
        }
        viewModelScope.launch {
            val permissions: MessagePermissions? = try {
                repository.messagePermissions(chatId, message.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (permissions == null) return@launch
            _uiState.update { state -> state.mapMessage(message.id) { it.withPermissions(permissions) } }
        }
        // Who has read it (2.0): asked for one's own messages only, each time
        // the menu opens, since it changes while the menu is shut.
        if (message.isOutgoing) viewModelScope.launch {
            val isGroup = _uiState.value.detail?.chat?.isGroup == true
            val info = runCatching { repository.readInfo(chatId, message.id, isGroup) }.getOrNull()
            _uiState.update { it.copy(readInfo = it.readInfo + (message.id to (info ?: ReadInfo.Hidden))) }
        }
    }

    /** Forward from a message's own menu: it alone, into the forward sheet. */
    fun onForwardOne(message: ChatMessage) =
        _uiState.update {
            it.copy(selection = it.selection.cleared().toggle(message.id), forwardSheetOpen = true)
        }

    fun onSelectionCleared() =
        _uiState.update { it.copy(selection = it.selection.cleared()) }

    fun onForwardRequested() {
        _uiState.update { it.copy(forwardSheetOpen = true) }
        // The contacts too, so the sheet's search reaches people there is no
        // chat with yet — Telegram's forward search does.
        viewModelScope.launch {
            val contacts = runCatching { repository.contacts() }.getOrDefault(emptyList())
            _uiState.update { it.copy(forwardContacts = contacts) }
        }
    }

    fun onForwardDismissed() =
        _uiState.update { it.copy(forwardSheetOpen = false) }

    /**
     * Sends the selection on, then puts both the sheet and the selection away.
     *
     * The conversation is not reloaded: the messages went somewhere else, and
     * nothing about this one changed.
     */
    fun onForwardTo(target: ChatPreview, withoutQuote: Boolean = false, onForwarded: (Long) -> Unit = {}) =
        forwardTo(withoutQuote, onForwarded) { target.id }

    /**
     * To a contact found by the sheet's search: their private chat, made if
     * there is none yet, and the messages into it.
     */
    fun onForwardToContact(user: TelegramUser, withoutQuote: Boolean = false, onForwarded: (Long) -> Unit = {}) =
        forwardTo(withoutQuote, onForwarded) { repository.openPrivateChat(user.id) }

    /**
     * Then [onForwarded] with where they went, which opens that chat — as
     * the official client does, so what was forwarded is seen arriving
     * (1.7). Only on success: a failed forward stays here with its error.
     */
    private fun forwardTo(withoutQuote: Boolean, onForwarded: (Long) -> Unit, target: suspend () -> Long) {
        val ids = _uiState.value.selection.ids.toList()
        if (ids.isEmpty()) return
        _uiState.update {
            it.copy(forwardSheetOpen = false, selection = it.selection.cleared())
        }
        viewModelScope.launch {
            var sentTo: Long? = null
            attempt(tr("Could not forward", "Не удалось переслать")) {
                val to = target()
                repository.forwardMessages(chatId, ids, to, withoutQuote)
                sentTo = to
            }
            sentTo?.let(onForwarded)
        }
    }

    fun onSelectionDeleteRequested() =
        _uiState.update { it.copy(confirmingSelectionDelete = true) }

    fun onSelectionDeleteDismissed() =
        _uiState.update { it.copy(confirmingSelectionDelete = false) }

    /**
     * Deletes everything selected, then clears it.
     *
     * One request per message: TDLib takes a list, but the client interface
     * takes one id, and widening it for this would push the batching into both
     * backends for the sake of one caller.
     */
    fun onSelectionDeleted(forEveryone: Boolean) {
        val targets = _uiState.value.selectedMessages
        if (targets.isEmpty()) return
        _uiState.update {
            it.copy(selection = it.selection.cleared(), confirmingSelectionDelete = false)
        }
        delete(targets.map { it.id }, forEveryone)
    }

    /**
     * Takes the messages off the screen at once, then asks the server.
     *
     * A refusal fetches the window again, since it is the only honest way to
     * put back whichever of them the server kept.
     */
    private fun delete(ids: List<Long>, forEveryone: Boolean) {
        applyUpdate(MessageUpdate.Deleted(chatId, ids.toSet()))
        viewModelScope.launch {
            val done = attempt(tr("Could not delete", "Не удалось удалить")) {
                ids.forEach { repository.deleteMessage(chatId, it, forEveryone) }
            }
            if (!done) reload()
        }
    }

    // ── deleting ─────────────────────────────────────────────────────────

    fun onDeleteRequested(message: ChatMessage) =
        _uiState.update { it.copy(pendingDelete = message) }

    fun onDeleteDismissed() = _uiState.update { it.copy(pendingDelete = null) }

    fun onDeleteConfirmed(message: ChatMessage, forEveryone: Boolean) {
        _uiState.update { it.copy(pendingDelete = null) }
        // The banners pointing at it go with it — see applyUpdate.
        delete(listOf(message.id), forEveryone)
    }

    /**
     * Fetches the invite link for the info screen.
     *
     * On opening that screen rather than with the conversation: it is a
     * round trip to the server for something no one sees until they go
     * looking for it.
     */
    fun loadInviteLink() {
        viewModelScope.launch {
            val link = repository.chatInviteLink(chatId)
            _uiState.update { it.copy(inviteLink = link) }
        }
    }

    /**
     * Fetches who is behind a private chat, for the info screen — on
     * opening it, like the invite link, and again on each visit: a bio or a
     * block can change while it is closed.
     */
    fun loadPerson() {
        viewModelScope.launch {
            var person: PersonProfile? = null
            attempt(tr("Could not load the profile", "Не удалось загрузить профиль")) { person = repository.personInChat(chatId) }
            _uiState.update { it.copy(person = person) }
        }
    }

    /** Blocks or unblocks the person behind this chat; confirmed by the screen. */
    fun onBlockedChange(blocked: Boolean) {
        val person = _uiState.value.person ?: return
        viewModelScope.launch {
            val done = attempt(if (blocked) tr("Could not block", "Не удалось заблокировать") else tr("Could not unblock", "Не удалось разблокировать")) {
                repository.setBlocked(person.user.id, blocked)
            }
            if (done) _uiState.update { it.copy(person = it.person?.copy(isBlocked = blocked)) }
        }
    }

    fun onLeaveRequested() {
        _uiState.update { it.copy(confirmingLeave = true) }
    }

    fun onLeaveDismissed() {
        _uiState.update { it.copy(confirmingLeave = false) }
    }

    fun onLeaveConfirmed() {
        viewModelScope.launch {
            val left = attempt(tr("Could not leave", "Не удалось выйти")) { repository.leaveChat(chatId) }
            _uiState.update { it.copy(confirmingLeave = false, hasLeft = left) }
        }
    }

    /**
     * Everything this account has said in the group, deleted for everyone;
     * the answer says how many went, or that there was nothing.
     */
    fun onDeleteAllMine() {
        viewModelScope.launch {
            var count = 0
            val done = attempt(tr("Could not delete your messages", "Не удалось удалить ваши сообщения")) {
                count = repository.deleteAllMyMessages(chatId)
            }
            if (done) {
                val said = when (count) {
                    0 -> tr("You have no messages here", "Здесь нет ваших сообщений")
                    1 -> tr("1 message deleted", "1 сообщение удалено")
                    else -> tr("$count messages deleted", "Удалено ${com.telegramyou.app.i18n.counted(count, "", "", "сообщение", "сообщения", "сообщений")}")
                }
                _uiState.update { it.copy(notice = said) }
            }
        }
    }

    /** Cleared by the screen once it has navigated, so a rotation cannot repeat it. */
    fun onLeaveNavigated() {
        _uiState.update { it.copy(hasLeft = false) }
    }

    /**
     * Asks for the page before the oldest message on screen.
     *
     * Guarded on both flags: a list scrolled to the top fires this on every
     * frame, and without the guard that is a request per frame — and then a
     * request per frame forever once the history runs out.
     */
    fun onLoadOlder() {
        val state = _uiState.value
        if (state.isLoadingOlder || !state.hasMoreOlder) return
        // Not the thread's post, which stands above the comments but is not
        // one of them: paging from it would find nothing older and stop.
        val oldest = state.messages.firstOrNull { m -> state.threadPost.none { it.id == m.id } } ?: return

        _uiState.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            var older = emptyList<ChatMessage>()
            val done = attempt(tr("Could not load older messages", "Не удалось загрузить старые сообщения")) {
                older = repository.loadOlderMessages(chatId, oldest.id)
            }
            if (!done) {
                // Not "no more history" — the next scroll to the top may try
                // again.
                _uiState.update { it.copy(isLoadingOlder = false) }
                return@launch
            }
            _uiState.update { current ->
                current.copy(
                    olderMessages = older + current.olderMessages,
                    isLoadingOlder = false,
                    hasMoreOlder = older.isNotEmpty()
                )
            }
        }
    }

    // ── jumping ──────────────────────────────────────────────────────────

    private var jumpJob: Job? = null

    // ── a link, and reporting (2.0) ──────────────────────────────────────

    /** The message's link, handed to [copy]; said when there is none. */
    fun onCopyLink(message: ChatMessage, copy: (String) -> Unit) {
        viewModelScope.launch {
            val link = runCatching { repository.messageLink(message.chatId, message.id) }.getOrNull()
            if (link == null) {
                _uiState.update { it.copy(notice = tr("This chat has no links to its messages", "У этого чата нет ссылок на сообщения")) }
            } else {
                copy(link)
                _uiState.update { it.copy(notice = tr("Link copied", "Ссылка скопирована")) }
            }
        }
    }

    fun onReport(message: ChatMessage) = reportStep(ReportFlow(listOf(message.id), ReportStep.Done), "", "")

    /** The whole chat reported (2.8), from its info: the same questions, about no message in particular. */
    fun onReportChat() = reportStep(ReportFlow(emptyList(), ReportStep.Done), "", "")

    /** A reason chosen, or the words given, answered to the server's last question. */
    fun onReportAnswer(optionId: String, text: String = "") {
        val flow = _uiState.value.report ?: return
        reportStep(flow, optionId, text)
    }

    fun onReportDismissed() = _uiState.update { it.copy(report = null) }

    private fun reportStep(flow: ReportFlow, optionId: String, text: String) {
        viewModelScope.launch {
            val next = runCatching { repository.report(chatId, flow.messageIds, optionId, text) }
            next.onSuccess { step ->
                _uiState.update {
                    if (step is ReportStep.Done) it.copy(report = null, notice = tr("Reported. Thank you", "Жалоба отправлена. Спасибо"))
                    else it.copy(report = flow.copy(step = step))
                }
            }.onFailure { error ->
                _uiState.update { it.copy(report = null, notice = error.message ?: tr("Could not report", "Не удалось пожаловаться")) }
            }
        }
    }

    /**
     * The conversation at a day (2.0): chosen from the date picker the
     * floating date opens, [dayStart] the local midnight of it in epoch
     * seconds, and the list lands on that day's first message.
     */
    fun onJumpToDate(dayStart: Long) {
        jumpJob?.cancel()
        jumpJob = viewModelScope.launch {
            val id = runCatching { repository.firstMessageFrom(chatId, dayStart) }.getOrNull()
            currentCoroutineContext().ensureActive()
            if (id == null) {
                _uiState.update { it.copy(notice = tr("Nothing was sent that day or after", "В этот день и позже ничего не отправлялось")) }
            } else {
                jumpToMessage(id)
            }
        }
    }

    /**
     * Brings [messageId] on screen — a search hit, the pinned message. Where
     * it is loaded already that is a scroll. Where it is older than anything
     * loaded, the page around it is fetched and shown in place of the latest
     * messages, which is the only way to reach it without paging back through
     * everything in between.
     */
    fun onJumpToMessage(messageId: Long) {
        jumpJob?.cancel()
        jumpJob = viewModelScope.launch { jumpToMessage(messageId) }
    }

    private suspend fun jumpToMessage(messageId: Long, markSeen: Boolean = false) {
        _uiState.update { it.copy(failedJumpId = null) }
        val current = _uiState.value
        if (current.isDetached && current.detail?.messages?.any { it.id == messageId } == true &&
            current.messages.none { it.id == messageId } && current.taggedMessages == null
        ) {
            val latest = current.copy(detachedWindow = null, olderMessages = emptyList(),
                hasMoreOlder = true, isLoadingNewer = false)
            if (latest.messages.any { it.id == messageId }) {
                _uiState.value = latest.copy(scrollTarget = messageId, markScrollTargetSeen = markSeen)
                highlight(messageId)
                return
            }
        }
        if (_uiState.value.messages.any { it.id == messageId }) {
            _uiState.update { it.copy(scrollTarget = messageId, markScrollTargetSeen = markSeen) }
            highlight(messageId)
            return
        }
        val failure = tr("Could not open that message", "Не удалось открыть это сообщение")
        var around = emptyList<ChatMessage>()
        if (!attempt(failure) { around = repository.loadMessagesAround(chatId, messageId) }) {
            _uiState.update { it.copy(failedJumpId = messageId) }
            return
        }
        currentCoroutineContext().ensureActive()
        _uiState.update {
            val window = it.copy(
                olderMessages = emptyList(),
                hasMoreOlder = true,
                detachedWindow = around,
                isLoadingNewer = false,
                scrollTarget = messageId,
                markScrollTargetSeen = markSeen
            )
            if (window.messages.none { message -> message.id == messageId }) {
                it.copy(errorMessage = failure, failedJumpId = messageId)
            } else {
                window.joinedIfCaughtUp().takeIf { joined ->
                    joined.messages.any { message -> message.id == messageId }
                } ?: window
            }
        }
        if (_uiState.value.scrollTarget == messageId) highlight(messageId)
    }

    /** Only mark an unread target seen after the list has reached that message. */
    fun onScrollTargetReached(messageId: Long) {
        val state = _uiState.value
        if (state.scrollTarget != messageId) return
        _uiState.update { it.copy(scrollTarget = null, markScrollTargetSeen = false) }
        if (state.markScrollTargetSeen) {
            viewModelScope.launch {
                attempt(tr("Could not mark as read", "Не удалось отметить прочитанным")) {
                    repository.markUnreadJumpSeen(chatId, messageId)
                }
            }
        }
    }

    /**
     * Back to the latest messages. From a stretch of the past that means
     * dropping it rather than paging forward through everything after it —
     * a cut like the jump that led there, landing on the newest message.
     */
    fun onJumpToLatest() {
        jumpJob?.cancel()
        _uiState.update {
            if (!it.isDetached) it
            else it.copy(
                detachedWindow = null,
                olderMessages = emptyList(),
                hasMoreOlder = true,
                isLoadingNewer = false,
                scrollTarget = it.detail?.messages?.lastOrNull()?.id,
                markScrollTargetSeen = false
            )
        }
    }

    /** The page after the newest message of a detached stretch. */
    fun onLoadNewer() {
        val state = _uiState.value
        val window = state.detachedWindow ?: return
        if (state.isLoadingNewer) return
        val newest = window.lastOrNull() ?: return
        _uiState.update { it.copy(isLoadingNewer = true) }
        viewModelScope.launch {
            var newer = emptyList<ChatMessage>()
            val done = attempt(tr("Could not load newer messages", "Не удалось загрузить новые сообщения")) {
                newer = repository.loadNewerMessages(chatId, newest.id)
            }
            _uiState.update { current ->
                val detached = current.detachedWindow
                when {
                    !done || detached == null -> current.copy(isLoadingNewer = false)
                    // Nothing newer: this stretch runs to the end of the
                    // conversation, and so into the latest window.
                    newer.isEmpty() -> current.copy(isLoadingNewer = false).joined()
                    else -> current.copy(
                        detachedWindow = detached + newer.filter { m -> detached.none { it.id == m.id } },
                        isLoadingNewer = false
                    ).joinedIfCaughtUp()
                }
            }
        }
    }

    /** Folds a detached stretch back in once it reaches the latest messages. */
    private fun ChatUiState.joinedIfCaughtUp(): ChatUiState {
        val window = detachedWindow ?: return this
        val latest = detail?.messages.orEmpty().mapTo(HashSet()) { it.id }
        return if (window.any { it.id in latest }) joined() else this
    }

    /**
     * The stretch becomes history above the latest window: everything in it
     * that the latest window does not already hold goes on the end of
     * [ChatUiState.olderMessages], and the list is one conversation again.
     */
    private fun ChatUiState.joined(): ChatUiState {
        val window = detachedWindow ?: return this
        val latest = detail?.messages.orEmpty().mapTo(HashSet()) { it.id }
        return copy(
            olderMessages = olderMessages + window.takeWhile { it.id !in latest },
            detachedWindow = null
        )
    }

    private fun highlight(messageId: Long) {
        _uiState.update { it.copy(highlightedId = messageId) }
        viewModelScope.launch {
            delay(HIGHLIGHT_MS)
            _uiState.update { if (it.highlightedId == messageId) it.copy(highlightedId = null) else it }
        }
    }

    private companion object {
        /** Long enough to find, short enough not to linger. */
        const val HIGHLIGHT_MS = 1_600L

        const val SEARCH_DEBOUNCE_MS = 250L

        /** Ten position reads a second, which is smooth at a hundred pixels. */
        const val PROGRESS_TICK_MS = 100L

        /** How long the typing has to pause before an inline bot is asked. */
        const val INLINE_PAUSE_MS = 350L
        /** Thumbnails fetched for one page of an inline bot's answers. */
        const val INLINE_THUMBS = 40
        /** How many of the newest incoming messages a chat's auto-translation covers at once. */
        const val AUTO_TRANSLATE_WINDOW = 40

        /** How long typing pauses before the draft is saved. */
        const val DRAFT_SAVE_MS = 1_000L

        /** How long typing in the GIF search pauses before the bot is asked. */
        const val GIF_SEARCH_PAUSE_MILLIS = 400L
    }

    private fun reload() {
        viewModelScope.launch {
            lateinit var detail: ChatDetail
            var reactions = emptyList<String>()
            val opened = attempt(tr("Could not open the chat", "Не удалось открыть чат")) {
                detail = repository.openChat(chatId)
                // Asked for once per load rather than per tap: a chat's
                // permitted reactions do not change while it is open, and
                // the picker has to open without waiting for a request.
                reactions = repository.availableReactions(chatId)
            }
            if (!opened) return@launch
            // The window from openChat is fresh, so anything paged in before
            // it is discarded rather than left to duplicate or contradict it.
            // The saved draft goes into the field once, on the first load,
            // and only if nothing has been typed yet. Decided outside the
            // update, whose block may run more than once.
            // Never in a topic: the draft is the chat's, and it would
            // follow the person into every topic they opened.
            val restoring = !draftRestored && topicId == 0 && threadId == 0L
            if (restoring) keptDraft = detail.chat.draft
            if (topicId == 0 && threadId == 0L) draftRestored = true
            _uiState.update {
                val reloaded = it.copy(
                    draft = if (restoring && it.draft.isEmpty()) detail.chat.draft else it.draft,
                    detail = detail,
                    olderMessages = emptyList(),
                    detachedWindow = null,
                    hasMoreOlder = true,
                    availableReactions = reactions
                )
                // A selected message can be gone by the time the chat reloads —
                // deleted here or by someone else. Keeping its id would leave
                // the toolbar counting something that cannot be acted on.
                reloaded.copy(
                    selection = it.selection.retaining(reloaded.messages),
                    canOpenSavedTopics = detail.chat.isSavedMessages && savedTopicId == 0L
                )
            }
            if (detail.chat.isSavedMessages) loadSavedTags()
        }
    }
}

/** An inline bot's answers, as the panel over the composer shows them (2.0). */
data class InlinePanel(
    val bot: InlineBot,
    val query: String,
    val results: List<InlineResult> = emptyList(),
    val queryId: Long = 0L,
    val nextOffset: String = "",
    val isLoading: Boolean = false
)

/** A Mini App open over the chat: the page, and the bot's name for its bar. */
data class OpenWebApp(val session: WebAppSession, val title: String)

/** A report under way: the messages, and the step the server is at; see ReportStep. */
data class ReportFlow(val messageIds: List<Long>, val step: ReportStep)

/** A reply's original, fetched because it was not in the window; see fetchMissingQuotes. */
data class FetchedQuote(val sender: String?, val text: String)

/**
 * [message] with its reply's quote filled from [fetched], where the window
 * had nothing for it. A fragment the sender quoted is kept over the whole.
 */
fun ChatMessage.withFetchedQuote(fetched: Map<Long, FetchedQuote>): ChatMessage {
    if (replyToId == null || replyToSender != null) return this
    val quote = fetched[id] ?: return this
    return copy(replyToSender = quote.sender, replyToText = replyToText ?: quote.text)
}

/** A sticker set's sheet: which set, and the set once fetched. */
data class OpenStickerSet(val setId: Long, val info: com.telegramyou.app.telegram.model.StickerSetInfo? = null)
