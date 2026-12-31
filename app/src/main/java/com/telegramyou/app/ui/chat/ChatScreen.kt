package com.telegramyou.app.ui.chat

import com.telegramyou.app.telegram.model.ReactionSenders

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.telegram.model.SendOptions
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import com.telegramyou.app.telegram.model.TelegramUser
import com.telegramyou.app.telegram.model.ContactContent
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import com.telegramyou.app.telegram.model.ReactionOption
import com.telegramyou.app.telegram.model.GifItem
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.mutableLongStateOf
import android.os.SystemClock
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.activity.compose.BackHandler
import com.telegramyou.app.ui.icons.Symbols
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.TransformOrigin
import com.telegramyou.app.telegram.model.ButtonAction
import com.telegramyou.app.telegram.model.InlineButton
import com.telegramyou.app.telegram.model.PollDraft
import com.telegramyou.app.telegram.model.StickerContent
import com.telegramyou.app.ui.components.personShape
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import com.telegramyou.app.ui.motion.LocalReduceMotion
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.roundToInt
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SmallFloatingActionButton
import com.telegramyou.app.ui.glass.ChatGlassLayer
import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.MATERIAL_GLASS_MIN_SDK
import com.telegramyou.app.ui.glass.surface
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import com.telegramyou.app.ui.common.rememberTextCopier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telegramyou.app.telegram.model.AttachmentDraft
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.music.NowPlaying
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.components.ClusterMember
import com.telegramyou.app.ui.components.AvatarCluster
import com.telegramyou.app.ui.components.TypingIndicator
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/**
 * How often the recorder is asked for an amplitude, and the clock redrawn.
 *
 * Four a second: fast enough that a two-second message still has eight bars
 * to draw, slow enough that it is not a reading per frame.
 */
internal const val RECORDING_TICK_MS = 250L

/** How long the floating date stays once the conversation stops moving. */
private const val FLOATING_DAY_LINGER_MS = 1_200L

/** The least room the list leaves under its newest message for the composer: one line of it. */
private val COMPOSER_ROOM_MIN = 76.dp

/**
 * One conversation.
 *
 * Renders a [ChatUiState] and reports what happened. The picker launchers and
 * the list's scroll position stay here because they are properties of this
 * composition, not of the conversation; everything else — the draft, the
 * reply and edit banners, the pending deletion, the messages themselves —
 * belongs to [ChatViewModel] and survives rotation there.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    /** Opens every photo in this chat as a grid. */
    onOpenMedia: () -> Unit,
    onOpenInfo: () -> Unit,
    onDraftChange: (String) -> Unit,
    /** Send, without a sound or when they are next online (2.2). */
    onSendWith: (SendOptions) -> Unit = {},
    /** Send the photos waiting as files, uncompressed (2.2). */
    onSendAsFiles: () -> Unit = {},
    /** A photo in the tray edited: its new uri, or null for the spoiler alone; and the spoiler (2.2). */
    onPhotoEdited: (original: String, edited: String?, spoiler: Boolean) -> Unit = { _, _, _ -> },
    /** A recording running or ended, for the chat's "recording…" (2.2); see ChatViewModel.onOwnActivity. */
    onOwnActivity: (OwnActivity) -> Unit = {},
    onAttachmentPicked: (AttachmentDraft) -> Unit,
    onAttachmentCleared: () -> Unit,
    /** The tray above the composer (2.0): a photo taken out, or one moved. */
    onAttachmentRemoved: (Int) -> Unit = {},
    onAttachmentMoved: (Int, Int) -> Unit = { _, _ -> },
    /** Mute or Unmute, and Join, in a channel this account only reads (2.4). */
    onChannelMuteToggle: () -> Unit = {},
    onChannelJoin: () -> Unit = {},
    onReplyTo: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onComposerBannerCancelled: () -> Unit,
    onSend: () -> Unit,
    onLoadOlder: () -> Unit,
    /** A search hit or the pinned message; see ChatViewModel.onJumpToMessage. */
    onJumpToMessage: (Long) -> Unit = {},
    onExternalReply: (Long, Long) -> Unit = { _, _ -> },
    /** A day picked from a date separator, as the local midnight in epoch seconds (2.0). */
    onJumpToDate: (Long) -> Unit = {},
    onJumpToLatest: () -> Unit = {},
    onLoadNewer: () -> Unit = {},
    onScrollTargetReached: (Long) -> Unit = {},
    onDeleteRequested: (ChatMessage) -> Unit,
    onDeleteDismissed: () -> Unit,
    onDeleteConfirmed: (ChatMessage, Boolean) -> Unit,
    onReactionsRequested: (ChatMessage) -> Unit,
    onReactionPickerDismissed: () -> Unit,
    onReactionToggled: (ChatMessage, String) -> Unit,
    loadReactionSenders: suspend (ChatMessage, String, String) -> ReactionSenders,
    onSelectionToggled: (ChatMessage) -> Unit,
    /** A message's menu is opening; see ChatViewModel.onMessageActionsNeeded. */
    onMessageMenuOpened: (ChatMessage) -> Unit = {},
    /** Forward one message from its menu. */
    onForwardOne: (ChatMessage) -> Unit = {},
    /** A voice or video message was played; its sender is told. */
    onContentOpened: (ChatMessage) -> Unit = {},
    /** A channel post's comments opened (2.0). */
    onOpenComments: (ChatMessage) -> Unit = {},
    /** Answered with part of its text quoted (2.0); see QuoteDialog. */
    onQuote: (ChatMessage, Int, Int) -> Unit = { _, _, _ -> },
    /** A message's link, handed back to be copied (2.0). */
    onCopyLink: (ChatMessage, (String) -> Unit) -> Unit = { _, _ -> },
    /** Reporting a message, and each answer to the server's questions (2.0); see ReportSheet. */
    onReport: (ChatMessage) -> Unit = {},
    onReportAnswer: (optionId: String, text: String) -> Unit = { _, _ -> },
    onReportDismissed: () -> Unit = {},
    /** One of an inline bot's answers picked, and the bot's next page (2.0). */
    onInlineResultPicked: (com.telegramyou.app.telegram.model.InlineResult) -> Unit = {},
    onInlineMore: () -> Unit = {},
    /** A Mini App button: opened in the client, or as the link through the last argument (2.0). */
    onOpenWebApp: (ChatMessage, String, com.telegramyou.app.telegram.model.WebAppTheme, (String) -> Unit) -> Unit = { _, url, _, fallback -> fallback(url) },
    onWebAppClosed: () -> Unit = {},
    /** A message put into the phone's language; see TranslationDialog. */
    onTranslate: (ChatMessage, String) -> Unit = { _, _ -> },
    onTranslationDismissed: () -> Unit = {},
    /** Settings → For geeks → More in a message's menu. */
    onMessageExtra: (ChatMessage, com.telegramyou.app.settings.MessageExtra) -> Unit = { _, _ -> },
    onSelectionCleared: () -> Unit,
    onSelectionDeleteRequested: () -> Unit,
    onSelectionDeleteDismissed: () -> Unit,
    onSelectionDeleted: (Boolean) -> Unit,
    onSearchOpenChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAttachmentSheetOpenChange: (Boolean) -> Unit,
    onForwardRequested: () -> Unit,
    onForwardDismissed: () -> Unit,
    onForwardTo: (ChatPreview) -> Unit,
    /** A contact found by the forward sheet's search, with no chat yet. */
    onForwardToContact: (TelegramUser) -> Unit = {},
    onVoiceToggled: (ChatMessage) -> Unit,
    onTranscribe: (ChatMessage) -> Unit = {},
    /** Saved Messages by chat (2.7), and its tags. */
    onOpenSavedTopics: () -> Unit = {},
    onSavedTagSelected: (String) -> Unit = {},
    /** A checklist's task ticked, and a checklist sent (2.9.1). */
    onChecklistToggle: (ChatMessage, Int) -> Unit = { _, _ -> },
    onSendChecklist: (String, String) -> Unit = { _, _ -> },
    /** A channel's discussion group opened (2.9.1). */
    onOpenDiscussion: (Long) -> Unit = {},
    /** In-chat search (2.9.1): a hit older (true) or newer, and the hits as a list or not. */
    onSearchStep: (Boolean) -> Unit = {},
    onSearchAsList: (Boolean) -> Unit = {},
    onSearchHit: (Long) -> Unit = onJumpToMessage,
    /** The oldest unseen mention, or with true the oldest unseen reaction (2.9.1). */
    onNextUnread: (Boolean) -> Unit = {},
    /** A round video tapped, and one played to its end (2.9.1); see ChatViewModel. */
    onVideoNoteToggled: (ChatMessage) -> Unit = {},
    onVideoNoteEnded: (ChatMessage) -> Unit = {},
    onVoiceSpeed: () -> Unit = {},
    /** A note in Saved Messages sent back to Saved Messages at a time, as a reminder (2.9). */
    onRemind: (List<ChatMessage>, Long) -> Unit = { _, _ -> },
    onSavedTagNaming: (com.telegramyou.app.telegram.model.SavedTag?) -> Unit = {},
    onSavedTagNamed: (String) -> Unit = {},
    onVoiceSeek: (ChatMessage, Float) -> Unit,
    /** A file in a bubble tapped; see ChatViewModel.onDocumentOpened. */
    onDocumentOpened: (ChatMessage) -> Unit = {},
    onDocumentPaused: (ChatMessage) -> Unit = {},
    /** The app's music player, for the tracks in this chat's bubbles. */
    music: NowPlaying = NowPlaying(),
    onMusicSeek: (Float) -> Unit = {},
    /** The mini player, under the header while something plays. */
    topPlaybackBars: @Composable (Modifier) -> Unit = {},
    /** The mini player, over the composer. */
    playerBar: @Composable () -> Unit = {},
    onFileOpened: () -> Unit = {},
    onFileRefused: (String?) -> Unit = {},
    onPhotoVisible: (ChatMessage) -> Unit,
    onPhotoOpened: (ChatMessage) -> Unit,
    onPhotoClosed: () -> Unit,
    onVideoOpened: (ChatMessage) -> Unit,
    onVideoClosed: () -> Unit,
    /** A photo or video swiped to in the gallery; what it needs is fetched. */
    onGalleryPage: (ChatMessage) -> Unit = {},
    onGalleryAction: ((ChatMessage, MediaMessageAction) -> Unit)? = null,
    onSaveGif: (ChatMessage) -> Unit = {},
    /** A track into the player's Up next: first (true) or last. */
    onLineUp: (ChatMessage, Boolean) -> Unit = { _, _ -> },
    onContactOpen: (ContactContent) -> Unit = {},
    onContactAdd: (ContactContent) -> Unit = {},
    onContactPickerOpen: () -> Unit = {},
    onContactPickerDismiss: () -> Unit = {},
    onContactPicked: (TelegramUser) -> Unit = {},
    /** Called once a failure in [ChatUiState.errorMessage] has been shown. */
    onErrorShown: () -> Unit,
    /** The emoji, GIF and sticker panel, in the keyboard's place. */
    onExpressionsOpen: () -> Unit = {},
    onExpressionsClose: () -> Unit = {},
    onExpressionTab: (ExpressionTab) -> Unit = {},
    onStickerSetSelected: (Long) -> Unit = {},
    onStickerPicked: (StickerContent) -> Unit = {},
    /** A sticker in the chat tapped: its set's sheet (2.6). */
    onStickerSetOpened: (Long) -> Unit = {},
    onStickerSetClosed: () -> Unit = {},
    onStickerSetInstalledChange: (Boolean) -> Unit = {},
    onStickerSetMoved: (Long, Int) -> Unit = { _, _ -> },
    onStickerSetInstalled: (Long, Boolean) -> Unit = { _, _ -> },
    onCustomEmojiSetSelected: (Long?) -> Unit = {},
    onCustomEmojiPicked: (StickerContent) -> Unit = {},
    /** Where this phone is, found and confirmed in SendLocationDialog. */
    onSendLocation: (latitude: Double, longitude: Double, accuracyMeters: Double) -> Unit = { _, _, _ -> },
    /** A still sticker made into a picture on disk, to send as a photo; null when it could not be. */
    onStickerImage: (String?) -> Unit = {},
    onGifQueryChange: (String) -> Unit = {},
    onGifVisible: (GifItem) -> Unit = {},
    onGifPicked: (GifItem) -> Unit = {},
    onVote: (ChatMessage, Set<Int>) -> Unit = { _, _ -> },
    /** A bot button that talks to the bot or fills the composer. */
    onBotButton: (ChatMessage, InlineButton) -> Unit = { _, _ -> },
    /** A key of the bot's keyboard under the composer. */
    onReplyKey: (String) -> Unit = {},
    onBotAnswerShown: () -> Unit = {},
    onPollOpen: () -> Unit = {},
    onPollChange: (PollDraft) -> Unit = {},
    onPollSend: () -> Unit = {},
    onPollDismiss: () -> Unit = {},
    /** What is typed, scheduled for this moment in epoch seconds. */
    onSchedule: (Long) -> Unit = {},
    onScheduledOpen: () -> Unit = {},
    onScheduledSendNow: (ChatMessage) -> Unit = {},
    onScheduledDelete: (ChatMessage) -> Unit = {},
    onScheduledDismiss: () -> Unit = {},
    onNoticeShown: () -> Unit = {},
    /** An @username tapped in a message; the graph opens that chat. */
    onMention: (String) -> Unit = {},
    onPinToggled: (ChatMessage) -> Unit = {}
) {
    // Settings → For geeks, which changes how a recording leaves.
    val geeks = com.telegramyou.app.settings.LocalGeekSettings.current
    // Appearance → Composer in a capsule (under For geeks until 2.0.2).
    val capsule = LocalChatStyle.current.composerCapsule
    var reactionDetails by remember(state.detail?.chat?.id) { mutableStateOf<Pair<ChatMessage, String>?>(null) }
    val listState = rememberLazyListState()
    val uriHandler = LocalUriHandler.current
    var expandedCaption by rememberSaveable(state.detail?.chat?.id) { mutableStateOf(false) }
    LaunchedEffect(state.pendingAttachment) {
        if (state.pendingAttachment == null) expandedCaption = false
    }
    if (expandedCaption && state.pendingAttachment != null) {
        ExpandedCaptionEditor(state.draft, onDraftChange) { expandedCaption = false }
    }

    // The list is laid out from the bottom (reverseLayout, below), so it
    // holds on to its newest message rather than its oldest. That one choice
    // is what opens a chat at its latest line with nothing scrolling, keeps
    // the bubbles rising with the keyboard as imePadding shrinks the list's
    // box, and lets older pages arrive above without moving what is on
    // screen. Item 0 is the newest message; see listIndexOf.

    // When this conversation was opened, in the same seconds as a message's
    // date: what arrives after it pops into place; what was already here
    // does not. And each message pops once — a sent one is announced under a
    // temporary id and again under the server's, which is a new list item
    // with the same words, and would otherwise bounce twice.
    val openedAt = remember { System.currentTimeMillis() / 1000 }
    val popped = remember { mutableSetOf<String>() }

    // Items spring into their new places only once the chat has settled.
    // While it opens, the history arrives in pages and every page moved
    // every bubble above it — on a spring each, the whole conversation
    // wobbling while the screen was still growing out of its row.
    var itemsAnimate by remember { mutableStateOf(false) }
    // Nor while a jump is landing. A jump swaps the whole window, and with
    // item animations on, the messages leaving faded and slid out over the
    // ones arriving — two conversations on top of each other for a third of
    // a second. A jump is a cut, not a move, so it happens at once.
    //
    // And not straight after one, either: the pages either side of the hit
    // arrive once it has landed, and with placement springs back on every
    // bubble flew to its new place at once — date chips and messages drawn
    // across each other, caught that way in the search screenshot. After a
    // jump the list waits to settle exactly as it does after opening.
    //
    // And not at all while the history on screen is a jumped-to stretch
    // (isDetached): its pages keep arriving above and below it after the
    // settle, and the bubbles were still caught drawn across each other in
    // the dark-theme screenshots of 6 October, a second and a half after
    // the jump. Back at the latest messages, the animations come back.
    val animateItems = itemsAnimate && state.scrollTarget == null && !state.isDetached
    LaunchedEffect(state.scrollTarget) {
        if (state.scrollTarget != null) {
            itemsAnimate = false
        } else {
            delay(SETTLE_MILLIS)
            itemsAnimate = true
        }
    }

    // A refusal from the server, said once in a snackbar — a failed send
    // puts the text back in the composer as well, so the message is there
    // to try again.
    val snackbarHostState = remember { SnackbarHostState() }
    state.errorMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            onErrorShown()
        }
    }
    // Something done rather than refused — "Scheduled for today at 18:00" —
    // said the same way, once.
    state.notice?.let { notice ->
        LaunchedEffect(notice) {
            snackbarHostState.showSnackbar(notice)
            onNoticeShown()
        }
    }
    // A sticker's set, opened from it (2.6): a tap in it sends, where this
    // chat can be written to.
    state.openStickerSet?.let { open ->
        StickerSetSheet(
            set = open.info,
            onDismiss = onStickerSetClosed,
            onInstalledChange = onStickerSetInstalledChange,
            onSend = if (state.detail?.chat?.canPost != false) {
                { sticker ->
                    onStickerSetClosed()
                    onStickerPicked(sticker)
                }
            } else {
                null
            }
        )
    }
    // A checklist being written (2.9.1).
    var checklistWriting by rememberSaveable { mutableStateOf(false) }
    if (checklistWriting) {
        ChecklistComposer(
            onSend = { title, lines ->
                checklistWriting = false
                onSendChecklist(title, lines)
            },
            onDismiss = { checklistWriting = false }
        )
    }
    // The two pickers for scheduling, one after the other; see SchedulePicker.
    var schedulePicking by remember { mutableStateOf(false) }
    if (schedulePicking) {
        SchedulePicker(
            onPicked = { at ->
                schedulePicking = false
                onSchedule(at)
            },
            onDismiss = { schedulePicking = false }
        )
    }
    state.pollDraft?.let { draft ->
        PollComposer(draft = draft, onChange = onPollChange, onSend = onPollSend, onDismiss = onPollDismiss)
    }
    state.scheduled?.let { waiting ->
        ScheduledSheet(
            messages = waiting,
            onSendNow = onScheduledSendNow,
            onDelete = onScheduledDelete,
            onDismiss = onScheduledDismiss
        )
    }
    // What a bot said back to a pressed button: a snackbar, unless the bot
    // asked for it to be dismissed by hand — then a dialog, which is what
    // Telegram's show_alert means. A link in the answer opens as it arrives.
    state.botAnswer?.let { answer ->
        if (answer.showAlert) {
            AlertDialog(
                onDismissRequest = onBotAnswerShown,
                confirmButton = { TextButton(onClick = onBotAnswerShown) { Text(tr("OK", "OK")) } },
                text = { Text(answer.text) }
            )
        } else {
            LaunchedEffect(answer) {
                if (answer.url.isNotBlank()) runCatching { uriHandler.openUri(answer.url) }
                if (answer.text.isNotBlank()) snackbarHostState.showSnackbar(answer.text)
                onBotAnswerShown()
            }
        }
    }

    val context = LocalContext.current
    // Declared before the pickers, which launch work on it from their callbacks.
    val scope = rememberCoroutineScope()

    // Owned here rather than inside the composer, because what puts the caret
    // in the field is a reply or an edit starting — and those are the screen's
    // state, not the composer's.
    val composerFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val fileLoader = LocalFileLoader.current
    // Sending where you are: asked for at that moment, and either answer is
    // enough — coarse only makes the circle round the pin wider.
    var locationOpen by rememberSaveable { mutableStateOf(false) }
    var locationRefused by remember { mutableStateOf(false) }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) locationOpen = true else locationRefused = true
    }
    if (locationRefused) {
        LaunchedEffect(Unit) {
            snackbarHostState.showSnackbar(tr("Sending where you are needs location access", "Чтобы отправить геопозицию, нужен доступ к местоположению"))
            locationRefused = false
        }
    }
    if (locationOpen) {
        SendLocationDialog(
            onDismiss = { locationOpen = false },
            onSend = { latitude, longitude, accuracy ->
                locationOpen = false
                onSendLocation(latitude, longitude, accuracy)
            }
        )
    }
    // Scrolling the conversation by hand puts the keyboard away, as the
    // forks and most messengers do: reading back needs the room, and the
    // field keeps its text and its caret, so a tap on it brings the keyboard
    // straight back. Only a drag counts — the list moving by itself, for a
    // new message or a jump to a reply, leaves the keyboard where it is.
    //
    // And back, as on iOS: put away by a drag, the keyboard comes back up if
    // the conversation is flicked back down towards the newest message
    // within a couple of seconds — changed one's mind, carried on typing.
    // Only when the drag was what put it away; someone who was only reading
    // is not handed a keyboard for scrolling.
    var hiddenByDragAt by remember { mutableLongStateOf(0L) }
    val keyboardInsets = WindowInsets.ime
    val insetDensity = LocalDensity.current
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                if (keyboardInsets.getBottom(insetDensity) > 0) hiddenByDragAt = SystemClock.uptimeMillis()
                keyboardController?.hide()
            }
        }
    }
    val keyboardBack = remember {
        object : NestedScrollConnection {
            override suspend fun onPreFling(available: Velocity): Velocity {
                // The list is laid out from the bottom: towards the newest
                // message is the finger going up, a negative velocity.
                val recently = SystemClock.uptimeMillis() - hiddenByDragAt < KEYBOARD_BACK_WITHIN_MS
                if (recently && available.y < -KEYBOARD_BACK_FLING) {
                    hiddenByDragAt = 0L
                    keyboardController?.show()
                }
                return Velocity.Zero
            }
        }
    }
    // Held across the launch because TakePicture answers with a boolean, not
    // with the Uri: the destination is chosen here and has to survive until
    // the camera app comes back.
    var cameraTarget by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { taken ->
        val uri = cameraTarget
        cameraTarget = null
        // false means the camera app was cancelled, and the empty file it was
        // given is left for the cache to clear rather than sent as a photo.
        //
        // The FileProvider Uri, not the path behind it: the backend takes what
        // a picker returns and resolves it itself, and handing it two shapes
        // would mean two paths through the same code.
        if (taken && uri != null) {
            onAttachmentPicked(AttachmentDraft.Photos(listOf(uri.toString())))
        }
    }

    // One recorder for the life of the screen: it holds the microphone, and a
    // new one per press would race the previous one's release.
    val recorder = remember(context) { VoiceRecorder(context) }
    var recordingSince by remember { mutableStateOf<Long?>(null) }

    // A photo through the camera app. Since 1.7 the app declares the camera
    // for round video messages, and Android then refuses ACTION_IMAGE_CAPTURE
    // to an app that declares it without holding it — so a photo asks first.
    val takePhoto: () -> Unit = {
        val uri = cameraUri(context, newCameraFile(context))
        cameraTarget = uri
        cameraLauncher.launch(uri)
    }
    val cameraForPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) takePhoto() }
    val onTakePhoto: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            takePhoto()
        } else {
            cameraForPhoto.launch(Manifest.permission.CAMERA)
        }
    }

    // The camera button held: a round video message (1.7). One recorder for
    // the screen, as for voice. Opening the camera takes a moment, so a
    // finger lifted before it has opened waits for it and then ends the
    // recording, rather than leaving one running nobody is holding.
    val videoNotes = remember(context) { VideoNoteRecorder(context) }
    var videoNoteSince by remember { mutableStateOf<Long?>(null) }
    var videoNoteLocked by remember { mutableStateOf(false) }
    val videoNoteStart = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val cameraAndMicrophone = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Nothing starts on the grant, for the reason the microphone's gives:
        // the hold that asked is over by the time the dialog is answered.
    }
    DisposableEffect(videoNotes) { onDispose { videoNotes.cancel() } }
    // A photo in the tray being edited before it goes (2.2); see PhotoEditor.
    var editingPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    editingPhoto?.let { uri ->
        val photos = state.pendingAttachment as? AttachmentDraft.Photos
        if (photos == null || uri !in photos.uris) {
            editingPhoto = null
        } else {
            PhotoEditor(
                uri = uri,
                spoiler = uri in photos.spoilered,
                onDone = { edited, spoiler ->
                    editingPhoto = null
                    onPhotoEdited(uri, edited, spoiler)
                },
                onDismiss = { editingPhoto = null }
            )
        }
    }
    // A recording, said to the chat for as long as it runs (2.2): every
    // second here, and the pacer behind onOwnActivity keeps that to one
    // request in four or five. Its end is said when it ends without a send.
    val recordingKind = when {
        videoNoteSince != null -> OwnActivity.RecordingVideoNote
        recordingSince != null -> OwnActivity.RecordingVoice
        else -> OwnActivity.None
    }
    LaunchedEffect(recordingKind) {
        onOwnActivity(recordingKind)
        while (recordingKind != OwnActivity.None) {
            delay(OWN_ACTIVITY_TICK_MS)
            onOwnActivity(recordingKind)
        }
    }
    // CameraX started while the chat opens, where the camera is allowed, so
    // the first hold records at once.
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            warmUpCamera(context)
        }
    }
    val cancelVideoNote: () -> Unit = {
        if (videoNoteSince != null) {
            videoNoteSince = null
            videoNoteLocked = false
            scope.launch {
                videoNoteStart.value?.join()
                videoNotes.cancel()
            }
        }
    }
    // Lifted, or the minute is up: what was recorded goes, as a voice
    // message does when the microphone is let go.
    val stopVideoNote: () -> Unit = {
        if (videoNoteSince != null) {
            videoNoteSince = null
            videoNoteLocked = false
            scope.launch {
                videoNoteStart.value?.join()
                videoNotes.stop()?.let { note ->
                    onAttachmentPicked(AttachmentDraft.VideoNote(note.path, note.durationSeconds, note.length))
                    if (!geeks.confirmRecordings) onSend()
                }
            }
        }
    }

    // Locked and stopped (2.0): the recording is kept and played back, and
    // only goes when Send is pressed there — whatever confirmRecordings says,
    // since watching it was the confirmation.
    var videoNotePreview by remember { mutableStateOf<VideoNoteRecorder.Recorded?>(null) }
    val previewVideoNote: () -> Unit = {
        if (videoNoteSince != null) {
            videoNoteSince = null
            videoNoteLocked = false
            scope.launch {
                videoNoteStart.value?.join()
                videoNotePreview = videoNotes.stop()
            }
        }
    }
    val sendPreviewedVideoNote: () -> Unit = {
        videoNotePreview?.let { note ->
            videoNotePreview = null
            onAttachmentPicked(AttachmentDraft.VideoNote(note.path, note.durationSeconds, note.length))
            onSend()
        }
    }
    val deletePreviewedVideoNote: () -> Unit = {
        videoNotePreview?.let { note ->
            videoNotePreview = null
            java.io.File(note.path).delete()
        }
    }
    // A preview nobody sent or deleted, left behind with the chat, is not
    // left on the phone either.
    DisposableEffect(Unit) {
        onDispose { videoNotePreview?.let { java.io.File(it.path).delete() } }
    }

    // The inline panel keeps its last answers while it folds away, so it
    // does not empty under its own exit.
    var inlineShown by remember { mutableStateOf(state.inline) }
    if (state.inline != null) inlineShown = state.inline
    // What a Mini App is told of the client's colours, from this screen's scheme.
    val webAppTheme = MaterialTheme.colorScheme.toWebAppTheme()

    // The bot's keyboard, when this chat has one: whether it is up, and how
    // tall it drew. Held here rather than beside the composer, because the
    // list needs its height — it sits over the conversation like the
    // composer does, and without room made for it the newest message and the
    // buttons under it were hidden behind the keys.
    val botKeyboard = state.replyKeyboard
    var botKeyboardShown by remember(botKeyboard) { mutableStateOf(true) }
    var botPanelHeight by remember { mutableIntStateOf(0) }
    // The composer's own height, measured: with photos inside its field
    // (2.0) it grows well past the one line the list used to leave room for.
    var composerHeight by remember { mutableIntStateOf(0) }
    // The date picker a day separator opens (2.0).
    var datePicking by remember { mutableStateOf(false) }
    // A channel this account only reads has Mute or Join where the composer
    // is (2.4), as the official client has: a field that could send
    // nothing would be a control that does nothing. Unknown — the chat still
    // loading — keeps the composer.
    val canPost = state.detail?.chat?.canPost != false
    val composerRoom = with(LocalDensity.current) { composerHeight.toDp() }.coerceAtLeast(COMPOSER_ROOM_MIN)
    var playerBarHeight by remember { mutableIntStateOf(0) }
    val playerBarPadding = with(LocalDensity.current) { playerBarHeight.toDp() }
    val botPanelVisible = botKeyboard != null && botKeyboardShown && recordingSince == null
    val botPanelPadding = if (botPanelVisible) with(LocalDensity.current) { botPanelHeight.toDp() } else 0.dp

    // The emoji, GIF and sticker panel stands where the keyboard stood, at
    // the keyboard's height — the tallest it has been seen, less the
    // navigation bar it sits over — so switching between the two moves
    // nothing above them. Read through snapshotFlow rather than in
    // composition: the inset changes every frame the keyboard slides, and
    // this whole screen recomposing with it is what that would cost.
    val expressionsOpen = state.expressions != null
    // The plus's panel takes the same place (2.2), and everything said here
    // of the emoji panel holds for it.
    val attachOpen = state.attachmentSheetOpen
    val panelOpen = expressionsOpen || attachOpen
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val navInsets = WindowInsets.navigationBars
    var keyboardHeight by rememberSaveable { mutableIntStateOf(0) }
    val latestPanelOpen by rememberUpdatedState(panelOpen)
    // The keyboard's whole height from the bottom of the screen, navigation
    // bar and all — where the composer stands on it — so a panel the same
    // height puts the composer in exactly the same place (2.2.1).
    LaunchedEffect(imeInsets) {
        snapshotFlow { imeInsets.getBottom(density) }
            .collect { height -> if (height > keyboardHeight) keyboardHeight = height }
    }
    // The keyboard coming up — the field tapped, a reply started — puts the
    // panel away: one keyboard at a time, as with the bot's. Once it is all
    // the way up, not as it starts: until then the panel stays under the
    // composer, behind the keyboard rising over it (see PanelSlot), and the
    // composer does not drop to the bottom and climb back up with it.
    val imeTarget = WindowInsets.imeAnimationTarget
    LaunchedEffect(imeInsets, imeTarget) {
        snapshotFlow {
            val now = imeInsets.getBottom(density)
            now > 0 && now >= imeTarget.getBottom(density)
        }
            .collect { up ->
                if (up && latestPanelOpen) {
                    onExpressionsClose()
                    onAttachmentSheetOpenChange(false)
                }
            }
    }
    // The navigation bar's height with the keyboard down, and only that. On
    // gesture navigation the bar grows while the keyboard is up — it holds
    // the keyboard's own hide and switch buttons — and drops back the moment
    // the keyboard is gone. The composer used to stand on the bar as it was
    // at each frame, so it rode the keyboard down and then fell the
    // difference in one step at the end: the jump the owner filmed.
    // Measured from the resting bar, the composer's height over the bottom
    // is the keyboard's own all the way down, and never steps.
    var restingNav by remember { mutableIntStateOf(navInsets.getBottom(density)) }
    LaunchedEffect(imeInsets, navInsets) {
        snapshotFlow { (imeInsets.getBottom(density) == 0) to navInsets.getBottom(density) }
            .collect { (keyboardDown, nav) -> if (keyboardDown) restingNav = nav }
    }
    val navBarHeight = with(density) { restingNav.toDp() }
    // Both panels' height, the bar under them included: the keyboard's own,
    // so switching between the keyboard, the emoji panel and the plus's
    // moves nothing above them.
    val panelHeight = if (keyboardHeight > 0) {
        maxOf(with(density) { keyboardHeight.toDp() }, PANEL_MIN_HEIGHT + navBarHeight)
    } else {
        PANEL_DEFAULT_HEIGHT + navBarHeight
    }
    // How far the composer stands off the bottom of the list's Box, which
    // runs under the navigation bar: the bar's height, except with the panel
    // up, which stands under the composer and carries the inset itself. With
    // the keyboard up the Box ends that far inside the keyboard (the screen's
    // Column pads by the keyboard less the bar), so the same lift puts the
    // capsule exactly on the keyboard.
    val composerLift = if (panelOpen) 0.dp else navBarHeight
    var jumpButtonsHeight by remember { mutableIntStateOf(0) }
    // Leave room to scroll the last message above the floating buttons when
    // the panel raises the composer and the buttons into the conversation.
    val jumpButtonsPadding = if (panelOpen) with(density) { jumpButtonsHeight.toDp() } else 0.dp
    fun backFromSearch() {
        if (state.search.asList) onSearchAsList(false) else onSearchOpenChange(false)
    }
    BackHandler(enabled = state.search.isOpen) { backFromSearch() }
    BackHandler(enabled = panelOpen) {
        onExpressionsClose()
        onAttachmentSheetOpenChange(false)
    }

    // What the open menu offers to react with: the message's own list, with
    // Telegram's animations, once asked; the chat's until then.
    val quickReactions = remember(state.reactionOptions, state.availableReactions) {
        state.reactionOptions.ifEmpty { state.availableReactions.map { ReactionOption(it) } }
    }
    val microphone = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        // Nothing starts on the grant itself. The press that asked for it is
        // long over by the time the dialog is answered, and starting then
        // would record from a finger that is no longer down.
        if (!granted) Unit
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        onAttachmentPicked(
            AttachmentDraft.Files(
                uris = uris.map { it.toString() },
                names = uris.map { it.lastPathSegment?.substringAfterLast('/') ?: "file" }
            )
        )
    }

    // Android's own photo picker, several at a time up to an album's ten
    // (2.0); what is picked joins whatever is already waiting.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ALBUM_LIMIT)
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        // Videos come from the same picker (2.8.1) and go in the same album;
        // which ones they are is asked now, while the grant is fresh.
        val videos = uris.filter { context.contentResolver.getType(it)?.startsWith("video/") == true }
        onAttachmentPicked(
            AttachmentDraft.Photos(uris.map { it.toString() }, videos = videos.mapTo(mutableSetOf()) { it.toString() })
        )
    }

    // Keyed on the newest message, not on the count. Paging older history in
    // also changes the count, and scrolling to the bottom because somebody
    // scrolled up is the opposite of what they asked for.
    //
    // And only when following along: after our own message, or when the list
    // was already at its end. Someone reading back through the history is not
    // pulled away from it by a new line — the jump-to-latest button is there
    // for that. There is no first scroll in: a list laid out from the bottom
    // opens there. It used to be laid out from the top and scrolled down on
    // a spring once the first page arrived, and the older page that loaded
    // meanwhile moved the index it was aiming at — so opening a chat showed
    // its history sliding past and stopping somewhere above the latest line.
    LaunchedEffect(state.messages.lastOrNull()?.id) {
        if (state.scrollTarget != null || state.isDetached) return@LaunchedEffect
        val newest = state.messages.lastOrNull() ?: return@LaunchedEffect
        // One from the start: the list may or may not have laid out the new
        // item by the time this runs.
        // Not while in a stretch of the past: its newest message changes as
        // newer pages load under the finger, and that is not following along.
        val following = !state.isDetached && listState.firstVisibleItemIndex <= 1
        if (newest.isOutgoing || following) listState.animateScrollToItem(0)
    }

    val mediaAlbums = remember(state.messages) { mediaAlbumsByMessage(state.messages) }
    // Keep only message IDs and viewport offsets in this conversation's pane.
    // List indexes change when more messages arrive or albums regroup.
    val historyKey = state.detail?.chat?.id to state.forumTopic?.id
    val returns = remember(historyKey) { androidx.compose.runtime.mutableStateListOf<ReadingAnchor>() }
    var pendingJumpOrigin by remember(historyKey) { mutableStateOf<Pair<Long, ReadingAnchor>?>(null) }
    var returning by remember(historyKey) { mutableStateOf<ReadingAnchor?>(null) }
    fun followMessage(id: Long, fromPin: Boolean = false) {
        val index = state.messages.lastIndex - listState.firstVisibleItemIndex
        // Incoming messages can already be in state before the next layout.
        // Capture the key of the actual visible row, including album leaders.
        val anchor = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == listState.firstVisibleItemIndex
        }?.key as? Long ?: state.messages.getOrNull(index)?.id
        returning = null
        pendingJumpOrigin = anchor?.takeIf { it != id }?.let { id to ReadingAnchor(it, listState.firstVisibleItemScrollOffset, fromPin) }
        onJumpToMessage(id)
    }
    LaunchedEffect(state.failedJumpId) {
        val failed = state.failedJumpId ?: return@LaunchedEffect
        if (pendingJumpOrigin?.first == failed) pendingJumpOrigin = null
        returning?.takeIf { it.messageId == failed }?.let {
            if (returns.lastOrNull() == it) returns.removeAt(returns.lastIndex)
            returning = null
        }
    }

    // A jump: the list goes to the message once it is in the list. Straight
    // there rather than animated — from a stretch of the past there is no
    // path between here and there to animate along.
    LaunchedEffect(state.scrollTarget, state.messages) {
        val target = state.scrollTarget ?: return@LaunchedEffect
        val visibleId = mediaAlbums[target]?.first()?.id ?: target
        val index = state.messages.indexOfFirst { it.id == visibleId }
        if (index < 0) return@LaunchedEffect
        val back = returning?.takeIf { it.messageId == target }
        listState.scrollToItem(listIndexOf(index, state.messages), back?.offsetPx ?: 0)
        val origin = pendingJumpOrigin?.takeIf { it.first == target }?.second
        when {
            back != null -> if (returns.lastOrNull() == back) returns.removeAt(returns.lastIndex)
            origin != null -> if (returns.lastOrNull() != origin) {
                if (returns.size >= 32) returns.removeAt(0)
                returns.add(origin)
            }
            else -> returns.clear()
        }
        pendingJumpOrigin = null
        returning = null
        onScrollTargetReached(target)
    }

    // The near end of a stretch of the past, for the page after it.
    val nearNewest by remember {
        derivedStateOf { listState.firstVisibleItemIndex <= 3 }
    }
    LaunchedEffect(nearNewest, state.isDetached) {
        if (nearNewest && state.isDetached) onLoadNewer()
    }

    // derivedStateOf so this recomputes on scroll without recomposing the
    // screen on every pixel of it.
    val nearTop by remember {
        derivedStateOf {
            // The oldest end is the far end of a list laid out from the bottom.
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last != null && last.index >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearTop, state.hasMoreOlder) {
        if (nearTop && state.hasMoreOlder) onLoadOlder()
    }

    // Same reasoning as nearTop: this changes on scroll, and without
    // derivedStateOf the whole screen recomposes on every pixel of it.
    val atLatest by remember {
        derivedStateOf {
            // An empty list counts as "at the latest": there is nothing to
            // jump to, and offering the button would be a control that does
            // nothing.
            !listState.canScrollBackward
        }
    }
    // Away from the latest messages altogether, however the list is
    // scrolled: the bottom of a stretch of the past is not the latest.
    val showJump = !atLatest || state.isDetached || returns.isNotEmpty()

    val detail = state.detail
    val chat = detail?.chat
    val copyToClipboard = rememberTextCopier()
    // Saved Messages as notes (2.9) — an experiment in For geeks, on by
    // default: the grid, with the chat a tap away; off, the chat alone.
    val notesAllowed = com.telegramyou.app.settings.LocalGeekSettings.current.savedNotes &&
        detail?.chat?.isSavedMessages == true
    var notesView by rememberSaveable { mutableStateOf(true) }
    val savedNotes = notesAllowed && notesView && !state.selection.isActive
    var openNote by remember { mutableStateOf<List<ChatMessage>?>(null) }
    // Where each note's card is, for it to open out of (NoteOpened).
    val noteBounds = remember { mutableMapOf<Long, androidx.compose.ui.geometry.Rect>() }
    // A note being given a reminder: the two pickers, then a scheduled copy.
    var remindingNote by remember { mutableStateOf<List<ChatMessage>?>(null) }
    remindingNote?.let { note ->
        SchedulePicker(
            onPicked = { at ->
                remindingNote = null
                onRemind(note, at)
            },
            onDismiss = { remindingNote = null }
        )
    }
    // A file fetched and ready: handed to whichever app on the phone reads it.
    val fileContext = LocalContext.current
    state.fileToOpen?.let { file ->
        DocumentOpener(file, onFileOpened, onFileRefused)
    }

    val glassHeader = LocalChatStyle.current.materialGlass &&
        android.os.Build.VERSION.SDK_INT >= MATERIAL_GLASS_MIN_SDK
    val headerFill = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        // Ctrl+F searches the chat from a hardware keyboard (2.1), as it does
        // in every desktop messenger. Read before the field, which would
        // otherwise type the f.
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.F) {
                onSearchOpenChange(true)
                true
            } else {
                false
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                modifier = if (glassHeader) Modifier.drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to headerFill.copy(alpha = 0.74f),
                            0.60f to headerFill.copy(alpha = 0.60f),
                            1f to headerFill.copy(alpha = 0f)
                        )
                    )
                } else Modifier,
                navigationIcon = {
                    IconButton(onClick = { if (state.search.isOpen) backFromSearch() else onBack() }) {
                        Icon(Symbols.ArrowBack, contentDescription = tr("Back", "Назад"))
                    }
                },
                title = {
                    if (state.search.isOpen) {
                        // The field takes the title's place rather than
                        // sliding in beneath it: the chat's name and avatar
                        // are not what is being searched, and keeping them
                        // there would leave two things competing for the row.
                        ChatSearchField(
                            query = state.search.query,
                            onQueryChange = onSearchQueryChange
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            // The header is the way in to the info screen —
                            // the avatar and the name are what a thumb goes
                            // for when it wants to know who is in here, and
                            // every other client answers that tap.
                            modifier = Modifier.clickable(
                                enabled = chat != null,
                                onClick = onOpenInfo
                            )
                        ) {
                            if (chat != null) {
                                // The chat's own picture, as Telegram has it,
                                // for groups and channels too (2.0.1). Under
                                // For geeks → Members in a group's header, a
                                // group shows who is in it instead, each
                                // member in their own shape; anything with
                                // one person behind it keeps a single avatar —
                                // in the shape it has in the chat list —
                                // because a cluster of one is just an avatar
                                // drawn oddly.
                                val members = if (geeks.groupFaces && (chat.isGroup || chat.isChannel)) {
                                    // The server's list when there is one,
                                    // and whoever has spoken when there is
                                    // not: a channel has no members, and a
                                    // group that will not answer should still
                                    // show a header.
                                    detail?.members
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.map { ClusterMember(name = it.displayName, seed = it.id, photoPath = it.photoPath) }
                                        ?: clusterMembers(state.messages)
                                } else {
                                    emptyList()
                                }
                                if (state.forumTopic != null) {
                                    com.telegramyou.app.ui.groups.TopicIcon(state.forumTopic)
                                } else if (members.size > 1) {
                                    AvatarCluster(members = members, size = 34.dp)
                                } else {
                                    AvatarBubble(
                                        title = chat.title,
                                        seed = chat.avatarColor,
                                        size = 40.dp,
                                        // The shape the chat has in the list,
                                        // morphing while they type here too.
                                        shape = personShape(chat.avatarColor),
                                        typing = detail?.isTyping == true,
                                        photoPath = chat.photoPath,
                                        savedMessages = chat.isSavedMessages
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    // In a forum's topic, the topic is the
                                    // name and the group the line under it.
                                    Text(state.topicName ?: chat.title, fontWeight = FontWeight.Bold, maxLines = 1)
                                    if (state.topicName != null) {
                                        Text(
                                            text = chat.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (detail?.isTyping == true) {
                                        // Drawn rather than written: "typing…"
                                        // is a word that has to be read, and
                                        // this is a thing that is happening.
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TypingIndicator()
                                            Spacer(Modifier.width(6.dp))
                                            // Who, in a group (2.1).
                                            Text(
                                                typingLabel(detail?.chat?.typingNames.orEmpty()),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        // No line at all when there is nothing
                                        // to say — Saved Messages — so the name
                                        // sits centred rather than over a gap.
                                        detail?.memberCountLabel?.let { label ->
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                actions = {
                    // Saved Messages as notes, as Google Keep lays them out,
                    // or as the conversation it also is (2.9).
                    if (notesAllowed) {
                        IconButton(onClick = { notesView = !notesView }) {
                            Icon(
                                if (notesView) Symbols.ViewAgenda else Symbols.GridView,
                                contentDescription = if (notesView) tr("Show as chat", "Показать как чат") else tr("Show as notes", "Показать как заметки")
                            )
                        }
                    }
                    // Saved Messages as a whole opens by chat, as the
                    // official client lists it (2.7).
                    if (state.canOpenSavedTopics) {
                        IconButton(onClick = onOpenSavedTopics) {
                            Icon(Symbols.Forum, contentDescription = tr("Saved Messages by chat", "Избранное по чатам"))
                        }
                    }
                    // Only while something is waiting: a clock in the bar of
                    // a chat with nothing scheduled would be a button that
                    // opens an empty list.
                    if (detail?.chat?.hasScheduledMessages == true) {
                        IconButton(onClick = onScheduledOpen) {
                            Icon(Symbols.Schedule, contentDescription = tr("Scheduled messages", "Отложенные сообщения"))
                        }
                    }
                    // Beside search rather than behind an overflow: both are
                    // ways of finding something in a long conversation, and a
                    // bar with two actions has room for two.
                    IconButton(onClick = onOpenMedia) {
                        Icon(
                            Symbols.PhotoLibrary,
                            contentDescription = tr("Photos in this chat", "Фото в этом чате")
                        )
                    }
                    IconButton(onClick = { onSearchOpenChange(!state.search.isOpen) }) {
                        Icon(
                            if (state.search.isOpen) Symbols.Close else Symbols.Search,
                            contentDescription = if (state.search.isOpen) {
                                tr("Close search", "Закрыть поиск")
                            } else {
                                tr("Search in chat", "Поиск в чате")
                            }
                        )
                    }
                },
                // One solid fill, the colour Material gives a top app bar
                // with content scrolled beneath it — which a conversation
                // always has. It was transparent, for a gradient that ran the
                // full height of the screen; once the wallpapers became
                // patterns, the pattern showed through the header and the
                // status bar, and the owner asked for a fill (29 September).
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (glassHeader) Color.Transparent else headerFill
                )
            )
        }
    ) { padding ->
        val headerInset = padding.calculateTopPadding()
        val messageUnderlap = if (glassHeader) headerInset else 0.dp
        ChatGlassLayer(
            enabled = LocalChatStyle.current.materialGlass,
            topBlurHeight = if (glassHeader) headerInset + 24.dp else 0.dp
        ) {
        Box(Modifier.fillMaxSize().chatWallpaper(LocalChatStyle.current.wallpaper)) {
        ConversationBackgroundLayer(detail?.chat, allowDownload = true)
        ChatContentLayout(
            topInset = messageUnderlap,
            composerRoom = composerRoom + botPanelPadding + playerBarPadding + composerLift,
            modifier = Modifier
                .fillMaxSize()
                // No bottom inset: the conversation runs under the
                // navigation bar to the bottom of the screen, as it runs
                // under the capsule, rather than stopping on a strip of bare
                // wallpaper there (the owner's word, 29 September). What must
                // stay clear of the bar takes the inset itself: the
                // composer's column, the list's last message, search
                // results, and the panel, which stands where the keyboard
                // does.
                .padding(
                    start = padding.calculateStartPadding(LocalLayoutDirection.current),
                    top = headerInset - messageUnderlap,
                    end = padding.calculateEndPadding(LocalLayoutDirection.current)
                )
                // The keyboard less the resting navigation bar, which
                // composerLift adds back — so the capsule's height over the
                // bottom is exactly the keyboard's, frame by frame, however
                // the bar changes under it (see restingNav). The bar is still
                // consumed for what is inside.
                .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets(bottom = restingNav)))
                .consumeWindowInsets(WindowInsets.navigationBars)
        ) { pinModifier ->
            val pinnedMessage = detail?.pinnedMessage
            Column {
                topPlaybackBars(
                    if (pinnedMessage != null && LocalChatGlass.current == null) {
                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    } else {
                        Modifier
                    }
                )
                if (state.savedTags.isNotEmpty()) {
                    SavedTagRow(
                        tags = state.savedTags,
                        selected = state.selectedTag,
                        onSelect = onSavedTagSelected,
                        onName = onSavedTagNaming,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
            Box(pinModifier) {
                pinnedMessage?.let { pinned ->
                    PinnedMessageBar(
                        message = pinned,
                        // An old pin is fetched with the history around it, like a search hit.
                        onClick = { followMessage(pinned.id, fromPin = true) }
                    )
                }
            }

            // The list and the composer share one Box, and that is what makes
            // the composer float. It used to be the next row of a Column, so
            // the messages stopped above it and the strip it sat on was bare
            // chat background — a band, not something hovering over anything.
            // The list fills the Box now and the composer sits on top, so what
            // shows behind and around the capsule is the conversation.
            Box(modifier = Modifier.fillMaxWidth()) {
            if (state.search.isOpen && state.search.query.isNotBlank() && state.search.asList) {
                // Results take the conversation's place rather than covering
                // it. A panel over the messages would put two scrollable lists
                // one on top of the other, and the one underneath is not what
                // the finger is on.
                ChatSearchResults(
                    search = state.search,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = messageUnderlap, bottom = composerLift),
                    // Any hit, however old. One older than what is loaded used
                    // to do nothing at all when tapped.
                    onOpen = { hit ->
                        keyboardController?.hide()
                        onSearchHit(hit.id)
                    }
                )
            } else {
                // The jump-to-latest button sits over the list rather than
                // in a row of its own.
                //
                // The Box holds the two together — the list and the button
                // over it. It blurred the conversation while a reply was
                // being composed until 19 September, under the narrow
                // exception CLAUDE.md granted for exactly that; the owner
                // looked at it on a phone and withdrew it.
                if (savedNotes) {
                    SavedNotesGrid(
                        messages = state.messages,
                        hasMoreOlder = state.hasMoreOlder,
                        onLoadOlder = onLoadOlder,
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 12.dp + messageUnderlap,
                            bottom = composerRoom + 16.dp + botPanelPadding + playerBarPadding + composerLift + jumpButtonsPadding
                        ),
                        onOpen = { openNote = it },
                        onPhotoVisible = onPhotoVisible,
                        openId = openNote?.first()?.id,
                        bounds = noteBounds
                    )
                } else {
                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    // To the bottom of the screen: the conversation shows
                    // under the capsule's margin too, rather than a band of
                    // bare background beneath it, on the owner's word.
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(keyboardBack),
                    // Sixteen on three sides, and room for the composer on
                    // the fourth. The list runs underneath it now, so without
                    // this the newest message would sit behind the capsule
                    // permanently — the price of floating it, paid here.
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp + messageUnderlap,
                        bottom = composerRoom + 16.dp + botPanelPadding + playerBarPadding + composerLift + jumpButtonsPadding
                    ),
                    // Bottom, as a list laid out from the bottom has by
                    // default: a short conversation sits on the composer.
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
                    reverseLayout = true
                ) {
                    val messages = state.messages
                    val unreadFrom = unreadDividerIndex(
                        messages,
                        detail?.chat?.unreadCount ?: 0
                    )
                    // Newest first, because item 0 is the bottom of the
                    // list; `index` stays the message's place in time.
                    // An album is drawn once, at its first media item.
                    itemsIndexed(messages.asReversed(), key = { _, m -> m.id }) { fromNewest, message ->
                        val album = mediaAlbums[message.id]
                        if (album != null && album.first().id != message.id) return@itemsIndexed
                        val index = messages.lastIndex - fromNewest
                        val previous = messages.getOrNull(index - 1)
                        val next = messages.getOrNull(index + 1)

                        // A message arriving fades in, and the ones already on
                        // screen spring out of its way rather than jumping.
                        //
                        // `animateItem` and not an AnimatedVisibility around
                        // the bubble: a list item that animates itself into
                        // place is what the modifier is for, and the earlier
                        // attempt at this — AnimatedVisibility with
                        // visible = true — could never transition at all,
                        // because nothing ever changed. Wrapping every row in
                        // a composition layer that did nothing is a cost this
                        // project has paid once already, on the chat list.
                        //
                        // The specs come from the theme rather than from
                        // animateItem's defaults, which is the whole point of
                        // setting MotionScheme.expressive() on it: spatial
                        // springs for things that move, effects springs for
                        // things that only change alpha. Material's own
                        // components read the same two.
                        //
                        // The Column is the item's single root, which the
                        // modifier needs; the separators above the bubble
                        // belong to the same item and have to move with it.
                        // A message that arrives while the chat is open grows
                        // out of the corner it belongs to — ours from the
                        // composer's side, theirs from the other — on the
                        // spatial spring, bounce and all. It used to only
                        // fade, which read as the message having always been
                        // there and the screen being slow to show it.
                        val signature = "${message.date}:${message.isOutgoing}:${message.text}"
                        val appear = remember(message.id) {
                            val fresh = message.date >= openedAt && popped.add(signature)
                            Animatable(if (fresh) 0f else 1f)
                        }
                        val pop = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                        LaunchedEffect(appear) { if (appear.value < 1f) appear.animateTo(1f, pop) }
                        // The message a jump landed on, lit and let fade —
                        // on a list of look-alike bubbles, where the eye
                        // would otherwise have to hunt for it.
                        val flash = remember(message.id) { Animatable(0f) }
                        val lit = state.highlightedId == message.id || album?.any { it.id == state.highlightedId } == true
                        val flashIn = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                        val flashOut = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
                        LaunchedEffect(lit) {
                            if (lit) flash.animateTo(1f, flashIn) else flash.animateTo(0f, flashOut)
                        }
                        val flashColor = MaterialTheme.colorScheme.primary
                        val outgoing = message.isOutgoing
                        Column(
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = if (animateItems) MaterialTheme.motionScheme.defaultEffectsSpec() else null,
                                    placementSpec = if (animateItems) MaterialTheme.motionScheme.defaultSpatialSpec() else null,
                                    fadeOutSpec = if (animateItems) MaterialTheme.motionScheme.fastEffectsSpec() else null
                                )
                                .graphicsLayer {
                                    val progress = appear.value
                                    alpha = progress.coerceIn(0f, 1f)
                                    scaleX = POP_FROM + (1f - POP_FROM) * progress
                                    scaleY = scaleX
                                    translationY = (1f - progress) * POP_RISE.toPx()
                                    transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 1f)
                                }
                                .drawBehind {
                                    val strength = flash.value
                                    if (strength > 0f) {
                                        drawRoundRect(
                                            color = flashColor.copy(alpha = HIGHLIGHT_ALPHA * strength),
                                            cornerRadius = CornerRadius(HIGHLIGHT_CORNER.toPx())
                                        )
                                    }
                                }
                        ) {
                        if (startsNewDay(previous, message)) {
                            DaySeparator(message.date, onClick = { datePicking = true })
                        }
                        if (index == unreadFrom) {
                            UnreadSeparator()
                        }

                        // In the message size and, for the account's own,
                        // the tone chosen in Appearance; see StyledMessage.
                        StyledMessage(outgoing = message.isOutgoing) {
                            MessageBubble(
                                // Translated, when the chat's Translate
                                // messages is on: the words swapped, the
                                // formatting dropped, since its offsets were
                                // the original's.
                                // And a reply's quote, fetched where the
                                // original was not in the window (2.0).
                                message = (
                                    state.translations[message.id]
                                        ?.let { message.copy(text = it, entities = emptyList(), richBlocks = emptyList()) }
                                        ?: message
                                    ).withFetchedQuote(state.fetchedQuotes),
                                // Only the last message of a run carries the tail, so a
                                // burst from one person reads as one block.
                                isLastInRun = endsRun(message, next),
                                isFirstInRun = endsRun(previous, message),
                                // An avatar per message would be a column of repeats;
                                // one against the last of a run is what reads right.
                                showAvatar = detail?.chat?.isGroup == true,
                                onCopy = {
                                    copyToClipboard(message.text)
                                },
                                onJumpToMessage = { target ->
                                    val other = message.replyToChatId
                                    if (other != null) onExternalReply(other, target) else followMessage(target)
                                },
                                onReply = if (detail?.chat?.canReply != false) {
                                    { onReplyTo(message) }
                                } else {
                                    null
                                },
                                onEdit = { onEdit(message) },
                                onDelete = { onDeleteRequested(message) },
                                onReact = { onReactionsRequested(message) },
                                onReactionToggled = { emoji -> onReactionToggled(message, emoji) },
                                onReactionHeld = { emoji -> reactionDetails = message to emoji },
                                quickReactions = quickReactions,
                                onSaveGif = { onSaveGif(message) },
                                onPlayNext = {
                                    onLineUp(message, true)
                                    scope.launch { snackbarHostState.showSnackbar(tr("Plays next", "Будет следующим")) }
                                },
                                onAddToQueue = {
                                    onLineUp(message, false)
                                    scope.launch { snackbarHostState.showSnackbar(tr("Added to the queue", "Добавлено в очередь")) }
                                },
                                onContactOpen = onContactOpen,
                                onContactAdd = onContactAdd,
                                isSelected = message.id in state.selection,
                                isSelecting = state.selection.isActive,
                                onSelect = { onSelectionToggled(message) },
                                onMenuOpened = { onMessageMenuOpened(message) },
                                onForward = { onForwardOne(message) },
                                onContentOpened = { onContentOpened(message) },
                                onStickerOpened = { message.sticker?.setId?.let(onStickerSetOpened) },
                                transcript = state.transcripts[message.id],
                                transcribing = message.id in state.transcribing,
                                onTranscribe = { onTranscribe(message) },
                                onExtra = { extra -> onMessageExtra(message, extra) },
                                onTranslate = { onTranslate(message, translationLanguage()) },
                                onOpenComments = { onOpenComments(message) },
                                onQuote = { start, end -> onQuote(message, start, end) },
                                onCopyLink = if (detail?.chat?.let { it.isGroup || it.isChannel } == true) {
                                    { onCopyLink(message) { link -> copyToClipboard(link) } }
                                } else {
                                    null
                                },
                                onReport = if (!message.isOutgoing) {
                                    { onReport(message) }
                                } else {
                                    null
                                },
                                readInfo = state.readInfo[message.id],
                                // A track is the music player's, which outlives
                                // this screen; a voice note is the chat's own.
                                voiceState = when {
                                    message.audio != null && music.track?.messageId == message.id -> when {
                                        music.isLoading -> VoiceState.Loading
                                        music.isPlaying -> VoiceState.Playing
                                        else -> VoiceState.Idle
                                    }
                                    message.id == state.playingVoiceId -> VoiceState.Playing
                                    message.id == state.loadingVoiceId -> VoiceState.Loading
                                    else -> VoiceState.Idle
                                },
                                onVoiceToggled = { onVoiceToggled(message) },
                                onChecklistToggle = { task -> onChecklistToggle(message, task) },
                                notePlaying = state.playingNoteId == message.id,
                                onNoteToggle = { onVideoNoteToggled(message) },
                                onNoteEnded = { onVideoNoteEnded(message) },
                                voiceSpeed = state.voiceSpeed,
                                onVoiceSpeed = onVoiceSpeed,
                                voiceProgress = when {
                                    message.audio != null && music.track?.messageId == message.id -> music.progress
                                    message.id == state.playingVoiceId -> state.voiceProgress
                                    else -> 0f
                                },
                                onVoiceSeek = { at ->
                                    if (message.audio != null) onMusicSeek(at) else onVoiceSeek(message, at)
                                },
                                onDocumentOpen = { onDocumentOpened(message) },
                                onRichFile = { file ->
                                    onDocumentOpened(message.copy(documentFileId = file.id, documentPath = file.path,
                                        fileName = file.name, mimeType = file.mime))
                                },
                                documentOpening = message.id in state.openingFileIds,
                                documentPaused = message.documentFileId in state.pausedDocuments,
                                onDocumentPause = { onDocumentPaused(message) },
                                onPhotoVisible = { onPhotoVisible(message) },
                                onPhotoOpened = { onPhotoOpened(message) },
                                onVideoOpened = { onVideoOpened(message) },
                                album = album,
                                onAlbumItemVisible = onPhotoVisible,
                                onAlbumItemOpened = {
                                    if (it.contentType == MessageContentType.Video) onVideoOpened(it)
                                    else onPhotoOpened(it)
                                },
                                onMention = onMention,
                                onHashtag = { tag ->
                                    onSearchOpenChange(true)
                                    onSearchQueryChange(tag)
                                },
                                // Pinning is for those who may write here, as answering is.
                                onPinToggled = if (detail?.chat?.canReply != false) {
                                    { onPinToggled(message) }
                                } else {
                                    null
                                },
                                transfers = state.transfers,
                                onVote = { chosen -> onVote(message, chosen) },
                                onButton = { button ->
                                    when (val action = button.action) {
                                        // Done here, not in the view model: both
                                        // are the platform's, and neither talks
                                        // to Telegram.
                                        is ButtonAction.OpenUrl -> runCatching { uriHandler.openUri(action.url) }
                                        is ButtonAction.WebApp -> onOpenWebApp(message, action.url, webAppTheme) { url ->
                                            runCatching { uriHandler.openUri(url) }
                                        }
                                        is ButtonAction.CopyText -> {
                                            copyToClipboard(action.text)
                                            scope.launch { snackbarHostState.showSnackbar(tr("Copied", "Скопировано")) }
                                        }
                                        else -> onBotButton(message, button)
                                    }
                                }
                            )
                        }
                        }
                    }

                    // A spinner where the older messages will appear — the
                    // top, the far end of this list — so the wait has a place
                    // on screen instead of nothing happening.
                    if (state.isLoadingOlder) {
                        item(key = "loading-older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
                }

                }
            }

            // Replying is a request to type, so the field takes the caret and
            // the keyboard comes up with the banner. Without this the banner
            // appeared over a composer nobody had touched, and answering meant
            // a tap the app had already been told about — the swipe that
            // started the reply.
            //
            // Keyed on both, because editing is the same intent by another
            // route, and on their ids rather than on the objects so that a
            // list refresh delivering an equal-but-new message does not steal
            // the focus back mid-sentence.
            LaunchedEffect(state.replyTo?.id, state.editing?.id) {
                if (state.replyTo != null || state.editing != null) {
                    composerFocus.requestFocus()
                    keyboardController?.show()
                }
            }


            // The day of whatever is at the top of the screen, while the
            // list moves and for a moment after (2.0), as Telegram does: in
            // a long history the separators have scrolled away, and this is
            // how the reader knows when they are.
            // In pinned conversations the inline day separators stay
            // available without covering the first line below the pin.
            if (pinnedMessage == null) {
                FloatingDay(
                    listState = listState,
                    messages = state.messages,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = messageUnderlap),
                    onPickDate = { datePicking = true }
                )
            }
            if (datePicking) {
                JumpToDateDialog(
                    onPick = { dayStart ->
                        datePicking = false
                        onJumpToDate(dayStart)
                    },
                    onDismiss = { datePicking = false }
                )
            }

            // The navigation bar's strip, filled with the colour the plain
            // composer's fade ends in, so the bar reads as the bottom of the
            // composer rather than a window onto the messages scrolling
            // under it (the owner's word, 7 October, 2.0.1). The capsule
            // composer in For geeks keeps the bar clear: floating over the
            // conversation is the point of it.
            if (!capsule && composerLift > 0.dp) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(composerLift)
                        .background(chatBackgroundBottom())
                )
            }

            // The composer and its banners, over the list rather than
            // under it. Bottom-centred in the shared Box; the Column keeps
            // the reply banner and the attachment chip stacked above the
            // capsule and moving with it.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = composerLift)
            ) {
                // Going through the hits in the conversation (2.9.1): "1 of
                // 22", older and newer, and the list on asking — in the
                // composer's place, as Telegram puts it.
                // Rising out of the composer and sinking back into it (2.9.2)
                // rather than blinking in and out; the last state stays on it
                // while it goes, so it does not empty itself on the way.
                val searchShown = state.search.isOpen && state.search.query.isNotBlank() && !state.search.asList
                var lastSearch by remember { mutableStateOf(state.search) }
                if (searchShown) lastSearch = state.search
                AnimatedVisibility(
                    visible = searchShown,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                        expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec(), shrinkTowards = Alignment.Bottom)
                ) {
                    ChatSearchBar(
                        search = lastSearch,
                        onStep = onSearchStep,
                        onAsList = { keyboardController?.hide(); onSearchAsList(true) }
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.End).onSizeChanged { jumpButtonsHeight = it.height },
                    horizontalAlignment = Alignment.End
                ) {
                    // Unseen mentions and reactions (2.9.1), as Telegram stacks
                    // them over the arrow down: each goes to the oldest, with
                    // how many there are.
                    UnreadJumps(
                        mentions = if (state.canJumpToChatUnread) detail?.chat?.unreadMentionCount ?: 0 else 0,
                        reactions = if (state.canJumpToChatUnread) detail?.chat?.unreadReactionCount ?: 0 else 0,
                        onMention = { onNextUnread(false) },
                        onReaction = { onNextUnread(true) },
                        modifier = Modifier.padding(end = 16.dp, bottom = 4.dp)
                    )
                    // Back to the newest message, once the conversation has been
                    // scrolled away from it — with how many are unread on it,
                    // as Telegram does. Here, at the top of the composer's own
                    // column, so it always sits just above whatever the composer
                    // has grown to. It used to be anchored to the bottom corner
                    // of the list, which the floating composer now covers, and
                    // it was there and could not be seen.
                    // The glass overlay ignores parent clipping and scaling but
                    // follows the transformed origin, displacing the whole button.
                    val glassJumps = LocalChatGlass.current != null
                    AnimatedVisibility(
                        visible = showJump,
                        modifier = Modifier.padding(end = 16.dp, bottom = 4.dp),
                        // Its room opens and closes with it (2.9.2), so the heart
                        // and the @ stacked over it ride up and down rather than
                        // jumping a button's height at once.
                        enter = if (glassJumps) EnterTransition.None else fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                            scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) +
                            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Top),
                        exit = if (glassJumps) ExitTransition.None else fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = .8f) +
                            shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Top)
                    ) {
                        val unread = detail?.chat?.unreadCount ?: 0
                        BadgedBox(
                            badge = {
                                // Primary, as the chat list counts: unread is not
                                // an error, which is the badge's default colour.
                                if (unread > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) { Text(if (unread > 99) "99+" else unread.toString()) }
                                }
                            }
                        ) {
                            val glass = LocalChatGlass.current
                            val fill = FloatingActionButtonDefaults.containerColor
                            SmallFloatingActionButton(
                                containerColor = if (glass == null) fill else Color.Transparent,
                                contentColor = androidx.compose.material3.contentColorFor(fill),
                                modifier = glass?.surface(12.dp, fill) ?: Modifier,
                                onClick = {
                                    val anchor = returns.lastOrNull()
                                    if (anchor != null) {
                                        pendingJumpOrigin = null
                                        returning = anchor
                                        onJumpToMessage(anchor.messageId)
                                    } else if (state.isDetached) {
                                        // The latest messages replace the stretch
                                        // on screen, and the list starts at their
                                        // end; there is nothing between to glide
                                        // through.
                                        onJumpToLatest()
                                    } else {
                                        scope.launch { listState.animateScrollToItem(0) }
                                    }
                                },
                                // Flat, at the owner's request: it floats over the
                                // conversation, not over a page, and a shadow on
                                // the wallpaper read as a smudge under it.
                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
                            ) {
                                Icon(Symbols.KeyboardArrowDown, contentDescription = when (returns.lastOrNull()?.fromPin) {
                                    null -> tr("Jump to latest", "К последним")
                                    true -> tr("Return to reading", "Вернуться к месту чтения")
                                    false -> tr("Return to reply", "Вернуться к ответу")
                                })
                            }
                        }
                    }
                }

                // The mini player, over the composer: where the thumb is,
                // as it sits over the navigation bar on Home (1.6.7). Measured,
                // so the newest message is not left behind it.
                Box(Modifier.onSizeChanged { playerBarHeight = it.height }) { playerBar() }

                // What the banner and the chip last showed, kept while they
                // fold away: the state is cleared the moment a reply is sent
                // or dismissed, and an exit animating an empty banner had no
                // height to shrink from — it went at once, and the mini
                // player above dropped in one jump (fixed in 1.6.10).
                val bannerNow = state.editing ?: state.replyTo
                var bannerShown by remember { mutableStateOf(bannerNow) }
                var bannerEditing by remember { mutableStateOf(state.editing != null) }
                if (bannerNow != null) {
                    bannerShown = bannerNow
                    bannerEditing = state.editing != null
                }
                var attachmentShown by remember { mutableStateOf(state.pendingAttachment) }
                state.pendingAttachment?.let { attachmentShown = it }

                // Photos and files are inside the plain field (see ComposerBar's
                // inField); above it only for the capsule, or for a recording
                // waiting for Send, which keeps its chip.
                val trayInField = !capsule &&
                    (attachmentShown is AttachmentDraft.Photos || attachmentShown is AttachmentDraft.Files)
                val pendingTray = state.pendingAttachment
                val trayContent: (@Composable () -> Unit)? =
                    if (trayInField && (pendingTray is AttachmentDraft.Photos || pendingTray is AttachmentDraft.Files)) {
                        {
                            AttachmentTray(
                                draft = pendingTray as AttachmentDraft,
                                onRemove = onAttachmentRemoved,
                                onMove = onAttachmentMoved,
                                onAddMore = { onAttachmentSheetOpenChange(true) },
                                onEdit = { editingPhoto = it },
                                inField = true
                            )
                        }
                    } else {
                        null
                    }
                AnimatedVisibility(
                    visible = state.pendingAttachment != null && !trayInField,
                    // As the reply banner below: folding, so nothing under it jumps.
                    // Above the banner, so the banner stays joined to the field.
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                        expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom)
                ) {
                    when (val shown = attachmentShown) {
                        // Photos and files as pictures and tiles, each one its
                        // own to take out or move (2.0); a recording waiting
                        // for Send keeps its chip.
                        is AttachmentDraft.Photos, is AttachmentDraft.Files -> AttachmentTray(
                            draft = shown as AttachmentDraft,
                            onRemove = onAttachmentRemoved,
                            onMove = onAttachmentMoved,
                            onAddMore = { onAttachmentSheetOpenChange(true) },
                            onEdit = { editingPhoto = it }
                        )
                        else -> AttachmentChip(draft = shown, onClear = onAttachmentCleared)
                    }
                }

                AnimatedVisibility(
                    visible = state.replyTo != null || state.editing != null,
                    // Folding as well as fading, both ways: with only a fade
                    // the banner's height went at once when a reply was sent
                    // or dismissed, and the mini player and the capsule
                    // under it dropped in one jump.
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                        expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom)
                ) {
                    // One banner for both: they are alternatives, never both at
                    // once, and each cancels the other when chosen.
                    bannerShown?.let { message ->
                        ComposerBanner(
                            // A quote shows what is quoted, not the whole (2.0).
                            message = state.replyQuote
                                ?.takeIf { !bannerEditing }
                                ?.let { (quote, _) -> message.copy(text = "“$quote”") }
                                ?: message,
                            isEditing = bannerEditing,
                            onOpen = { followMessage(message.id) },
                            onCancel = onComposerBannerCancelled,
                            plain = !capsule
                        )
                    }
                }


                if (state.selection.isActive) {
                    // The toolbar takes the composer's place rather than floating
                    // over it. Nothing can be typed while a selection is up, so
                    // leaving the field there would be a control that does nothing.
                    if (state.forwardSheetOpen) {
                        ForwardSheet(
                            targets = state.forwardTargets,
                            count = state.selection.count,
                            onDismiss = onForwardDismissed,
                            onPick = onForwardTo,
                            contacts = state.forwardContacts,
                            onPickContact = onForwardToContact
                        )
                    }

                    SelectionToolbar(
                        count = state.selection.count,
                        actions = state.availableActions,
                        onCopy = {
                            copyToClipboard(copyText(state.selectedMessages))
                            onSelectionCleared()
                        },
                        onForward = onForwardRequested,
                        onDelete = onSelectionDeleteRequested,
                        onClear = onSelectionCleared
                    )
                } else {
                    state.contactPicker?.let { contacts ->
                        ContactPickerSheet(
                            contacts = contacts,
                            onPick = onContactPicked,
                            onDismiss = onContactPickerDismiss
                        )
                    }

                    // An inline bot's answers, over the field the query is typed in (2.0).
                    AnimatedVisibility(
                        visible = state.inline != null,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom)
                    ) {
                        inlineShown?.let { panel ->
                            InlineResultsPanel(panel = panel, onPick = onInlineResultPicked, onMore = onInlineMore)
                        }
                    }
                    if (botKeyboard != null && botPanelVisible) {
                        ReplyKeyboardPanel(
                            modifier = Modifier.onSizeChanged { botPanelHeight = it.height },
                            keyboard = botKeyboard,
                            onKey = { key ->
                                onReplyKey(key)
                                if (botKeyboard.oneTime) botKeyboardShown = false
                            }
                        )
                    }
                    Box(Modifier.onSizeChanged { composerHeight = it.height }) {
                    val channel = state.detail?.chat
                    if (!canPost && channel != null) {
                        ChannelFooter(
                            standing = channel.channelStanding,
                            isMuted = channel.isMuted,
                            onMuteToggle = onChannelMuteToggle,
                            onJoin = onChannelJoin,
                            isGroup = channel.isGroup,
                            onDiscuss = state.detail?.discussionChatId?.let { id -> { onOpenDiscussion(id) } }
                        )
                    } else ComposerBar(
                        placeholder = botKeyboard?.placeholder?.takeIf { it.isNotBlank() } ?: tr("Message", "Сообщение"),
                        botKeyboardShown = botKeyboard?.let { botKeyboardShown },
                        onBotKeyboardToggle = {
                            botKeyboardShown = !botKeyboardShown
                            // One keyboard at a time: the bot's comes up as
                            // the system one goes down, and the other way.
                            if (botKeyboardShown) keyboardController?.hide()
                        },
                        value = state.draft,
                        onExpandCaption = if (state.pendingAttachment != null) ({ expandedCaption = true }) else null,
                        onValueChange = onDraftChange,
                        // The plus opens its panel in the keyboard's place,
                        // and, turned into a cross, puts it away (2.2).
                        attachOpen = attachOpen,
                        onAttach = {
                            if (attachOpen) {
                                onAttachmentSheetOpenChange(false)
                            } else {
                                keyboardController?.hide()
                                botKeyboardShown = false
                                onExpressionsClose()
                                onAttachmentSheetOpenChange(true)
                            }
                        },
                        expressionsOpen = expressionsOpen,
                        onExpressions = {
                            keyboardController?.hide()
                            botKeyboardShown = false
                            onAttachmentSheetOpenChange(false)
                            onExpressionsOpen()
                        },
                        onKeyboard = {
                            // The panel stays until the keyboard is up over
                            // it, and is put away then; see imeTarget.
                            composerFocus.requestFocus()
                            keyboardController?.show()
                        },
                        // The same launch the sheet's camera entry makes,
                        // shared now that it has a permission to ask first.
                        onCamera = onTakePhoto,
                        onVideoNoteStart = {
                            val missing = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                .filter {
                                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                                }
                            if (missing.isNotEmpty()) {
                                cameraAndMicrophone.launch(missing.toTypedArray())
                            } else if (videoNoteSince == null) {
                                videoNoteSince = System.currentTimeMillis()
                                videoNoteStart.value = scope.launch {
                                    if (!videoNotes.start(lifecycleOwner)) {
                                        videoNoteSince = null
                                        snackbarHostState.showSnackbar(tr("The camera could not be opened", "Не удалось открыть камеру"))
                                    }
                                }
                            }
                        },
                        onVideoNoteStop = stopVideoNote,
                        onVideoNoteCancel = cancelVideoNote,
                        onVideoNoteLock = { if (videoNoteSince != null) videoNoteLocked = true },
                        onSend = onSend,
                        // Held, send offers its choices (2.2). None for an
                        // edit, which is not a message going out; a schedule
                        // only for text, which is all Telegram schedules here;
                        // "when online" only to a person who can be online.
                        sendChoices = if (state.editing != null) SendChoices() else {
                            val chat = state.detail?.chat
                            val person = chat != null && !chat.isGroup && !chat.isChannel && !chat.isBot && !chat.isSavedMessages
                            SendChoices(
                                withoutSound = if (chat?.isSavedMessages == true) null else {
                                    { onSendWith(SendOptions(silent = true)) }
                                },
                                whenOnline = if (person) {
                                    { onSendWith(SendOptions(whenOnline = true)) }
                                } else null,
                                asFiles = if (state.pendingAttachment is AttachmentDraft.Photos) onSendAsFiles else null,
                                schedule = if (state.pendingAttachment == null) {
                                    { schedulePicking = true }
                                } else null
                            )
                        },
                        recordingSince = recordingSince,
                        onRecordStart = {
                            if (ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                microphone.launch(Manifest.permission.RECORD_AUDIO)
                            } else if (recorder.start()) {
                                recordingSince = System.currentTimeMillis()
                            }
                        },
                        onRecordStop = {
                            recordingSince = null
                            recorder.stop()?.let { recording ->
                                onAttachmentPicked(
                                    AttachmentDraft.Voice(
                                        path = recording.path,
                                        durationSeconds = recording.durationSeconds,
                                        waveform = recording.waveform
                                    )
                                )
                                // For geeks → Ask before sending a recording:
                                // left in the composer, to be sent or taken
                                // back, rather than gone with the finger.
                                if (!geeks.confirmRecordings) onSend()
                            }
                        },
                        onRecordCancel = {
                            recordingSince = null
                            recorder.cancel()
                        },
                        onSampleAmplitude = recorder::sample,
                        hasAttachment = state.pendingAttachment != null,
                        focusRequester = composerFocus,
                        attachedAbove = state.replyTo != null || state.editing != null,
                        capsule = capsule,
                        inField = trayContent
                    )
                    }
                }
            }
            }

            PanelSlot(imeInsets = imeInsets, restingNav = restingNav, open = panelOpen) {
            // Up from the bottom as the keyboard comes, and back down (2.3),
            // when it opens on the screen's bottom. Not with the keyboard
            // there — on its way down after the emoji button, or up after the
            // keyboard one: the panel is under it then (see PanelSlot), and
            // rising too would have the two pull the composer two ways. Not
            // between the plus and the emoji panel either, which are the
            // same height and swap in place. Read once, not followed: the
            // keyboard's every frame would recompose this.
            val keyboardThere = Snapshot.withoutReadObservation { imeInsets.getBottom(density) > 0 }
            val still = LocalReduceMotion.current
            // What was last open, kept on screen while it slides away.
            val shown = remember { ShownPanel() }
            if (panelOpen) {
                shown.attach = attachOpen
                shown.tab = state.expressions
            }
            AnimatedVisibility(
                visible = panelOpen,
                enter = if (keyboardThere || still) EnterTransition.None else expandVertically(PANEL_RISE, expandFrom = Alignment.Top),
                exit = if (keyboardThere || still) ExitTransition.None else shrinkVertically(PANEL_FALL, shrinkTowards = Alignment.Top)
            ) {
            // What the plus opens, in the keyboard's place as the emoji panel
            // is (2.2, after Google Messages): the composer stays above it.
            if (shown.attach) {
                AttachPanel(
                    // The keyboard's height, as the emoji panel's is.
                    height = panelHeight,
                    bottomInset = navBarHeight,
                    onPickPhoto = {
                        photoPicker.launch(
                            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onPickFile = { filePicker.launch(arrayOf("*/*")) },
                    onTakePhoto = onTakePhoto,
                    onGifs = {
                        onAttachmentSheetOpenChange(false)
                        onExpressionTab(ExpressionTab.Gifs)
                    },
                    onStickers = {
                        onAttachmentSheetOpenChange(false)
                        onExpressionTab(ExpressionTab.Stickers)
                    },
                    onPoll = if (state.canSendPolls) onPollOpen else null,
                    onChecklist = if (detail?.chat?.canPost != false) {
                        { checklistWriting = true }
                    } else {
                        null
                    },
                    onContact = onContactPickerOpen,
                    onLocation = {
                        onAttachmentSheetOpenChange(false)
                        if (hasLocationPermission(context)) {
                            locationOpen = true
                        } else {
                            locationPermission.launch(LOCATION_PERMISSIONS)
                        }
                    },
                    // A time for what is typed; nothing typed, nothing to schedule.
                    onSchedule = if (state.draft.isNotBlank() && state.pendingAttachment == null && state.editing == null) {
                        {
                            onAttachmentSheetOpenChange(false)
                            schedulePicking = true
                        }
                    } else null
                )
            }

            // Under the composer, in the keyboard's place; see keyboardHeight.
            shown.tab?.let { tab ->
                ExpressionPanel(
                    tab = tab,
                    height = panelHeight,
                    // Up to three quarters of the screen, pulled by its
                    // handle; the header and the composer stay in view.
                    expandedHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * PANEL_EXPANDED_SHARE + navBarHeight,
                    stickers = state.stickerPicker,
                    gifs = state.gifPicker,
                    onTab = onExpressionTab,
                    onEmoji = { emoji -> onDraftChange(state.draft + emoji) },
                    onBackspace = { onDraftChange(dropLastGrapheme(state.draft)) },
                    onStickerSetSelected = onStickerSetSelected,
                    onStickerPicked = onStickerPicked,
                    onStickerSetOpened = onStickerSetOpened,
                    onStickerSetMoved = onStickerSetMoved,
                    onStickerSetInstalled = onStickerSetInstalled,
                    onStickerAsImage = { sticker ->
                        scope.launch { onStickerImage(stickerAsPicture(context, sticker, fileLoader)) }
                    },
                    onGifQueryChange = onGifQueryChange,
                    onGifVisible = onGifVisible,
                    onGifPicked = onGifPicked,
                    customEmoji = state.customEmoji,
                    onCustomEmojiSetSelected = onCustomEmojiSetSelected,
                    onCustomEmojiPicked = onCustomEmojiPicked,
                    bottomInset = navBarHeight
                )
            }
            }
            }
        }

        }
        }

        state.namingTag?.let { tag ->
            SavedTagNameDialog(tag = tag, onSave = onSavedTagNamed, onDismiss = { onSavedTagNaming(null) })
        }

        state.translation?.let { translation ->
            TranslationDialog(
                translation = translation,
                onCopy = { text ->
                    copyToClipboard(text)
                    onTranslationDismissed()
                },
                onDismiss = onTranslationDismissed
            )
        }

        state.pendingDelete?.let { target ->
            DeleteMessageDialog(
                message = target,
                onDismiss = onDeleteDismissed,
                onDelete = { forEveryone -> onDeleteConfirmed(target, forEveryone) }
            )
        }

        // One gallery for both: a photo or a video opens among the
        // chat's others, a swipe apart. See MediaGallery.
        (state.viewingPhoto ?: state.viewingVideo)?.let { opened ->
            val gallery = remember(state.messages, opened) { galleryOf(state.messages, opened) }
            MediaGallery(
                items = gallery,
                startId = opened.id,
                sourceTitle = state.detail?.chat?.title.orEmpty(),
                canReply = state.detail?.chat?.canReply != false,
                onMessageAction = onGalleryAction,
                transfers = state.transfers,
                onPage = onGalleryPage,
                onDismiss = {
                    onPhotoClosed()
                    onVideoClosed()
                }
            )
        }

        reactionDetails?.let { (message, emoji) ->
            androidx.compose.runtime.key(message.id, emoji) {
                ReactionSendersSheet(
                    emoji = emoji,
                    onDismiss = { reactionDetails = null },
                    loadPage = { offset -> loadReactionSenders(message, emoji, offset) }
                )
            }
        }
        state.reactingTo?.let { target ->
            ReactionPicker(
                available = quickReactions,
                chosen = target.reactions.firstOrNull { it.isChosen }?.emoji,
                onDismiss = onReactionPickerDismissed,
                onPick = { emoji -> onReactionToggled(target, emoji) }
            )
        }

        if (state.confirmingSelectionDelete) {
            DeleteSelectionDialog(
                count = state.selection.count,
                actions = state.availableActions,
                onDismiss = onSelectionDeleteDismissed,
                onDelete = onSelectionDeleted
            )
        }
    }

    // A note opened out of its card, over the whole screen (2.9).
    NoteOpened(
        note = openNote,
        from = openNote?.let { noteBounds[it.first().id] },
        onClosed = { openNote = null },
        onOpenPicture = { picture ->
            if (picture.contentType == MessageContentType.Photo) onPhotoOpened(picture) else onVideoOpened(picture)
        },
        // Only a note of one message: an edit is of one message's words.
        onEdit = { single -> if (single.canBeEdited && noteBody(single).isNotEmpty()) onEdit(single) },
        onRemind = { note -> remindingNote = note },
        // A note of several is deleted whole, through the same question a
        // selection of messages is asked.
        onDelete = { note ->
            val single = note.singleOrNull()
            if (single != null) {
                onDeleteRequested(single)
            } else {
                note.forEach { if (it.id !in state.selection) onSelectionToggled(it) }
                onSelectionDeleteRequested()
            }
        }
    )

    // Over everything, the bars included, while a video message records:
    // laid after the Scaffold, so it is drawn on top of it.
    VideoNoteCapture(
        recorder = videoNotes,
        since = videoNoteSince,
        onLimit = stopVideoNote,
        locked = videoNoteLocked,
        onSend = stopVideoNote,
        onDelete = cancelVideoNote,
        onStop = previewVideoNote
    )
    state.webApp?.let { app -> MiniAppSheet(app = app, theme = webAppTheme, onClose = onWebAppClosed) }
    state.report?.let { report ->
        ReportSheet(step = report.step, onAnswer = onReportAnswer, onDismiss = onReportDismissed)
    }
    VideoNotePreview(
        note = videoNotePreview,
        onSend = sendPreviewedVideoNote,
        onDelete = deletePreviewedVideoNote
    )
    // Back, while a locked recording is up, throws it away rather than
    // leaving the chat with the camera still running; and the same for one
    // being watched before it is sent.
    BackHandler(enabled = videoNoteLocked) { cancelVideoNote() }
    BackHandler(enabled = videoNotePreview != null) { deletePreviewedVideoNote() }
}

/**
 * Lays out the header, pin, conversation and bottom panel. The panel is measured
 * before the pin so it can keep its requested height while leaving room for
 * the composer, including as the panel expands or collapses.
 */
@Composable
private fun ChatContentLayout(
    topInset: Dp,
    composerRoom: Dp,
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val still = LocalReduceMotion.current
    var fits by remember { mutableStateOf(true) }
    val reveal by animateFloatAsState(
        targetValue = if (fits) 1f else 0f,
        animationSpec = tween(180),
        label = "Pinned message"
    )
    val pinModifier = if (still) Modifier else Modifier.clipToBounds().graphicsLayer {
        translationY = size.height * (reveal - 1f)
        alpha = reveal
    }
    Layout(content = { content(pinModifier) }, modifier = modifier) { (header, pin, conversation, panel), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val inset = topInset.roundToPx().coerceAtMost(constraints.maxHeight)
        val top = header.measure(loose.copy(maxHeight = constraints.maxHeight - inset))
        val remaining = constraints.maxHeight - top.height - inset
        val composerHeight = composerRoom.roundToPx()
        val picker = panel.measure(loose.copy(maxHeight = (remaining - composerHeight).coerceAtLeast(0)))
        val pinned = pin.measure(loose.copy(maxHeight = remaining))
        val roomAbovePanel = remaining - picker.height
        val showPin = picker.height == 0 || pinned.height + composerHeight <= roomAbovePanel
        // Decide from the full height so a collapsing pin cannot trigger its own return.
        fits = showPin
        val fraction = if (!still) reveal else if (showPin) 1f else 0f
        val pinHeight = (pinned.height * fraction).roundToInt()
        // Keep the composer at full height even if the keyboard opens in one frame.
        val conversationHeight = maxOf(roomAbovePanel - pinHeight, minOf(composerHeight, roomAbovePanel))
        val bodyHeight = conversationHeight + inset
        val body = conversation.measure(loose.copy(minHeight = bodyHeight, maxHeight = bodyHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (inset == 0) top.placeRelative(0, 0)
            body.placeRelative(0, top.height + roomAbovePanel - conversationHeight)
            if (inset > 0) top.placeRelative(0, inset)
            if (pinHeight > 0) pinned.placeRelative(0, top.height + inset)
            picker.placeRelative(0, constraints.maxHeight - picker.height)
        }
    }
}

/** See where it is called: the date pill that floats at the top while the conversation scrolls. */
@Composable
private fun FloatingDay(
    listState: androidx.compose.foundation.lazy.LazyListState,
    messages: List<ChatMessage>,
    modifier: Modifier = Modifier,
    onPickDate: () -> Unit = {}
) {
    // The topmost message on screen: the list is laid out from the bottom,
    // so that is the visible item furthest from item 0. Its key is its id.
    val topDate by remember(messages) {
        derivedStateOf {
            val top = listState.layoutInfo.visibleItemsInfo.maxByOrNull { it.index }
            val id = top?.key as? Long
            messages.firstOrNull { it.id == id }?.date ?: 0L
        }
    }
    var shown by remember { mutableStateOf(false) }
    val moving = listState.isScrollInProgress
    LaunchedEffect(moving) {
        if (moving) {
            shown = true
        } else {
            delay(FLOATING_DAY_LINGER_MS)
            shown = false
        }
    }
    AnimatedVisibility(
        visible = shown && topDate > 0L,
        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        modifier = modifier
    ) {
        DaySeparator(topDate, onClick = onPickDate, floating = true)
    }
}

/**
 * A day separator: "Today", "Yesterday" or the date. Tapped, when
 * [onClick] is given, it opens the date picker that takes the conversation
 * to another day (2.0), as the official client's does.
 */
@Composable
internal fun DaySeparator(date: Long, onClick: (() -> Unit)? = null) =
    DaySeparator(date, onClick, floating = false)

@Composable
private fun DaySeparator(date: Long, onClick: (() -> Unit)?, floating: Boolean) {
    val glass = LocalChatGlass.current.takeIf { floating }
    val tint = MaterialTheme.colorScheme.surfaceContainerHigh
    val label = remember(date) { dayLabel(date) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        // A clickable modifier rather than a clickable Surface, which would
        // grow the pill to a 48dp touch target and push the messages apart.
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (glass == null) tint else Color.Transparent,
            modifier = Modifier
                .then(glass?.surface(16.dp, tint) ?: Modifier)
                .clip(MaterialTheme.shapes.large)
                .clickable(enabled = onClick != null) { onClick?.invoke() }
                .semantics { if (onClick != null) contentDescription = tr("$label, go to a date", "$label, перейти к дате") }
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/**
 * What the chat has pinned, under the app bar.
 *
 * A `Surface` rather than a second `TopAppBar`: it is part of the
 * conversation, not a second place to navigate from, and the accent bar down
 * its left edge is the same device the quoted block inside a bubble uses for
 * the same idea — this text belongs to another message.
 *
 * One line, ellipsised. A pinned message can be as long as any other, and a
 * bar that grows to fit it would push the conversation off the screen to show
 * something the tap already leads to.
 */
@Composable
internal fun PinnedMessageBar(
    message: ChatMessage,
    onClick: () -> Unit
) {
    val glass = LocalChatGlass.current
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    val shape = if (glass == null) androidx.compose.ui.graphics.RectangleShape else CircleShape
    val glassCapsule = glass?.let {
        Modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .then(it.surface(100.dp, fill))
            .clip(shape)
    } ?: Modifier
    Surface(
        color = if (glass == null) fill else Color.Transparent,
        contentColor = androidx.compose.material3.contentColorFor(fill),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .then(glassCapsule)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    tr("Pinned message", "Закреплённое сообщение"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    message.text.ifBlank { tr("Attachment", "Вложение") },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The line between what has been read and what has not.
 *
 * The same shape as the day separator, in the primary colour rather than the
 * neutral one: both divide the conversation, but only this one is about the
 * reader. Where it goes is decided in :core — see `unreadDividerIndex`.
 */
@Composable
internal fun UnreadSeparator() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = tr("Unread messages", "Непрочитанные сообщения"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/**
 * The people to draw in a group's header.
 *
 * The fallback, for when there is no member list to have: a channel has
 * subscribers rather than members and does not answer, and a group that
 * refuses the call should still show a header.
 *
 * It was the only source until `ChatDetail.members` existed, and the
 * difference is worth stating: this shows who is *talking*, not who is
 * *present*, so anybody quiet is missing from it. The real list is preferred
 * wherever the server gives one.
 *
 * The shape each person gets is keyed on their id either way, so nobody's
 * shape changes when the list does.
 *
 * Own messages are left out. The cluster answers "who else is here", and a
 * person already knows they are.
 */
internal fun clusterMembers(messages: List<ChatMessage>): List<ClusterMember> =
    messages
        .asReversed()
        .asSequence()
        .filterNot { it.isOutgoing }
        .mapNotNull { message ->
            val name = message.senderName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ClusterMember(
                name = name,
                seed = message.senderId ?: name.hashCode().toLong(),
                photoPath = message.senderPhotoPath
            )
        }
        .distinctBy { it.seed }
        .toList()

/** How small a new message starts before it springs to size. */
internal const val POP_FROM = 0.72f

/** How far below its place a new message starts. */
internal val POP_RISE = 28.dp

/** How long after opening before the conversation's items animate their moves. */
internal const val SETTLE_MILLIS = 900L

/**
 * Where the message at [index] in time sits in the conversation's list,
 * which is laid out from the bottom with the newest message as item 0.
 */
internal fun listIndexOf(index: Int, messages: List<ChatMessage>): Int = messages.lastIndex - index

private data class ReadingAnchor(val messageId: Long, val offsetPx: Int, val fromPin: Boolean)

/** How strongly a jumped-to message is lit: a state layer's weight, not a fill. */
internal const val HIGHLIGHT_ALPHA = 0.16f

internal val HIGHLIGHT_CORNER = 20.dp

/** The panel's height before the keyboard has been seen: a keyboard's, near enough. */
/** How much of the screen the expression panel may be pulled up to. */
private const val PANEL_EXPANDED_SHARE = 0.72f
private val PANEL_DEFAULT_HEIGHT = 300.dp

/** No shorter than this, whatever a floating or split keyboard measured. */
private val PANEL_MIN_HEIGHT = 240.dp

/** How soon after a drag put the keyboard away a flick back brings it up. */
private const val KEYBOARD_BACK_WITHIN_MS = 2_500L
/** How fast that flick back has to be, in px a second: a deliberate one. */
private const val KEYBOARD_BACK_FLING = 2_500f

/** How often a running recording is said again; see OwnActivityPacer for how often it reaches Telegram. */
private const val OWN_ACTIVITY_TICK_MS = 1_000L

/**
 * Where the emoji panel and the plus's stand, under the composer (2.2.1).
 *
 * The screen's column already stands off the bottom by the keyboard, so a
 * panel under the composer while the keyboard is still there — on its way
 * down after the emoji button, or on its way up after the keyboard one —
 * used to stack on top of it: the composer leapt up by the panel's height
 * and came back down. Here the panel takes only the room the keyboard does
 * not already, and runs on underneath it, where the keyboard covers it:
 * the composer stands on whichever is taller, which, the two being the same
 * height, is the same place throughout. The keyboard slides away off the
 * panel, or over it, the way Messages does it.
 *
 * Never less than the resting navigation bar while a panel is up: the
 * composer drops its own lift for the bar then (composerLift), so this
 * stands in for it and the composer does not step when the panel goes.
 */
@Composable
private fun PanelSlot(
    imeInsets: WindowInsets,
    restingNav: Int,
    /**
     * Whether a panel is open, as against one sliding away (2.3). Open, the
     * composer drops its lift for the navigation bar and this slot holds
     * the bar's height for it; sliding away, the lift is back already, so
     * the slot gives up the bar's height too — or the composer would jump
     * by it as the panel started down.
     */
    open: Boolean,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                // Read here, in layout, as the keyboard slides: a frame of
                // its movement re-lays this out and recomposes nothing.
                val ime = imeInsets.getBottom(density)
                val underKeyboard = if (open) (ime - restingNav).coerceAtLeast(0) else maxOf(ime, restingNav)
                val placeable = measurable.measure(
                    constraints.copy(
                        minHeight = 0,
                        maxHeight = if (constraints.hasBoundedHeight) {
                            constraints.maxHeight + underKeyboard
                        } else {
                            Constraints.Infinity
                        }
                    )
                )
                val shown = if (placeable.height == 0) {
                    0
                } else {
                    maxOf(if (open) restingNav else 0, placeable.height - underKeyboard).coerceAtMost(placeable.height)
                }
                layout(placeable.width, shown) { placeable.place(0, 0) }
            }
    ) {
        content()
    }
}

/** The panel last open, which goes on being drawn while it slides away; see PanelSlot. */
private class ShownPanel {
    var attach: Boolean = false
    var tab: ExpressionTab? = null
}

/**
 * The panels come up and go down on the keyboard's own curves: Android
 * shows the keyboard over 285 ms on (0.2, 0, 0, 1), and the panel in its
 * place should arrive the way it does.
 */
private val PANEL_RISE = tween<IntSize>(durationMillis = 285, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
private val PANEL_FALL = tween<IntSize>(durationMillis = 200, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))

/**
 * Buttons over the conversation for what is unseen besides messages
 * (2.9.1): an @ for mentions and a heart for reactions, each with its
 * count, each a small FAB as the arrow down is — and gone when there are
 * none.
 */
@Composable
private fun UnreadJumps(
    mentions: Int,
    reactions: Int,
    onMention: () -> Unit,
    onReaction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        AnimatedJump(mentions, Symbols.AlternateEmail, tr("Unread mentions", "Непрочитанные упоминания"), onMention)
        AnimatedJump(
            reactions,
            Symbols.FavoriteFilled,
            tr("Unread reactions", "Непрочитанные реакции"),
            onReaction,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    }
}

/**
 * One of the jumps, growing in and shrinking away as the arrow down does
 * (2.9.2) — they used to blink. The count it last had stays on it while it
 * goes, so it does not read 0 on the way out.
 */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AnimatedJump(
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: Color = FloatingActionButtonDefaults.containerColor
) {
    var shown by remember { mutableIntStateOf(count) }
    if (count > 0) shown = count
    val glassJumps = LocalChatGlass.current != null
    AnimatedVisibility(
        visible = count > 0,
        enter = if (glassJumps) EnterTransition.None else fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
            scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) +
            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
        exit = if (glassJumps) ExitTransition.None else fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = .8f) +
            shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom)
    ) {
        Box(Modifier.padding(top = 8.dp)) { UnreadJump(icon, shown, label, onClick, containerColor) }
    }
}

@Composable
private fun UnreadJump(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    label: String,
    onClick: () -> Unit,
    containerColor: Color
) {
    val glass = LocalChatGlass.current
    BadgedBox(
        badge = {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) { Text(if (count > 99) "99+" else count.toString()) }
        }
    ) {
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = if (glass == null) containerColor else Color.Transparent,
            contentColor = androidx.compose.material3.contentColorFor(containerColor),
            modifier = glass?.surface(12.dp, containerColor) ?: Modifier,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

/**
 * The hits gone through in the conversation (2.9.1): which of how many is
 * on screen, the arrows to the older and the newer, and the list on asking.
 */
@Composable
private fun ChatSearchBar(search: ChatSearchState, onStep: (Boolean) -> Unit, onAsList: () -> Unit) {
    val glass = LocalChatGlass.current
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    Surface(
        color = if (glass == null) fill else Color.Transparent,
        contentColor = androidx.compose.material3.contentColorFor(fill),
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(glass?.surface(100.dp, fill) ?: Modifier)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            val count = search.results.size
            IconButton(onClick = { onStep(true) }, enabled = search.current < count - 1) {
                Icon(Symbols.KeyboardArrowUp, contentDescription = tr("Older match", "Более раннее"))
            }
            IconButton(onClick = { onStep(false) }, enabled = search.current > 0) {
                Icon(Symbols.KeyboardArrowDown, contentDescription = tr("Newer match", "Более позднее"))
            }
            Text(
                when {
                    search.isSearching -> tr("Searching…", "Поиск…")
                    count == 0 -> tr("Nothing found", "Ничего не найдено")
                    else -> tr("${search.current + 1} of $count", "${search.current + 1} из $count")
                },
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            if (count > 0) {
                TextButton(onClick = onAsList) { Text(tr("Show as list", "Списком")) }
            }
        }
    }
}
