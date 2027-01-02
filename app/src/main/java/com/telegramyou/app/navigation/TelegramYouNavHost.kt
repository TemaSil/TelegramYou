package com.telegramyou.app.navigation

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.ui.chat.LocalMediaOrigins
import com.telegramyou.app.ui.chat.MediaOrigins
import com.telegramyou.app.ui.lock.AppLockSettingsScreen
import com.telegramyou.app.settings.AppLockStore
import com.telegramyou.app.ui.chat.LocalCustomEmojiLoader
import com.telegramyou.app.ui.folders.FolderEditScreen
import com.telegramyou.app.ui.folders.FolderEditViewModel
import com.telegramyou.app.ui.folders.FoldersScreen
import com.telegramyou.app.ui.folders.FoldersViewModel
import com.telegramyou.app.ui.chat.LocalFileLoader
import com.telegramyou.app.ui.stories.NewStoryViewModel
import com.telegramyou.app.ui.stories.NewStoryScreen
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRail
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.telegramyou.app.ui.chat.MediaMessageAction
import com.telegramyou.app.ui.chat.ProfileNavigationState
import androidx.compose.runtime.key
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import androidx.compose.animation.core.tween
import com.telegramyou.app.ui.motion.ChatCloseMillis
import com.telegramyou.app.ui.motion.ChatOpenMillis
import androidx.compose.runtime.rememberCoroutineScope
import com.telegramyou.app.ui.motion.LocalNavAnimatedScope
import com.telegramyou.app.ui.motion.LocalSharedTransitionScope
import com.telegramyou.app.ui.motion.containerTransform
import com.telegramyou.app.ui.motion.LocalReduceMotion
import com.telegramyou.app.ui.motion.chatContainerKey
import com.telegramyou.app.ui.motion.storyContainerKey
import com.telegramyou.app.ui.motion.ChatContainerShape
import com.telegramyou.app.ui.motion.FeedContainerShape
import com.telegramyou.app.ui.home.FeedOrigin
import com.telegramyou.app.ui.home.LocalFeedOrigin
import com.telegramyou.app.ui.motion.StoryContainerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import com.telegramyou.app.notifications.PostedNotifications
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import com.telegramyou.app.telegram.model.folderLinkSlug
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation.compose.rememberNavController
import com.telegramyou.app.settings.AppearanceStore
import com.telegramyou.app.telegram.AppVisibility
import com.telegramyou.app.telegram.TelegramRepository
import com.telegramyou.app.telegram.model.AuthState
import com.telegramyou.app.ui.auth.AuthScreen
import com.telegramyou.app.ui.auth.AuthViewModel
import com.telegramyou.app.ui.chat.ChatInfoScreen
import com.telegramyou.app.ui.groups.GroupPermissionsScreen
import com.telegramyou.app.ui.groups.GroupViewModel
import com.telegramyou.app.ui.groups.InviteLinksScreen
import com.telegramyou.app.ui.groups.JoinRequestsScreen
import com.telegramyou.app.ui.groups.TopicsScreen
import com.telegramyou.app.ui.theme.ChatColors
import com.telegramyou.app.ui.settings.AppearanceActions
import com.telegramyou.app.ui.settings.AppearanceScreen
import com.telegramyou.app.ui.people.BlockedScreen
import com.telegramyou.app.ui.people.BlockedViewModel
import com.telegramyou.app.ui.people.ContactsScreen
import com.telegramyou.app.ui.people.ContactsViewModel
import com.telegramyou.app.ui.people.PersonScreen
import com.telegramyou.app.ui.people.PersonViewModel
import com.telegramyou.app.ui.chat.ChatScreen
import com.telegramyou.app.ui.chat.ChatMediaScreen
import com.telegramyou.app.ui.chat.SharedMediaViewModel
import com.telegramyou.app.music.MusicPlayer
import com.telegramyou.app.music.NowPlaying
import com.telegramyou.app.ui.music.MiniPlayer
import com.telegramyou.app.ui.music.MusicActions
import com.telegramyou.app.ui.music.MyMusicScreen
import com.telegramyou.app.ui.music.MyMusicViewModel
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.SharedMediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.ui.chat.ChatViewModel
import com.telegramyou.app.ui.common.telegramViewModelFactory
import com.telegramyou.app.ui.components.RequestNotificationPermission
import com.telegramyou.app.ui.home.HomeScreen
import com.telegramyou.app.ui.newchat.JoinLinkScreen
import com.telegramyou.app.ui.newchat.NewChatKind
import com.telegramyou.app.ui.newchat.NewChatScreen
import com.telegramyou.app.ui.newchat.NewChatViewModel
import com.telegramyou.app.ui.home.ArchiveScreen
import com.telegramyou.app.ui.home.HomeViewModel
import com.telegramyou.app.ui.home.HomeTab
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import com.telegramyou.app.ui.settings.SettingsScreen
import com.telegramyou.app.ui.settings.GeeksScreen
import com.telegramyou.app.update.AppUpdateScreen
import com.telegramyou.app.settings.GeekStore
import com.telegramyou.app.settings.InMemoryQueryHistory
import com.telegramyou.app.settings.QueryHistory
import com.telegramyou.app.ui.home.SearchActions
import com.telegramyou.app.settings.LocalGeekSettings
import com.telegramyou.app.ui.settings.DevicesScreen
import com.telegramyou.app.ui.settings.PrivacyScreen
import com.telegramyou.app.ui.settings.PrivacyViewModel
import com.telegramyou.app.ui.settings.DevicesViewModel
import com.telegramyou.app.ui.settings.StorageScreen
import com.telegramyou.app.ui.settings.StorageViewModel
import com.telegramyou.app.ui.proxy.ProxyScreen
import com.telegramyou.app.ui.proxy.ProxyViewModel
import com.telegramyou.app.ui.stories.StoryViewModel
import com.telegramyou.app.ui.stories.StoryViewerScreen

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun TelegramYouNavHost(
    repository: TelegramRepository,
    appearance: AppearanceStore,
    /** Settings → Privacy → App lock; absent in previews. */
    appLock: AppLockStore? = null,
    /** Settings → For geeks; defaults where none is given, as in previews. */
    geeks: GeekStore? = null,
    /** Search's recent queries; kept in memory where none is given. */
    queryHistory: QueryHistory? = null,
    /** The app's music player; absent in previews. */
    music: MusicPlayer? = null,
    /** The app's voice messages; absent in previews. */
    voice: com.telegramyou.app.music.VoicePlayback? = null,
    /** A chat a notification asked to open, or null. */
    openChatId: Long? = null,
    /** Called once the request above has been acted on. */
    onChatOpened: () -> Unit = {},
    /** The downloads notification was tapped. */
    openDownloads: Boolean = false,
    onDownloadsOpened: () -> Unit = {},
    /** The login screen's mark was tapped ten times; see TelegramYouApp.setDemoMode. */
    onDemoRequested: () -> Unit = {},
    /**
     * A conversation's bubble (2.1): the chat asked for is all there is, with
     * nothing under it, so Back from it leaves — which folds the bubble.
     */
    singleChat: Boolean = false,
    /** Something shared here from another app (2.1), until it is in a composer. */
    share: com.telegramyou.app.telegram.model.IncomingShare? = null,
    /** The chat picked for [share] when it came without one. */
    onShareTarget: (Long) -> Unit = {},
    /** [share] is in a composer, or was turned away. */
    onShareHandled: () -> Unit = {},
    /** The accounts on this phone (2.3); absent in previews. */
    accounts: com.telegramyou.app.telegram.accounts.AccountManager? = null
) {
    val navController = rememberNavController()
    val accountList = accounts?.accounts?.collectAsStateWithLifecycle()?.value
    // Only the auth state is read here, and only to decide where to send the
    // person. Everything else a screen needs it asks its own state holder for.
    val auth by repository.observeAuth().collectAsStateWithLifecycle()
    val factoryContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val viewModelFactory = remember(repository) {
        telegramViewModelFactory(
            repository,
            queryHistory ?: InMemoryQueryHistory(),
            voice,
            com.telegramyou.app.ui.home.PrefsBirthdayDismissals(factoryContext)
        )
    }
    val geekSettings = LocalGeekSettings.current

    // The music player's state, for the mini player on the screens that
    // carry one and the full player behind it.
    val nowPlayingFlow = remember(music) { music?.state ?: MutableStateFlow(NowPlaying()) }
    val nowPlaying by nowPlayingFlow.collectAsStateWithLifecycle()
    val musicActions = remember(music) {
        MusicActions(
            onToggle = { music?.toggle() },
            onNext = { music?.next() },
            onPrevious = { music?.previous() },
            onSeek = { music?.seekTo(it) },
            onOrder = { music?.setOrder(it) },
            onRepeat = { music?.cycleRepeat() },
            onSpeed = { music?.cycleSpeed() },
            onPlayAt = { music?.playAt(it) },
            onLoadMore = { music?.loadMore() },
            onStop = { music?.stop() },
            onSleep = { music?.setSleep(it) },
            onSave = { music?.saveToLibrary() },
            onRemoveUpNext = { before, position -> music?.removeUpNext(before, position) },
            onUndoRemoval = { before, position -> music?.undoRemoval(before, position) },
            onMoveUpNext = { from, to -> music?.moveUpNext(from, to) },
            onReact = { music?.react(it) },
            onReply = { music?.reply(it) },
            onPlaySaved = { music?.playSaved(it) },
            onDownloadTrack = { music?.downloadTrack(it) },
            onDownloadAll = { music?.let { m -> m.downloadChat(m.state.value.queue.chatId) } },
            onNoticeShown = { music?.onNoticeShown() },
            audioSession = { music?.audioSessionId ?: 0 },
            pulse = { music?.pulse?.now() ?: 0f },
            onPulseWatched = { watched -> music?.pulse?.enabled = watched }
        )
    }
    val voiceFlow = remember(voice) { voice?.state ?: MutableStateFlow(com.telegramyou.app.music.VoiceNow()) }
    val voiceNow by voiceFlow.collectAsStateWithLifecycle()
    // The voice message over the music, when both are on: it is the one
    // talking, and the shorter-lived.
    // The full player, a bottom sheet over whatever screen is open (1.6.8).
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    // Split since 1.6.7: the voice bar stays at the top of a screen, and the
    // mini player goes to its foot, over the navigation bar or the
    // composer, where the thumb is.
    // Unless Appearance → Music puts the mini player back at the top, with
    // the voice bar, where it was until 1.6.7.
    val barLooks by appearance.settings.collectAsStateWithLifecycle()
    val topPlaybackBars: @Composable (Modifier) -> Unit = { voiceBarModifier ->
        androidx.compose.foundation.layout.Column {
            com.telegramyou.app.ui.music.VoiceBar(
                state = voiceNow,
                onToggle = { voice?.toggle() },
                onSpeed = { voice?.cycleSpeed() },
                onStop = { voice?.stop() },
                modifier = voiceBarModifier
            )
            if (barLooks.miniPlayerOnTop) MiniPlayer(nowPlaying, musicActions, onOpen = { playerOpen = true })
        }
    }
    val musicBar: @Composable () -> Unit = { topPlaybackBars(Modifier) }
    val playerBar: @Composable () -> Unit = {
        if (!barLooks.miniPlayerOnTop) MiniPlayer(nowPlaying, musicActions, onOpen = { playerOpen = true })
    }
    /** A track tapped: the player's, and the same track again is play and pause. */
    val playTrack: (ChatMessage, String, List<ChatMessage>, Boolean) -> Unit = { message, source, loaded, complete ->
        if (nowPlaying.track?.messageId == message.id) {
            music?.toggle()
        } else {
            music?.play(message, source, loaded, complete)
        }
    }

    // A chat opened from a list: its messages first, then the screen — so the
    // container transform grows a finished conversation out of the row
    // instead of an empty one that fills in mid-flight. A newer choice can
    // replace the pending one until its screen opens.
    val openScope = rememberCoroutineScope()
    var pendingChatOpen by remember(repository) { mutableStateOf<Job?>(null) }
    // A forum opens onto its topics rather than onto one conversation;
    // everything that opens a chat by id goes through this to find out which.
    val chatRoute: (Long) -> Route = { id ->
        if (repository.observeChats().value.firstOrNull { it.id == id }?.isForum == true) Route.Topics(id) else Route.Chat(id)
    }
    // A chat to open at one message — a track's, from the player or the
    // library. Held here until the conversation is up, which takes it and
    // scrolls there (ChatViewModel.onJumpToMessage).
    var pendingJump by remember { mutableStateOf<Pair<Route.Chat, Long>?>(null) }
    val openChatAt: (Long, Long?) -> Unit = { chatId, messageId ->
        pendingJump = messageId?.let { Route.Chat(chatId) to it }
        navController.navigateTo(chatRoute(chatId))
    }
    // Two panes (2.8): on a window this wide — a tablet, an unfolded phone —
    // a chat opened from the list opens beside it rather than over it.
    // Not a phone on its side, which is as wide but too short for a list
    // and a conversation over each other's shoulders.
    val windowSize = LocalWindowInfo.current.containerSize
    val windowWidth = with(LocalDensity.current) { windowSize.width.toDp() }
    val windowHeight = with(LocalDensity.current) { windowSize.height.toDp() }
    val twoPanes = windowWidth >= TWO_PANE_WIDTH_DP.dp &&
        windowHeight >= TWO_PANE_HEIGHT_DP.dp
    var paneChatId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Search rows remain rectangular even when the Chats tab uses circles.
    var returningToChats by rememberSaveable { mutableStateOf(false) }
    val openChat: (Long) -> Unit = { id ->
        pendingChatOpen?.cancel()
        val source = navController.currentBackStackEntry
        val target = chatRoute(id)
        if (target is Route.Topics) {
            navController.navigateTo(target) { launchSingleTop = true }
        } else if (twoPanes && source?.destination?.route == Route.Home.PATTERN) {
            paneChatId = id
        } else if (source?.destination?.route != Route.Chat.PATTERN) {
            pendingChatOpen = openScope.launch {
                repository.warmChat(id)
                coroutineContext.ensureActive()
                if (navController.currentBackStackEntry === source) {
                    navController.navigateTo(target) { launchSingleTop = true }
                }
            }
        }
    }
    var pendingMediaAction by remember { mutableStateOf<Pair<Route.Chat, Pair<com.telegramyou.app.telegram.model.ChatMessage, MediaMessageAction>>?>(null) }
    val openMediaAction: (com.telegramyou.app.telegram.model.ChatMessage, MediaMessageAction) -> Unit = { message, action ->
        val destination = Route.Chat(message.chatId, topicId = message.topicId, threadId = message.threadId, savedTopicId = message.savedTopicId)
        pendingJump = destination to message.id
        pendingMediaAction = if (action == MediaMessageAction.ShowInChat) null else destination to (message to action)
        if (twoPanes && navController.currentDestination?.route == Route.Home.PATTERN &&
            destination.topicId == 0 && destination.threadId == 0L && destination.savedTopicId == 0L) {
            paneChatId = message.chatId
        } else navController.navigateTo(destination) { launchSingleTop = true }
    }
    // The music library, as a screen of its own and as Home's Music tab —
    // the same page either way, with a back arrow only as the screen.
    val libraryPage: @Composable (onBack: (() -> Unit)?, foot: androidx.compose.ui.unit.Dp) -> Unit = { back, foot ->
        val library: com.telegramyou.app.ui.music.MusicLibraryViewModel = viewModel(factory = viewModelFactory)
        val state by library.uiState.collectAsStateWithLifecycle()
        com.telegramyou.app.ui.music.MusicLibraryScreen(
            state = state,
            actions = com.telegramyou.app.ui.music.LibraryActions(
                onPlay = { title, tracks, start, shuffle -> music?.playCollection(title, tracks, start, shuffle) },
                onLineUp = { message, first -> if (first) music?.playNext(message) else music?.addToQueue(message) },
                onOpenChat = { chatId, messageId -> openChatAt(chatId, messageId) },
                onSearch = { navController.navigateTo(Route.MyMusic) },
                onRetry = library::onRetry
            ),
            onBack = back,
            musicBar = musicBar,
            playerBar = if (back != null) playerBar else ({}),
            foot = foot
        )
    }
    /** Home's Music tab: the library without a way back, since it is a tab. */
    val musicTab: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { foot -> libraryPage(null, foot) }

    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(auth.state) {
        // Signed out: the chats' conversation shortcuts carry their names
        // and pictures, so they go with the account (2.1).
        if (auth.state == AuthState.WaitPhoneNumber || auth.state == AuthState.WaitQrScan) {
            com.telegramyou.app.notifications.ConversationShortcuts.clear(appContext)
        }
        when (auth.state) {
            AuthState.Ready -> {
                // Anywhere but the login screen is already inside. This was a
                // list of the routes that count, and it fell behind as screens
                // were added: this effect runs again on every recreation, so
                // turning the phone on chat info, the media grid, the archive
                // or a new-group form threw the person back to the chat list.
                val current = navController.currentDestination?.route
                val alreadyInside = current != null && current != Route.Auth.PATTERN
                if (!alreadyInside) {
                    navController.navigateTo(Route.Home) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            AuthState.WaitPhoneNumber,
            AuthState.WaitCode,
            AuthState.WaitEmailAddress,
            AuthState.WaitEmailCode,
            AuthState.WaitPassword,
            AuthState.WaitQrScan,
            AuthState.Bootstrapping,
            AuthState.Error,
            AuthState.Closed -> {
                if (navController.currentDestination?.route != Route.Auth.PATTERN) {
                    navController.navigateTo(Route.Auth) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }

    // Keyed on the id, so two notifications for the same chat in a row do not
    // navigate twice, and one for a different chat still does. Gated on the
    // auth state because a notification can be tapped before the client has
    // finished signing in, and navigating to a chat from the login screen
    // would strand someone on a conversation they are not authorised to read.
    LaunchedEffect(openChatId, auth.state) {
        val chatId = openChatId ?: return@LaunchedEffect
        if (auth.state != AuthState.Ready) return@LaunchedEffect
        navController.navigateTo(chatRoute(chatId)) {
            // Home underneath, so back from a chat opened out of the shade
            // lands on the chat list rather than leaving the app — except in
            // a bubble, where the chat is the whole of it.
            if (singleChat) popUpTo(0) { inclusive = true } else popUpTo(Route.Home.PATTERN)
        }
        onChatOpened()
    }

    // A share for a chat — its Direct Share target, or one picked below —
    // opens that chat, whose screen then takes the share into its composer.
    LaunchedEffect(share?.chatId, auth.state) {
        val chatId = share?.chatId ?: return@LaunchedEffect
        if (auth.state != AuthState.Ready) return@LaunchedEffect
        navController.navigateTo(chatRoute(chatId)) { popUpTo(Route.Home.PATTERN) }
    }
    // The app itself chosen in the share sheet: which chat, as a forward asks.
    if (share != null && share.chatId == null && auth.state == AuthState.Ready) {
        val shareTargets by repository.observeChats().collectAsStateWithLifecycle()
        com.telegramyou.app.ui.chat.ForwardSheet(
            targets = shareTargets,
            count = 1,
            title = tr("Share to…", "Поделиться в…"),
            onDismiss = onShareHandled,
            onPick = { chat -> onShareTarget(chat.id) }
        )
    }

    LaunchedEffect(openDownloads, auth.state) {
        if (!openDownloads || auth.state != AuthState.Ready) return@LaunchedEffect
        navController.navigateTo(Route.Downloads) { popUpTo(Route.Home.PATTERN) }
        onDownloadsOpened()
    }

    // One layout around the whole graph, so a screen can open out of an
    // element on the one before it — a chat out of its row, a story out of
    // its circle. See containerTransform.
    // Less motion: screens cross-fade in place rather than slide.
    val reduceMotion = LocalReduceMotion.current
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (reduceMotion) fadeIn(spring()) else fadeIn(spring()) + slideIntoContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = spring()
        )
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (reduceMotion) fadeOut(spring()) else fadeOut(spring()) + slideOutOfContainer(
            towards = AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = spring()
        )
    }
    // Files and custom emoji for every screen, not only the conversation,
    // which provides its own: an emoji status on a profile is a custom
    // emoji, drawn as its sticker.
    val fileLoader: suspend (Int) -> String? = remember(repository) {
        { id -> runCatching { repository.downloadFile(id) }.getOrNull() }
    }
    val customEmojiLoader: suspend (Long) -> com.telegramyou.app.telegram.model.StickerContent? = remember(repository) {
        { id ->
            try {
                repository.customEmoji(listOf(id))[id]
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    SharedTransitionLayout {
    CompositionLocalProvider(
        LocalFeedOrigin provides remember { FeedOrigin() },
        LocalSharedTransitionScope provides this,
        LocalFileLoader provides fileLoader,
        LocalCustomEmojiLoader provides customEmojiLoader
    ) {
    // The conversation: a screen of its own on a phone, and on a tablet or
    // an unfolded phone the pane beside the chat list (2.8). Its state
    // holder comes in, from the route's entry or from the pane's own store;
    // [animatedScope] is the route's, for the container transform out of
    // its row, and null in the pane.
    val chatPane: @Composable (
        destination: Route.Chat,
        chatViewModel: ChatViewModel,
        animatedScope: AnimatedVisibilityScope?,
        onBack: () -> Unit
    ) -> Unit = { destination, chatViewModel, animatedScope, onBack ->
        val openedChatId = destination.chatId
        val state by chatViewModel.uiState.collectAsStateWithLifecycle()
        // Opened at a track's message, from the player or the library:
        // taken once, here, and scrolled to and lit as a search hit is.
        LaunchedEffect(destination, pendingJump) {
            val jump = pendingJump?.takeIf { it.first == destination } ?: return@LaunchedEffect
            pendingJump = null
            chatViewModel.onJumpToMessage(jump.second)
        }
        LaunchedEffect(destination, pendingMediaAction, state.messages) {
            val pending = pendingMediaAction?.takeIf { it.first == destination }?.second ?: return@LaunchedEffect
            // A gallery can contain older messages outside the current chat
            // window. The existing jump loads that window before selecting it.
            if (state.messages.none { it.id == pending.first.id }) return@LaunchedEffect
            pendingMediaAction = null
            when (pending.second) {
                MediaMessageAction.Reply -> chatViewModel.onReplyTo(pending.first)
                MediaMessageAction.Forward -> chatViewModel.onForwardOne(pending.first)
                MediaMessageAction.Delete -> chatViewModel.onDeleteRequested(pending.first)
                MediaMessageAction.ShowInChat -> Unit
            }
        }
        // Tells the notification service which chat is being read, so it
        // does not announce a message the person is looking at. Cleared on
        // leaving rather than on the next chat's arrival: between two
        // conversations there is no open chat, and claiming the old one
        // would silence a message that belongs in the shade.
        // From the route, not from the loaded chat: opening a channel
        // makes TDLib catch up on it at once, and until the chat had
        // loaded its catch-up was not counted as the chat being read.
        val openChat = openedChatId.takeIf { it != 0L } ?: state.detail?.chat?.id
        LaunchedEffect(geekSettings.hideBlockedInGroups, state.detail?.chat?.isGroup) {
            chatViewModel.onHideBlocked(geekSettings.hideBlockedInGroups)
        }
        val context = LocalContext.current
        DisposableEffect(openChat) {
            AppVisibility.openChatId = openChat
            // What the shade holds for this chat is being read right now.
            openChat?.let { id ->
                // This account's notification for it, not another's (2.6).
                val account = accounts?.activeId ?: 0
                // Android owns a bubble through this notification. Cancelling
                // it as the chat opens also removes the floating conversation.
                if (!singleChat) {
                    NotificationManagerCompat.from(context)
                        .cancel(PostedNotifications.notificationId(id, account))
                }
                PostedNotifications.clear(id, account)
            }
            onDispose { AppVisibility.openChatId = null }
        }
        // A share for this chat into its composer: the words as the draft,
        // the things as the attachment, to be looked at before they go.
        LaunchedEffect(share, openChat) {
            val incoming = share ?: return@LaunchedEffect
            if (openChat == null || incoming.chatId != openChat) return@LaunchedEffect
            chatViewModel.onShareReceived(incoming.text, com.telegramyou.app.telegram.model.shareDraft(incoming.items))
            onShareHandled()
        }
        // The chat as an Android conversation, marked as used: it rises
        // among the share sheet's targets and keeps its shortcut (2.1).
        val openedPreview = state.detail?.chat
        LaunchedEffect(openedPreview?.id) {
            val preview = openedPreview ?: return@LaunchedEffect
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.telegramyou.app.notifications.ConversationShortcuts.used(context, preview)
            }
        }
        // Read while in front, and again as each newer message lands —
        // but not while the app is behind something else, which is what
        // repeatOnLifecycle(RESUMED) keeps out. See ChatViewModel.onSeen.
        val lifecycleOwner = LocalLifecycleOwner.current
        val newest = state.messages.lastOrNull()?.id
        LaunchedEffect(newest, lifecycleOwner) {
            if (newest == null) return@LaunchedEffect
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                chatViewModel.onSeen()
            }
        }
        CompositionLocalProvider(
            LocalNavAnimatedScope provides animatedScope,
            // Stickers fetch their own files; see StickerView.
            LocalFileLoader provides chatViewModel::loadFile,
            LocalCustomEmojiLoader provides chatViewModel::loadCustomEmoji
        ) {
        // Collected here as well as at the top: the setting is read by
        // the conversation, and a switch flipped in Appearance has to
        // recolour a chat opened after it without a restart.
        val chatAppearance by appearance.settings.collectAsStateWithLifecycle()
        // Dropped onto the conversation (2.8): photos and files dragged
        // from another app in split screen, or a tablet's other window,
        // land in the composer to be looked at before they go — as a
        // share into this chat does.
        val activity = LocalActivity.current
        val dropTarget = remember(chatViewModel) {
            object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    val drag = event.toAndroidDragEvent()
                    val clip = drag.clipData ?: return false
                    val permissions = activity?.requestDragAndDropPermissions(drag)
                    val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                    val text = (0 until clip.itemCount)
                        .mapNotNull { clip.getItemAt(it).text?.toString()?.takeIf { t -> t.isNotBlank() } }
                        .joinToString("\n")
                    val type = drag.clipDescription?.takeIf { it.mimeTypeCount == 1 }?.getMimeType(0)
                    openScope.launch {
                        val dropped = try {
                            com.telegramyou.app.notifications.IncomingShares.fromDrop(context, uris, text, type)
                        } finally {
                            permissions?.release()
                        }
                        dropped?.let {
                            chatViewModel.onShareReceived(it.text, com.telegramyou.app.telegram.model.shareDraft(it.items))
                        }
                    }
                    return true
                }
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        event.toAndroidDragEvent().clipDescription?.let { d ->
                            (0 until d.mimeTypeCount).any { i -> d.getMimeType(i).substringBefore('/') in DROPPABLE }
                        } == true
                    },
                    target = dropTarget
                )
                // Out of its row only as a screen of its own: in the pane
                // beside the list there is no row it grows out of.
                .then(
                    if (animatedScope != null) {
                        Modifier.containerTransform(
                            chatContainerKey(openedChatId),
                            if (chatAppearance.chatFeed && returningToChats) {
                                LocalFeedOrigin.current?.takeIf { it.chatId == openedChatId }?.mask ?: FeedContainerShape
                            } else ChatContainerShape,
                            isScreen = true,
                            isChat = true
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
        ChatColors(chat = state.detail?.chat, enabled = chatAppearance.chatColorsFromAvatar) {
        // Where the chat's photos and videos sit, for the gallery to
        // open out of and close back into; see MediaOrigins.
        CompositionLocalProvider(LocalMediaOrigins provides remember { MediaOrigins() }) {
            // A shared folder's link in a message (2.7) opens here, as the
        // folder's dialog, rather than in the browser.
        val systemUris = LocalUriHandler.current
        val uris = remember(systemUris) {
            object : UriHandler {
                override fun openUri(uri: String) {
                    val slug = folderLinkSlug(uri)
                    if (slug != null) navController.navigateTo(Route.FolderInvite(slug)) else systemUris.openUri(uri)
                }
            }
        }
        CompositionLocalProvider(LocalUriHandler provides uris) {
            ChatScreen(
                    state = state,
                    onBack = onBack,
                    onOpenMedia = {
                        state.detail?.chat?.id?.let {
                            navController.navigateTo(Route.ChatMedia(it))
                        }
                    },
                    onOpenInfo = {
                        state.detail?.chat?.id?.let {
                            navController.navigateTo(Route.ChatInfo(it))
                        }
                    },
                    onDraftChange = chatViewModel::onDraftChange,
                    onOwnActivity = chatViewModel::onOwnActivity,
                    onSendWith = chatViewModel::onSend,
                    onSendAsFiles = chatViewModel::onSendAsFiles,
                    onPhotoEdited = chatViewModel::onPhotoEdited,
                    onAttachmentPicked = chatViewModel::onAttachmentPicked,
                    onAttachmentCleared = chatViewModel::onAttachmentCleared,
                    onAttachmentRemoved = chatViewModel::onAttachmentRemoved,
                    onAttachmentMoved = chatViewModel::onAttachmentMoved,
                    onChannelMuteToggle = chatViewModel::onChannelMuteToggle,
                    onChannelJoin = chatViewModel::onChannelJoin,
                    onReplyTo = chatViewModel::onReplyTo,
                    onEdit = chatViewModel::onEdit,
                    onComposerBannerCancelled = chatViewModel::onComposerBannerCancelled,
                    onSend = chatViewModel::onSend,
                    onLoadOlder = chatViewModel::onLoadOlder,
                    onJumpToMessage = chatViewModel::onJumpToMessage,
                    onExternalReply = { chatId, messageId -> openChatAt(chatId, messageId) },
                    onJumpToDate = chatViewModel::onJumpToDate,
                    onJumpToLatest = chatViewModel::onJumpToLatest,
                    onLoadNewer = chatViewModel::onLoadNewer,
                    onScrollTargetReached = chatViewModel::onScrollTargetReached,
                    onDeleteRequested = chatViewModel::onDeleteRequested,
                    onDeleteDismissed = chatViewModel::onDeleteDismissed,
                    onDeleteConfirmed = chatViewModel::onDeleteConfirmed,
                    onReactionsRequested = chatViewModel::onReactionsRequested,
                    onReactionPickerDismissed = chatViewModel::onReactionPickerDismissed,
                    onReactionToggled = chatViewModel::onReactionToggled,
                    loadReactionSenders = chatViewModel::reactionSenders,
                    onSelectionToggled = chatViewModel::onSelectionToggled,
                    onMessageMenuOpened = chatViewModel::onMessageActionsNeeded,
                    onForwardOne = chatViewModel::onForwardOne,
                    onQuote = chatViewModel::onQuote,
                    onCopyLink = chatViewModel::onCopyLink,
                    onReport = chatViewModel::onReport,
                    onReportAnswer = chatViewModel::onReportAnswer,
                    onReportDismissed = chatViewModel::onReportDismissed,
                    onOpenComments = { message ->
                        chatViewModel.onOpenComments(message) { thread ->
                            navController.navigateTo(Route.Chat(thread.chatId, threadId = thread.threadId))
                        }
                    },
                    onInlineResultPicked = chatViewModel::onInlineResultPicked,
                    onInlineMore = chatViewModel::onInlineMore,
                    onOpenWebApp = chatViewModel::onOpenWebApp,
                    onWebAppClosed = chatViewModel::onWebAppClosed,
                    onMessageExtra = chatViewModel::onMessageExtra,
                    onTranslate = chatViewModel::onTranslate,
                    onTranslationDismissed = chatViewModel::onTranslationDismissed,
                    onContentOpened = { chatViewModel.onContentOpened(it.id) },
                    onSelectionCleared = chatViewModel::onSelectionCleared,
                    onSelectionDeleteRequested = chatViewModel::onSelectionDeleteRequested,
                    onSelectionDeleteDismissed = chatViewModel::onSelectionDeleteDismissed,
                    onSelectionDeleted = chatViewModel::onSelectionDeleted,
                    onSearchOpenChange = chatViewModel::onSearchOpenChange,
                    onSearchQueryChange = chatViewModel::onSearchQueryChange,
                    onAttachmentSheetOpenChange = chatViewModel::onAttachmentSheetOpenChange,
                    onForwardRequested = chatViewModel::onForwardRequested,
                    onForwardDismissed = chatViewModel::onForwardDismissed,
                    // Then off to where they went, as the official client goes
                    // (1.7): the forward is seen arriving, and Back returns here.
                    onForwardTo = { target ->
                        chatViewModel.onForwardTo(target, withoutQuote = geekSettings.forwardWithoutQuote) { to ->
                            navController.navigateTo(chatRoute(to))
                        }
                    },
                    onForwardToContact = { person ->
                        chatViewModel.onForwardToContact(person, withoutQuote = geekSettings.forwardWithoutQuote) { to ->
                            navController.navigateTo(chatRoute(to))
                        }
                    },
                    onTranscribe = chatViewModel::onTranscribe,
                    onOpenSavedTopics = { navController.navigateTo(Route.SavedTopics(openedChatId)) },
                    onSavedTagSelected = chatViewModel::onSavedTagSelected,
                    onRemind = { note, at -> chatViewModel.onRemind(note, at) },
                    onVideoNoteToggled = chatViewModel::onVideoNoteToggled,
                    onNextUnread = chatViewModel::onNextUnread,
                    onSearchStep = chatViewModel::onSearchStep,
                    onSearchMore = chatViewModel::onSearchMore,
                    findSenders = chatViewModel::findSenders,
                    onSenderChange = chatViewModel::onSenderChange,
                    expandRich = chatViewModel::expandRich,
                    onOpenDiscussion = { id -> navController.navigateTo(chatRoute(id)) },
                    onChecklistToggle = chatViewModel::onChecklistToggle,
                    onSendChecklist = chatViewModel::onSendChecklist,
                    onSearchAsList = chatViewModel::onSearchAsList,
                    onSearchHit = chatViewModel::onSearchHit,
                    onVideoNoteEnded = chatViewModel::onVideoNoteEnded,
                    onVoiceSpeed = chatViewModel::onVoiceSpeed,
                    onSavedTagNaming = chatViewModel::onSavedTagNaming,
                    onSavedTagNamed = chatViewModel::onSavedTagNamed,
                    // A track goes to the music player, with this chat's music
                    // as its queue; a voice note plays in the chat.
                    onVoiceToggled = { message ->
                        if (message.audio != null) {
                            playTrack(message, state.detail?.chat?.title.orEmpty(), emptyList(), false)
                        } else {
                            chatViewModel.onVoiceToggled(message)
                        }
                    },
                    music = nowPlaying,
                    onMusicSeek = { music?.seekTo(it) },
                    topPlaybackBars = topPlaybackBars,
                    playerBar = playerBar,
                    onVoiceSeek = chatViewModel::onVoiceSeek,
                    onDocumentOpened = chatViewModel::onDocumentOpened,
                    onDocumentPaused = chatViewModel::onDocumentPaused,
                    onFileOpened = chatViewModel::onFileOpened,
                    onFileRefused = chatViewModel::onFileRefused,
                    onPhotoVisible = chatViewModel::onPhotoVisible,
                    onPhotoOpened = chatViewModel::onPhotoOpened,
                    onPhotoClosed = chatViewModel::onPhotoClosed,
                    onVideoOpened = chatViewModel::onVideoOpened,
                    onVideoClosed = chatViewModel::onVideoClosed,
                    onGalleryPage = chatViewModel::onGalleryPage,
                    onGalleryAction = openMediaAction,
                    onSaveGif = chatViewModel::onSaveGif,
                    onLineUp = { message, first -> if (first) music?.playNext(message) else music?.addToQueue(message) },
                    onContactOpen = { contact -> navController.navigateTo(Route.Person(contact.userId)) },
                    onContactAdd = chatViewModel::onContactAdd,
                    onContactPickerOpen = chatViewModel::onContactPickerOpen,
                    onContactPickerDismiss = chatViewModel::onContactPickerDismiss,
                    onContactPicked = chatViewModel::onContactPicked,
                    onErrorShown = chatViewModel::onErrorShown,
                    onExpressionsOpen = chatViewModel::onExpressionsOpen,
                    onExpressionsClose = chatViewModel::onExpressionsClose,
                    onExpressionTab = chatViewModel::onExpressionTab,
                    onStickerSetSelected = chatViewModel::onStickerSetSelected,
                    onStickerPicked = chatViewModel::onStickerPicked,
                    onStickerSetOpened = chatViewModel::onStickerSetOpened,
                    onStickerSetClosed = chatViewModel::onStickerSetClosed,
                    onStickerSetInstalledChange = { installed -> chatViewModel.onStickerSetInstalledChange(installed) },
                    onStickerSetMoved = chatViewModel::onStickerSetMoved,
                    onStickerSetInstalled = { setId, installed -> chatViewModel.onStickerSetInstalledChange(setId, installed) },
                    onStickerImage = chatViewModel::onStickerImage,
                    onSendLocation = chatViewModel::onSendLocation,
                    onCustomEmojiSetSelected = chatViewModel::onCustomEmojiSetSelected,
                    onCustomEmojiPicked = chatViewModel::onCustomEmojiPicked,
                    onGifQueryChange = chatViewModel::onGifQueryChange,
                    onGifVisible = chatViewModel::onGifVisible,
                    onGifPicked = chatViewModel::onGifPicked,
                    onVote = chatViewModel::onVote,
                    onBotButton = chatViewModel::onBotButton,
                    onReplyKey = chatViewModel::onReplyKey,
                    onBotAnswerShown = chatViewModel::onBotAnswerShown,
                    onPollOpen = chatViewModel::onPollOpen,
                    onPollChange = chatViewModel::onPollChange,
                    onPollSend = chatViewModel::onPollSend,
                    onPollDismiss = chatViewModel::onPollDismiss,
                    onSchedule = { at -> chatViewModel.onSchedule(at) },
                    onScheduledOpen = chatViewModel::onScheduledOpen,
                    onScheduledSendNow = chatViewModel::onScheduledSendNow,
                    onScheduledDelete = chatViewModel::onScheduledDelete,
                    onScheduledDismiss = chatViewModel::onScheduledDismiss,
                    onNoticeShown = chatViewModel::onNoticeShown,
                    onPinToggled = chatViewModel::onPinToggled,
                    onMention = { username ->
                        openScope.launch {
                            val found = repository.chatByUsername(username)
                            if (found != null) openChat(found)
                        }
                    }
                )
        }
        }
        }
        }
        }
    }

    val profilePositions = rememberSaveable(saver = ProfileNavigationState.Saver) { ProfileNavigationState() }

    // A profile and the full media destination have identical download,
    // player and viewer behavior. Only the surrounding app bar differs.
    val mediaPane: @Composable (ChatViewModel, SharedMediaViewModel, SharedMediaKind?, Long?, Boolean, () -> Unit) -> Unit =
        { chatViewModel, mediaViewModel, kind, profileChatId, active, back ->
            val state by chatViewModel.uiState.collectAsStateWithLifecycle()
            val media by mediaViewModel.uiState.collectAsStateWithLifecycle()
            ChatMediaScreen(
                title = state.detail?.chat?.title ?: media.title.ifBlank { tr("Media", "Медиа") },
                state = media,
                onTabShown = mediaViewModel::onTabShown,
                onNearEnd = mediaViewModel::onNearEnd,
                onFileTapped = mediaViewModel::onFileTapped,
                onFilePaused = mediaViewModel::onFilePaused,
                onFileResumed = mediaViewModel::onFileResumed,
                onFileOpened = mediaViewModel::onFileOpened,
                onFileRefused = mediaViewModel::onFileRefused,
                onErrorShown = mediaViewModel::onErrorShown,
                // The chat's own player for now: one voice note or track at
                // a time, the same as in the conversation.
                // A round video message opens in the player; a voice note or
                // a track plays in place.
                onPlayToggled = { message ->
                    val musicTab = media.tab(SharedMediaKind.Music)
                    when {
                        message.contentType == MessageContentType.VideoNote -> chatViewModel.onVideoOpened(message)
                        // The tab's tracks are the queue, as far as they are
                        // loaded; the player pages in the rest itself.
                        message.audio != null -> playTrack(
                            message,
                            state.detail?.chat?.title ?: media.title,
                            musicTab.items,
                            musicTab.isComplete
                        )
                        else -> chatViewModel.onVoiceToggled(message)
                    }
                },
                playingId = nowPlaying.track?.messageId?.takeIf { nowPlaying.isPlaying } ?: state.playingVoiceId,
                loadingId = nowPlaying.track?.messageId?.takeIf { nowPlaying.isLoading } ?: state.loadingVoiceId,
                progress = if (nowPlaying.track != null && nowPlaying.isPlaying) nowPlaying.progress else state.voiceProgress,
                offline = nowPlaying.offline?.takeIf { it.chatId == state.detail?.chat?.id },
                onDownloadAll = { state.detail?.chat?.id?.let { music?.downloadChat(it) } },
                // In a bubble the chat has nothing under it: the arrow folds
                // the bubble, as Back does (2.1).
                onBack = back,
                // One entry point, two kinds of thing behind it: the grid
                // holds photos and videos alike, and which viewer opens is
                // the message's business rather than the tile's.
                onOpen = { message ->
                    if (message.video != null) {
                        chatViewModel.onVideoOpened(message)
                    } else {
                        chatViewModel.onPhotoOpened(message)
                    }
                },
                viewingPhoto = state.viewingPhoto,
                onPhotoClosed = chatViewModel::onPhotoClosed,
                viewingVideo = state.viewingVideo,
                onVideoClosed = chatViewModel::onVideoClosed,
                transfers = state.transfers,
                onGalleryPage = chatViewModel::onGalleryPage,
                onGalleryAction = openMediaAction,
                canReplyToMedia = state.detail?.chat?.canReply != false,
                embeddedKind = kind,
                active = active,
                initialPosition = if (profileChatId != null && kind != null) profilePositions.scroll(profileChatId, kind.ordinal + 1) else 0 to 0,
                onPositionChanged = { position ->
                    if (profileChatId != null && kind != null) profilePositions.scrollTo(profileChatId, kind.ordinal + 1, position)
                }
            )
        }

    NavHost(
        navController = navController,
        startDestination = Route.Auth.PATTERN,
        enterTransition = {
            if (reduceMotion) fadeIn(spring()) else fadeIn(spring()) + slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = spring()
            )
        },
        exitTransition = {
            if (reduceMotion) fadeOut(spring()) else fadeOut(spring()) + slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = spring()
            )
        },
        popEnterTransition = popEnter,
        popExitTransition = popExit,
        // The back gesture, the same as Back. Navigation 2.9 gave it a
        // transition of its own — the page shrinking to 70% while the one
        // under it fades in — which our upgrade to 2.10 in 1.6.10 brought
        // in unasked: a swipe back from Proxy then moved nothing like a tap
        // on its arrow did. A destination cannot set its own here with a
        // string route, so the two that set their own way back — Home under
        // a chat or a story, and the chat and the story themselves, which
        // the container transform carries — are repeated as they are below.
        predictivePopEnterTransition = {
            when {
                targetState.destination.route == Route.Home.PATTERN &&
                    initialState.destination.route == Route.Chat.PATTERN -> fadeIn(tween(ChatCloseMillis))
                targetState.destination.route == Route.Home.PATTERN &&
                    initialState.destination.route == Route.Story.PATTERN -> fadeIn(spring())
                targetState.destination.route in containerRoutes -> fadeIn(spring())
                else -> popEnter()
            }
        },
        predictivePopExitTransition = {
            if (initialState.destination.route in containerRoutes) {
                ExitTransition.KeepUntilTransitionsFinished
            } else {
                popExit()
            }
        }
    ) {
        composable(Route.Auth.PATTERN) {
            val authViewModel: AuthViewModel = viewModel(factory = viewModelFactory)
            val state by authViewModel.uiState.collectAsStateWithLifecycle()
            AuthScreen(
                state = state,
                onPhoneChange = authViewModel::onPhoneChange,
                onCodeChange = authViewModel::onCodeChange,
                onPasswordChange = authViewModel::onPasswordChange,
                onSubmitPhone = authViewModel::submitPhone,
                onSubmitCode = authViewModel::submitCode,
                onSubmitPassword = authViewModel::submitPassword,
                onResendCode = authViewModel::resendCode,
                onChangeNumber = authViewModel::onChangeNumber,
                onQrLogin = authViewModel::onQrLogin,
                onOpenProxy = { navController.navigateTo(Route.Proxy) },
                onChangeNumberCancelled = authViewModel::onChangeNumberCancelled,
                onDefaultRegion = authViewModel::onDefaultRegion,
                onDemoRequested = onDemoRequested,
                onEmailChange = authViewModel::onEmailChange,
                onSubmitEmail = authViewModel::submitEmail,
                onSubmitEmailCode = authViewModel::submitEmailCode,
                onResetEmail = authViewModel::resetEmail,
                onCancelAdding = if (accountList?.canCancelAdding == true) ({ accounts?.cancelAdding() }) else null
            )
        }
        composable(
            Route.Home.PATTERN,
            // Under a chat or a story opening out of this screen, the list
            // fades where it is rather than sliding away: the container is
            // the movement, and a second one beside it would fight it.
            exitTransition = {
                when (targetState.destination.route) {
                    Route.Chat.PATTERN -> fadeOut(tween(ChatOpenMillis))
                    Route.Story.PATTERN -> fadeOut(spring())
                    else -> null
                }
            },
            popEnterTransition = {
                when (initialState.destination.route) {
                    Route.Chat.PATTERN -> fadeIn(tween(ChatCloseMillis))
                    Route.Story.PATTERN -> fadeIn(spring())
                    else -> null
                }
            }
        ) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
            val state by homeViewModel.uiState.collectAsStateWithLifecycle()
            val appearanceSettings by appearance.settings.collectAsStateWithLifecycle()
            // Here rather than at launch: by now there is a chat list on
            // screen, so "let us tell you when these people write" explains
            // itself. See the composable for why it is asked only once.
            RequestNotificationPermission()

            // Saveable, so the tab survives a rotation. Held here rather than
            // in the ViewModel because it is a fact about this composition,
            // not about the account: nothing outside the screen asks which
            // tab is showing.
            var tab by rememberSaveable { mutableStateOf(HomeTab.Chats) }
            androidx.compose.runtime.SideEffect { returningToChats = tab == HomeTab.Chats }
            LaunchedEffect(geekSettings.musicLibrary, geekSettings.telegramNews) {
                if (tab !in HomeTab.visible(geekSettings.musicLibrary, geekSettings.telegramNews)) {
                    tab = HomeTab.Chats
                }
            }
            BackHandler(enabled = tab == HomeTab.News) { tab = HomeTab.Chats }

            val home: @Composable () -> Unit = {
            HomeScreen(
                musicBar = musicBar,
                playerBar = playerBar,
                newsPage = if (geekSettings.telegramNews) {
                    {
                        val news: com.telegramyou.app.ui.news.NewsViewModel = viewModel(factory = viewModelFactory)
                        com.telegramyou.app.ui.news.NewsScreen(news) { openChatAt(it.chatId, it.messageId) }
                    }
                } else null,
                onOpenMyMusic = {
                    navController.navigateTo(if (geekSettings.musicLibrary) Route.Library else Route.MyMusic)
                },
                musicPage = if (geekSettings.musicLibrary) musicTab else null,
                onOpenDownloads = { navController.navigateTo(Route.Downloads) },
                state = state,
                tab = tab,
                onTabSelected = { picked ->
                    tab = picked
                    // Search is active while its tab is: the front page loads
                    // on arrival, and leaving the tab ends the search.
                    homeViewModel.onSearchExpandedChange(picked == HomeTab.Search)
                },
                settings = appearanceSettings,
                onRefresh = homeViewModel::refresh,
                previewMessages = homeViewModel::previewMessages,
                onOpenChat = openChat,
                selectedChatId = paneChatId.takeIf { twoPanes },
                onBirthdayCardDismissed = homeViewModel::onBirthdayCardDismissed,
                // "My story" makes one; every other circle is watched.
                onOpenStory = { story ->
                    navController.navigateTo(if (story.isOwn) Route.NewStory else Route.Story(story.id))
                },
                onSearchExpandedChange = { expanded ->
                    homeViewModel.onSearchExpandedChange(expanded)
                    // Back on an empty search page leaves for the chat list,
                    // and the tab has to move with it.
                    if (!expanded && tab == HomeTab.Search) tab = HomeTab.Chats
                },
                onSearchQueryChange = homeViewModel::onSearchQueryChange,
                searchActions = SearchActions(
                    onMediaNearEnd = homeViewModel::onMediaSearchNearEnd,
                    onMediaRetry = homeViewModel::onMediaSearchRetry,
                    onOpenMessage = { hit ->
                        homeViewModel.onSearchResultOpened(hit.chat.id)
                        val destination = Route.Chat(hit.chat.id,
                            topicId = hit.message.topicId, threadId = hit.message.threadId,
                            savedTopicId = hit.message.savedTopicId)
                        pendingJump = destination to hit.message.id
                        if (twoPanes && destination.topicId == 0 && destination.threadId == 0L &&
                            destination.savedTopicId == 0L && !hit.chat.isForum) {
                            openChat(hit.chat.id)
                        } else {
                            navController.navigateTo(destination)
                        }
                    },
                    onScopeChange = homeViewModel::onSearchScopeChange,
                    onSubmit = homeViewModel::onSearchSubmit,
                    onSearchPosts = homeViewModel::onSearchPosts,
                    onResultOpened = homeViewModel::onSearchResultOpened,
                    onRecentQueryPicked = homeViewModel::onRecentQueryPicked,
                    onRecentQueriesCleared = homeViewModel::onRecentQueriesCleared,
                    onRecentChatRemoved = homeViewModel::onRecentChatRemoved,
                    onRecentChatsCleared = homeViewModel::onRecentChatsCleared,
                    // What was found is the queue, and goes on with more of
                    // the same search as it is reached.
                    onPlayTrack = { message ->
                        val found = state.search
                        if (nowPlaying.track?.messageId == message.id) {
                            music?.toggle()
                        } else {
                            music?.playEverywhere(
                                message,
                                found.music.orEmpty(),
                                found.musicCursor,
                                query = found.query,
                                title = tr("Music: ${found.query}", "Музыка: ${found.query}")
                            )
                        }
                    }
                ),
                onMutedChange = homeViewModel::onMutedChange,
                onPinnedChange = homeViewModel::onPinnedChange,
                onMarkRead = homeViewModel::onMarkRead,
                onArchivedChange = homeViewModel::onArchivedChange,
                onClearHistory = homeViewModel::onClearHistory,
                onDeleteChat = homeViewModel::onDeleteChat,
                onOpenArchive = { navController.navigateTo(Route.Archive) },
                onFolderSelected = homeViewModel::onFolderSelected,
                onThemeChange = appearance::setTheme,
                onProfileDraftChange = homeViewModel::onProfileDraftChange,
                onProfileSave = homeViewModel::saveProfile,
                onProfileErrorShown = homeViewModel::onProfileErrorShown,
                onProfilePhotoPicked = homeViewModel::onProfilePhotoPicked,
                profileLooks = homeViewModel.profileLooks,
                onComposeOpen = homeViewModel::onComposeOpen,
                onNewGroup = { navController.navigateTo(Route.NewGroup) },
                onNewChannel = { navController.navigateTo(Route.NewChannel) },
                onJoinLink = { navController.navigateTo(Route.JoinLink) },
                onComposeDismiss = homeViewModel::onComposeDismiss,
                onContactPicked = homeViewModel::onContactPicked,
                onComposeNavigated = homeViewModel::onComposeNavigated,
                onLogout = homeViewModel::logout,
                accounts = accountList,
                onSwitchAccount = { id -> accounts?.switchTo(id) },
                onAddAccount = { accounts?.add() },
                onErrorShown = homeViewModel::onErrorShown,
                onListEndReached = homeViewModel::onListEndReached,
                onOpenProxy = { navController.navigateTo(Route.Proxy) },
                onOpenSavedMessages = homeViewModel::onOpenSavedMessages,
                onOpenContacts = { navController.navigateTo(Route.Contacts) },
                onOpenAppearance = { navController.navigateTo(Route.Appearance) },
                onOpenFolders = { navController.navigateTo(Route.Folders) },
                onOpenDevices = { navController.navigateTo(Route.Devices) },
                onOpenStorage = { navController.navigateTo(Route.Storage) },
                onOpenNotifications = { navController.navigateTo(Route.NotificationSettings) },
                onOpenPrivacy = { navController.navigateTo(Route.Privacy) },
                onOpenGeeks = { navController.navigateTo(Route.Geeks) },
                onOpenGhostMode = { navController.navigateTo(Route.GhostMode) },
                onOpenUpdates = { navController.navigateTo(Route.Updates) }
            )
            }
            CompositionLocalProvider(LocalNavAnimatedScope provides this@composable) {
                if (twoPanes) {
                    // The list and the chat side by side, as Material's
                    // list-detail layout has them: the list a fixed share
                    // of the width, the conversation the rest. Back closes
                    // the chat before it leaves the app.
                    val pane = paneChatId
                    BackHandler(enabled = pane != null) { paneChatId = null }
                    Row(Modifier.fillMaxSize()) {
                        val fullList = windowWidth >= FULL_LIST_WIDTH_DP.dp
                        when {
                            // Wide: the whole list, Material's 360dp and the rail.
                            fullList -> {
                                val listWidth = maxOf(LIST_PANE_DP.dp, windowWidth * 0.4f)
                                Box(Modifier.width(listWidth).fillMaxHeight()) { home() }
                            }
                            // Narrower, nothing open: the list has the window.
                            pane == null -> Box(Modifier.weight(1f).fillMaxHeight()) { home() }
                            // Narrower, a chat open: the list folds to pictures,
                            // with the rail kept beside them as icons alone —
                            // the way back to Search, Settings and Profile,
                            // which close the chat to open there.
                            else -> {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    HomeTab.visible(geekSettings.musicLibrary, geekSettings.telegramNews)
                                        .forEach { entry ->
                                            val chosen = entry == HomeTab.Chats
                                            NavigationRailItem(
                                                selected = chosen,
                                                onClick = {
                                                    if (!chosen) {
                                                        paneChatId = null
                                                        tab = entry
                                                        homeViewModel.onSearchExpandedChange(entry == HomeTab.Search)
                                                    }
                                                },
                                                icon = {
                                                    Icon(
                                                        if (chosen) entry.selectedIcon else entry.icon,
                                                        contentDescription = entry.label
                                                    )
                                                }
                                            )
                                        }
                                }
                                ChatAvatarColumn(
                                    chats = state.chats,
                                    selected = pane,
                                    onOpen = { id -> openChat(id) }
                                )
                            }
                        }
                        if (fullList || pane != null) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                if (pane == null) {
                                    NoChatPane()
                                } else {
                                    key(pane) {
                                        ChatPaneStore(pane) {
                                            val paneViewModel: ChatViewModel = viewModel(factory = viewModelFactory)
                                            chatPane(Route.Chat(pane), paneViewModel, null) { paneChatId = null }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Folded with a chat in the pane: it comes along, as a
                    // screen of its own.
                    LaunchedEffect(Unit) {
                        paneChatId?.let { id ->
                            paneChatId = null
                            navController.navigateTo(Route.Chat(id))
                        }
                    }
                    home()
                }
            }
        }
        composable(Route.Proxy.PATTERN) {
            val proxyViewModel: ProxyViewModel = viewModel(factory = viewModelFactory)
            val state by proxyViewModel.uiState.collectAsStateWithLifecycle()
            ProxyScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onUseProxyChange = proxyViewModel::onUseProxyChange,
                onSelect = proxyViewModel::onSelect,
                onRemove = proxyViewModel::onRemove,
                onAddOpen = proxyViewModel::onAddOpen,
                onAddDismiss = proxyViewModel::onAddDismiss,
                onDraftChange = proxyViewModel::onDraftChange,
                onLinkPasted = proxyViewModel::onLinkPasted,
                onSave = proxyViewModel::onSave,
                onErrorShown = proxyViewModel::onErrorShown
            )
        }
        // Group and channel share a screen and a state holder; only what the
        // form asks for differs. Each gets its own back-stack entry, so its
        // own holder — a name typed into one does not appear in the other.
        listOf(
            Route.NewGroup.PATTERN to NewChatKind.Group,
            Route.NewChannel.PATTERN to NewChatKind.Channel
        ).forEach { (pattern, kind) ->
            composable(pattern) {
                val newChatViewModel: NewChatViewModel = viewModel(factory = viewModelFactory)
                val state by newChatViewModel.uiState.collectAsStateWithLifecycle()
                // Into the new chat, replacing this form on the back stack:
                // Back from the conversation should land on the list, not on
                // a form for a group that already exists.
                LaunchedEffect(state.openChatId) {
                    state.openChatId?.let { id ->
                        newChatViewModel.onNavigated()
                        navController.popBackStack()
                        navController.navigateTo(Route.Chat(id))
                    }
                }
                NewChatScreen(
                    kind = kind,
                    state = state,
                    onBack = { navController.popBackStack() },
                    onTitleChange = newChatViewModel::onTitleChange,
                    onDescriptionChange = newChatViewModel::onDescriptionChange,
                    onMemberToggled = newChatViewModel::onMemberToggled,
                    onCreate = { newChatViewModel.create(kind) },
                    onErrorShown = newChatViewModel::onErrorShown
                )
            }
        }
        composable(Route.JoinLink.PATTERN) {
            val newChatViewModel: NewChatViewModel = viewModel(factory = viewModelFactory)
            val state by newChatViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(state.openChatId) {
                state.openChatId?.let { id ->
                    newChatViewModel.onNavigated()
                    navController.popBackStack()
                    navController.navigateTo(Route.Chat(id))
                }
            }
            JoinLinkScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onLinkChange = newChatViewModel::onLinkChange,
                onJoin = newChatViewModel::join,
                onErrorShown = newChatViewModel::onErrorShown
            )
        }
        composable(Route.Archive.PATTERN) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
            val state by homeViewModel.uiState.collectAsStateWithLifecycle()
            ArchiveScreen(
                chats = state.archivedChats,
                onBack = { navController.popBackStack() },
                onOpenChat = openChat,
                onMutedChange = homeViewModel::onMutedChange,
                onUnarchive = { id -> homeViewModel.onArchivedChange(id, archived = false) },
                onMarkRead = homeViewModel::onMarkRead,
                errorMessage = state.errorMessage,
                onErrorShown = homeViewModel::onErrorShown
            )
        }

        composable(Route.Settings.PATTERN) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
            val home by homeViewModel.uiState.collectAsStateWithLifecycle()
            // Collected here rather than passed down as a value: the switch
            // has to redraw the screen it is on, not only the theme around it.
            val settings by appearance.settings.collectAsStateWithLifecycle()
            SettingsScreen(
                settings = settings,
                me = home.me,
                onBack = { navController.popBackStack() },
                onLogout = {
                    // The auth redirect above takes it from here: logging out
                    // moves the client's state, and the graph follows state
                    // rather than being navigated by hand.
                    homeViewModel.logout()
                },
                onOpenDevices = { navController.navigateTo(Route.Devices) },
                onOpenStorage = { navController.navigateTo(Route.Storage) },
                onOpenNotifications = { navController.navigateTo(Route.NotificationSettings) },
                onOpenPrivacy = { navController.navigateTo(Route.Privacy) },
                onOpenGeeks = { navController.navigateTo(Route.Geeks) },
                onOpenGhostMode = { navController.navigateTo(Route.GhostMode) },
                onOpenProxy = { navController.navigateTo(Route.Proxy) },
                onOpenUpdates = { navController.navigateTo(Route.Updates) },
                onOpenAppearance = { navController.navigateTo(Route.Appearance) },
                onOpenFolders = { navController.navigateTo(Route.Folders) }
            )
        }
        composable(Route.Appearance.PATTERN) {
            // Collected here so the screen redraws with each change — the
            // theme around it redraws from MainActivity's own collection.
            val settings by appearance.settings.collectAsStateWithLifecycle()
            AppearanceScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                actions = AppearanceActions(
                    onThemeChange = appearance::setTheme,
                    onDynamicColorChange = appearance::setDynamicColor,
                    onAccentChange = appearance::setAccent,
                    onPureBlackChange = appearance::setPureBlack,
                    onChatColorsFromAvatarChange = appearance::setChatColorsFromAvatar,
                    onShapedAvatarsChange = appearance::setShapedAvatars,
                    onTextScaleChange = appearance::setTextScale,
                    onTelegramBackgroundsChange = appearance::setTelegramBackgrounds,
                    onChatWallpaperChange = appearance::setChatWallpaper,
                    onOutgoingToneChange = appearance::setOutgoingTone,
                    onBubbleCornersChange = appearance::setBubbleCorners,
                    onMessageTextScaleChange = appearance::setMessageTextScale,
                    onChatFeedChange = appearance::setChatFeed,
                    onTwoLinePreviewsChange = appearance::setTwoLinePreviews,
                    onComposerCapsuleChange = appearance::setComposerCapsule,
                    onMaterialGlassChange = appearance::setMaterialGlass,
                    onReduceMotionChange = appearance::setReduceMotion,
                    onCoverMovesChange = appearance::setCoverMoves,
                    onMiniPlayerOnTopChange = appearance::setMiniPlayerOnTop,
                    onFindCoversChange = appearance::setFindCovers
                )
            )
        }
        composable(Route.Updates.PATTERN) {
            AppUpdateScreen(onBack = { navController.popBackStack() })
        }
        composable(Route.GhostMode.PATTERN) {
            val store = geeks ?: return@composable
            val settings by store.settings.collectAsStateWithLifecycle()
            com.telegramyou.app.ui.settings.GhostModeScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onChange = store::update
            )
        }
        composable(Route.Geeks.PATTERN) {
            val store = geeks ?: return@composable
            val settings by store.settings.collectAsStateWithLifecycle()
            GeeksScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onChange = store::update
            )
        }
        composable(Route.Devices.PATTERN) {
            val devicesViewModel: DevicesViewModel = viewModel(factory = viewModelFactory)
            val state by devicesViewModel.uiState.collectAsStateWithLifecycle()
            DevicesScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSessionSelected = devicesViewModel::onSessionSelected,
                onTerminateAllRequested = devicesViewModel::onTerminateAllRequested,
                onDismiss = devicesViewModel::onDismiss,
                onTerminateConfirmed = devicesViewModel::onTerminateConfirmed,
                onTerminateAllConfirmed = devicesViewModel::onTerminateAllConfirmed,
                onMessageShown = devicesViewModel::onMessageShown
            )
        }
        composable(Route.Privacy.PATTERN) {
            val privacyViewModel: PrivacyViewModel = viewModel(factory = viewModelFactory)
            val state by privacyViewModel.uiState.collectAsStateWithLifecycle()
            PrivacyScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onEdit = privacyViewModel::onEdit,
                onDismiss = privacyViewModel::onDismiss,
                onAudienceChosen = privacyViewModel::onAudienceChosen,
                onMessageShown = privacyViewModel::onMessageShown,
                onOpenBlocked = { navController.navigateTo(Route.Blocked) },
                onOpenAppLock = { navController.navigateTo(Route.AppLock) },
                appLockSummary = appLock?.settings?.collectAsStateWithLifecycle()?.value?.let { lock ->
                    if (lock.enabled) tr("On · ${lock.autoLock.label.replaceFirstChar(Char::lowercase)}", "Вкл. · ${lock.autoLock.label.replaceFirstChar(Char::lowercase)}") else tr("Off", "Выкл.")
                } ?: tr("Off", "Выкл.")
            )
        }
        composable(Route.NewStory.PATTERN) {
            val newStoryViewModel: NewStoryViewModel = viewModel(factory = viewModelFactory)
            val state by newStoryViewModel.uiState.collectAsStateWithLifecycle()
            NewStoryScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onPicked = newStoryViewModel::onPicked,
                onCaptionChange = newStoryViewModel::onCaptionChange,
                onAudienceChange = newStoryViewModel::onAudienceChange,
                onPost = newStoryViewModel::onPost,
                onErrorShown = newStoryViewModel::onErrorShown,
                onPosted = { navController.popBackStack() }
            )
        }
        composable(Route.AppLock.PATTERN) {
            val store = appLock ?: return@composable
            val settings by store.settings.collectAsStateWithLifecycle()
            AppLockSettingsScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onPinSet = store::setPin,
                onDisable = store::disable,
                onBiometricChange = store::setBiometric,
                onAutoLockChange = store::setAutoLock,
                onHideInRecentsChange = store::setHideInRecents,
                tryPin = store::tryUnlock
            )
        }
        composable(Route.Blocked.PATTERN) {
            val blockedViewModel: BlockedViewModel = viewModel(factory = viewModelFactory)
            val state by blockedViewModel.uiState.collectAsStateWithLifecycle()
            // On every visit: see BlockedViewModel.refresh.
            LaunchedEffect(Unit) { blockedViewModel.refresh() }
            BlockedScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onUnblock = blockedViewModel::onUnblock,
                onOpenPerson = { navController.navigateTo(Route.Person(it)) },
                onMessageShown = blockedViewModel::onMessageShown
            )
        }
        composable(Route.Folders.PATTERN) {
            val foldersViewModel: FoldersViewModel = viewModel(factory = viewModelFactory)
            val state by foldersViewModel.uiState.collectAsStateWithLifecycle()
            FoldersScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpenFolder = { navController.navigateTo(Route.FolderEdit(it)) },
                onNewFolder = { navController.navigateTo(Route.FolderEdit(Route.FolderEdit.NEW)) },
                onMove = foldersViewModel::onMove,
                onDeleteRequested = foldersViewModel::onDeleteRequested,
                onDeleteDismissed = foldersViewModel::onDeleteDismissed,
                onDeleteConfirmed = foldersViewModel::onDeleteConfirmed,
                onMessageShown = foldersViewModel::onMessageShown,
                onShare = foldersViewModel::onShare,
                onShared = foldersViewModel::onShared,
                onOpenLink = { slug -> navController.navigateTo(Route.FolderInvite(slug)) }
            )
        }
        composable(
            route = Route.FolderEdit.PATTERN,
            arguments = Route.FolderEdit.arguments
        ) {
            val editViewModel: FolderEditViewModel = viewModel(factory = viewModelFactory)
            val state by editViewModel.uiState.collectAsStateWithLifecycle()
            FolderEditScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onNameChange = editViewModel::onNameChange,
                onRulesChange = editViewModel::onRulesChange,
                onPickerOpen = editViewModel::onPickerOpen,
                onPickerDismiss = editViewModel::onPickerDismiss,
                onChatToggled = editViewModel::onChatToggled,
                onSave = editViewModel::onSave,
                onDeleteRequested = editViewModel::onDeleteRequested,
                onDeleteDismissed = editViewModel::onDeleteDismissed,
                onDeleteConfirmed = editViewModel::onDeleteConfirmed,
                onMessageShown = editViewModel::onMessageShown
            )
        }
        composable(Route.Contacts.PATTERN) {
            val contactsViewModel: ContactsViewModel = viewModel(factory = viewModelFactory)
            val state by contactsViewModel.uiState.collectAsStateWithLifecycle()
            ContactsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onContactClick = contactsViewModel::onContactClick,
                onAddRequested = contactsViewModel::onAddRequested,
                onDraftChange = contactsViewModel::onDraftChange,
                onAddDismissed = contactsViewModel::onAddDismissed,
                onAddConfirmed = contactsViewModel::onAddConfirmed,
                onOpenChat = { navController.navigateTo(chatRoute(it)) },
                onChatOpened = contactsViewModel::onChatOpened,
                onMessageShown = contactsViewModel::onMessageShown
            )
        }
        composable(
            route = Route.Person.PATTERN,
            arguments = Route.Person.arguments
        ) {
            val personViewModel: PersonViewModel = viewModel(factory = viewModelFactory)
            val state by personViewModel.uiState.collectAsStateWithLifecycle()
            var avatarViewerOpen by rememberSaveable { mutableStateOf(false) }
            state.profile.let { profile ->
                if (avatarViewerOpen && profile != null) {
                    com.telegramyou.app.ui.people.ProfilePhotosViewer(profile.user, repository) { avatarViewerOpen = false }
                }
            }
            PersonScreen(
                onOpenProfilePhotos = { avatarViewerOpen = true },
                state = state,
                onBack = { navController.popBackStack() },
                onBlockedChange = personViewModel::onBlockedChange,
                onSendMessage = personViewModel::onSendMessage,
                onOpenChat = { navController.navigateTo(chatRoute(it)) },
                onChatOpened = personViewModel::onChatOpened,
                onMessageShown = personViewModel::onMessageShown,
                onOpenCommonGroups = { navController.navigateTo(Route.CommonGroups(it)) }
            )
        }
        composable(Route.CommonGroups.PATTERN, arguments = Route.CommonGroups.arguments) {
            val groups: com.telegramyou.app.ui.people.CommonGroupsViewModel = viewModel(factory = viewModelFactory)
            val state by groups.uiState.collectAsStateWithLifecycle()
            com.telegramyou.app.ui.people.CommonGroupsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigateTo(chatRoute(it)) },
                onNearEnd = groups::onNearEnd,
                onRetry = groups::onRetry
            )
        }
        composable(Route.NotificationSettings.PATTERN) {
            val notifications: com.telegramyou.app.ui.settings.NotificationsViewModel = viewModel(factory = viewModelFactory)
            val settings by notifications.settings.collectAsStateWithLifecycle()
            com.telegramyou.app.ui.settings.NotificationsScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onChange = notifications::onChange
            )
        }
        composable(Route.Storage.PATTERN) {
            val storageViewModel: StorageViewModel = viewModel(factory = viewModelFactory)
            val state by storageViewModel.uiState.collectAsStateWithLifecycle()
            StorageScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onKindToggle = storageViewModel::onKindToggle,
                onClearRequested = storageViewModel::onClearRequested,
                onDismiss = storageViewModel::onDismiss,
                onClearConfirmed = storageViewModel::onClearConfirmed,
                onMessageShown = storageViewModel::onMessageShown,
                onOpenDownloads = { navController.navigateTo(Route.Downloads) }
            )
        }
        composable(Route.Downloads.PATTERN) {
            val downloads: com.telegramyou.app.ui.downloads.DownloadsViewModel = viewModel(factory = viewModelFactory)
            val state by downloads.uiState.collectAsStateWithLifecycle()
            com.telegramyou.app.ui.downloads.DownloadsScreen(
                viewModel = downloads,
                state = state,
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId -> navController.navigateTo(chatRoute(chatId)) },
                musicBar = musicBar,
                playerBar = playerBar
            )
        }
        composable(Route.MyMusic.PATTERN) {
            val myMusic: MyMusicViewModel = viewModel(factory = viewModelFactory)
            val state by myMusic.uiState.collectAsStateWithLifecycle()
            MyMusicScreen(
                state = state,
                nowPlaying = nowPlaying,
                onBack = { navController.popBackStack() },
                onQuery = myMusic::onQuery,
                onNearEnd = myMusic::onNearEnd,
                onRetry = myMusic::onRetry,
                // Every chat's tracks as the queue, from the one tapped.
                onPlay = { message ->
                    if (nowPlaying.track?.messageId == message.id) {
                        music?.toggle()
                    } else {
                        music?.playEverywhere(message, state.tracks, state.cursor, query = state.query)
                    }
                },
                onLineUp = { message, first -> if (first) music?.playNext(message) else music?.addToQueue(message) },
                onOpenLibrary = if (geekSettings.musicLibrary) {
                    { navController.navigateTo(Route.Library) }
                } else {
                    null
                },
                musicBar = musicBar,
                playerBar = playerBar
            )
        }
        composable(Route.Library.PATTERN) {
            libraryPage({ navController.popBackStack() }, androidx.compose.ui.unit.Dp(0f))
        }

        composable(
            route = Route.ChatMedia.PATTERN,
            arguments = Route.ChatMedia.arguments
        ) {
            val chatViewModel: ChatViewModel = viewModel(factory = viewModelFactory)
            val mediaViewModel: SharedMediaViewModel = viewModel(factory = viewModelFactory)
            mediaPane(chatViewModel, mediaViewModel, null, null, true) {
                if (!navController.popBackStack()) navController.context.findActivity()?.finish()
            }
        }

        composable(route = Route.GroupPermissions.PATTERN, arguments = Route.GroupPermissions.arguments) {
            val groupViewModel: GroupViewModel = viewModel(factory = viewModelFactory)
            val state by groupViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { groupViewModel.loadManagement() }
            GroupPermissionsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onChange = groupViewModel::onPermissionChange,
                onErrorShown = groupViewModel::onErrorShown
            )
        }

        composable(route = Route.InviteLinks.PATTERN, arguments = Route.InviteLinks.arguments) {
            val groupViewModel: GroupViewModel = viewModel(factory = viewModelFactory)
            val state by groupViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { groupViewModel.loadLinks() }
            InviteLinksScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onCreate = groupViewModel::onCreateLink,
                onRevoke = groupViewModel::onRevokeLink,
                onNoticeShown = groupViewModel::onNoticeShown,
                onErrorShown = groupViewModel::onErrorShown
            )
        }

        composable(route = Route.JoinRequests.PATTERN, arguments = Route.JoinRequests.arguments) {
            val groupViewModel: GroupViewModel = viewModel(factory = viewModelFactory)
            val state by groupViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { groupViewModel.loadJoinRequests() }
            JoinRequestsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onAnswer = groupViewModel::onJoinRequest,
                onPersonClick = { navController.navigateTo(Route.Person(it)) },
                onNoticeShown = groupViewModel::onNoticeShown,
                onErrorShown = groupViewModel::onErrorShown
            )
        }

        dialog(route = Route.FolderInvite.PATTERN, arguments = Route.FolderInvite.arguments) {
            val invite: com.telegramyou.app.ui.folders.FolderInviteViewModel = viewModel(factory = viewModelFactory)
            val state by invite.uiState.collectAsStateWithLifecycle()
            com.telegramyou.app.ui.folders.FolderInviteDialog(
                state = state,
                onToggle = invite::onToggle,
                onAdd = invite::onAdd,
                onDismiss = { navController.popBackStack() },
                onAdded = { navController.popBackStack() }
            )
        }

        composable(route = Route.SavedTopics.PATTERN, arguments = Route.SavedTopics.arguments) {
            val saved: com.telegramyou.app.ui.saved.SavedTopicsViewModel = viewModel(factory = viewModelFactory)
            val state by saved.uiState.collectAsStateWithLifecycle()
            // On every return too: a topic read in has a new last line.
            LaunchedEffect(Unit) { saved.load() }
            com.telegramyou.app.ui.saved.SavedTopicsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpen = { topic -> navController.navigateTo(Route.Chat(saved.chatId, savedTopicId = topic.id)) }
            )
        }

        composable(route = Route.Topics.PATTERN, arguments = Route.Topics.arguments) { entry ->
            val chatId = entry.arguments?.getLong(Route.Chat.ARG_CHAT_ID) ?: 0L
            val groupViewModel: GroupViewModel = viewModel(factory = viewModelFactory)
            val state by groupViewModel.uiState.collectAsStateWithLifecycle()
            // On every return too: a topic read or written in has a new
            // last line and count.
            LaunchedEffect(Unit) { groupViewModel.loadTopics() }
            TopicsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpenTopic = { topic -> navController.navigateTo(Route.Chat(chatId, topic.id)) },
                onOpenInfo = { navController.navigateTo(Route.ChatInfo(chatId)) },
                onCreateTopic = groupViewModel::onCreateTopic,
                onTopicAction = groupViewModel::onTopicAction,
                onTopicRenamed = groupViewModel::onTopicRenamed,
                onTopicDeleteConfirmed = groupViewModel::onTopicDeleteConfirmed,
                onTopicDialogDismissed = groupViewModel::onTopicDialogDismissed,
                onNoticeShown = groupViewModel::onNoticeShown,
                onErrorShown = groupViewModel::onErrorShown
            )
        }

        composable(
            route = Route.ChatInfo.PATTERN,
            arguments = Route.ChatInfo.arguments
        ) { profileEntry ->
            val chatViewModel: ChatViewModel = viewModel(factory = viewModelFactory)
            val state by chatViewModel.uiState.collectAsStateWithLifecycle()
            // On every visit: an invite link can be revoked, and a member can
            // join, while this screen is closed.
            LaunchedEffect(Unit) {
                chatViewModel.loadInviteLink()
                chatViewModel.loadPerson()
            }
            // Out of the conversation as well as out of this screen — the
            // chat behind it is one this account is no longer in. Popping to
            // the list rather than back one step, which would land there.
            LaunchedEffect(state.hasLeft) {
                if (state.hasLeft) {
                    chatViewModel.onLeaveNavigated()
                    navController.popBackStack(Route.Home.PATTERN, inclusive = false)
                }
            }
            val groupViewModel: GroupViewModel = viewModel(factory = viewModelFactory)
            val group by groupViewModel.uiState.collectAsStateWithLifecycle()
            val isGroup = state.detail?.chat?.isGroup == true
            val translatedChats by com.telegramyou.app.settings.AutoTranslate.chats.collectAsStateWithLifecycle()
            // Again on every visit, like the link: an admin screen behind
            // this one may have changed who is what.
            LaunchedEffect(isGroup) {
                if (isGroup) {
                    groupViewModel.loadManagement()
                    groupViewModel.loadJoinRequests()
                }
            }
            val mediaViewModel: SharedMediaViewModel = viewModel(factory = viewModelFactory)
            val profileChatId = profileEntry.arguments?.getLong(Route.Chat.ARG_CHAT_ID) ?: 0L
            var avatarViewerOpen by rememberSaveable { mutableStateOf(false) }
            if (avatarViewerOpen) {
                val chat = state.detail?.chat
                val profile = state.person
                if (chat?.isGroup == true) {
                    com.telegramyou.app.ui.people.GroupPhotoViewer(chat, repository) { avatarViewerOpen = false }
                } else if (profile != null) {
                    com.telegramyou.app.ui.people.ProfilePhotosViewer(profile.user, repository) { avatarViewerOpen = false }
                }
            }
            ChatInfoScreen(
                onOpenProfilePhotos = { avatarViewerOpen = true },
                onOpenGroupPhoto = { avatarViewerOpen = true },
                onOpenCommonGroups = { navController.navigateTo(Route.CommonGroups(it)) },
                initialPage = profilePositions.page(profileChatId),
                commonGroupsContent = { userId, active ->
                    val groupsFactory = remember(repository, userId) {
                        com.telegramyou.app.ui.people.commonGroupsViewModelFactory(repository, userId)
                    }
                    val groups: com.telegramyou.app.ui.people.CommonGroupsViewModel = viewModel(
                        key = "profile-common-groups:$userId", factory = groupsFactory
                    )
                    val commonGroups by groups.uiState.collectAsStateWithLifecycle()
                    val page = SharedMediaKind.entries.size + 1
                    com.telegramyou.app.ui.people.CommonGroupsContent(
                        state = commonGroups,
                        onOpenChat = { navController.navigateTo(chatRoute(it)) },
                        onNearEnd = groups::onNearEnd,
                        onRetry = groups::onRetry,
                        active = active,
                        initialPosition = profilePositions.scroll(profileChatId, page),
                        onPositionChanged = { profilePositions.scrollTo(profileChatId, page, it) }
                    )
                },
                onPageChanged = { profilePositions.select(profileChatId, it) },
                initialInfoPosition = profilePositions.scroll(profileChatId, 0),
                onInfoPositionChanged = { profilePositions.scrollTo(profileChatId, 0, it) },
                mediaContent = { kind, active ->
                    mediaPane(chatViewModel, mediaViewModel, kind, profileChatId, active) { navController.popBackStack() }
                },
                report = state.report,
                onReport = chatViewModel::onReportChat,
                onReportAnswer = { option, text -> chatViewModel.onReportAnswer(option, text) },
                onReportDismissed = chatViewModel::onReportDismissed,
                onAdminSaved = groupViewModel::onAdminSaved,
                onAdminEditDismissed = groupViewModel::onAdminEditDismissed,
                onMemberQuery = groupViewModel::onMemberQuery,
                onOpenJoinRequests = {
                    state.detail?.chat?.id?.let { navController.navigateTo(Route.JoinRequests(it)) }
                },
                group = if (isGroup) group else null,
                selfId = groupViewModel.selfId,
                onMemberAction = groupViewModel::onMemberAction,
                onRemoveConfirmed = groupViewModel::onRemoveConfirmed,
                onRemoveDismissed = groupViewModel::onRemoveDismissed,
                onOpenPermissions = {
                    state.detail?.chat?.id?.let { navController.navigateTo(Route.GroupPermissions(it)) }
                },
                onOpenInviteLinks = {
                    state.detail?.chat?.id?.let { navController.navigateTo(Route.InviteLinks(it)) }
                },
                onOpenTopics = {
                    state.detail?.chat?.id?.let { navController.navigateTo(Route.Topics(it)) }
                },
                onGroupNoticeShown = groupViewModel::onNoticeShown,
                onGroupErrorShown = groupViewModel::onErrorShown,
                autoTranslate = state.detail?.chat?.id?.let { it in translatedChats } == true,
                onAutoTranslateChange = { on ->
                    state.detail?.chat?.id?.let { com.telegramyou.app.settings.AutoTranslate.set(it, on) }
                },
                detail = state.detail,
                inviteLink = state.inviteLink,
                confirmingLeave = state.confirmingLeave,
                onBack = { navController.popBackStack() },
                onLeaveRequested = chatViewModel::onLeaveRequested,
                onLeaveDismissed = chatViewModel::onLeaveDismissed,
                onLeaveConfirmed = chatViewModel::onLeaveConfirmed,
                onNotificationsChange = chatViewModel::onNotificationsChange,
                person = state.person,
                onBlockedChange = chatViewModel::onBlockedChange,
                onOpenMedia = {
                    state.detail?.chat?.id?.let { navController.navigateTo(Route.ChatMedia(it)) }
                },
                onMemberClick = { navController.navigateTo(Route.Person(it)) },
                onRenewInviteLink = chatViewModel::onRenewInviteLink,
                onDeleteAllMine = chatViewModel::onDeleteAllMine,
                errorMessage = state.errorMessage,
                onErrorShown = chatViewModel::onErrorShown,
                notice = state.notice,
                onNoticeShown = chatViewModel::onNoticeShown
            )
        }

        composable(
            route = Route.Chat.PATTERN,
            arguments = Route.Chat.chatArguments,
            // The row it opened out of does the moving; see containerTransform.
            enterTransition = { fadeIn(tween(ChatOpenMillis)) },
            // Kept on screen until the container transform has shrunk back
            // into its row. A fade here finished in a fifth of a second
            // while the container took half a second to close, so it went
            // transparent halfway and the row seemed to grow out of an
            // empty box — the "buggy" close. The container's own crossfade
            // is the only fade the way back needs.
            popExitTransition = { ExitTransition.KeepUntilTransitionsFinished }
        ) { entry ->
            val openedChatId = entry.arguments?.getLong(Route.Chat.ARG_CHAT_ID) ?: 0L
            // chatId is not read here: ChatViewModel takes it from the saved
            // state, so the conversation survives process death with the rest
            // of its state rather than only as long as this composition.
            val chatViewModel: ChatViewModel = viewModel(factory = viewModelFactory)
            val destination = Route.Chat(openedChatId,
                topicId = entry.arguments?.getInt(Route.Chat.ARG_TOPIC_ID) ?: 0,
                threadId = entry.arguments?.getLong(Route.Chat.ARG_THREAD_ID) ?: 0L,
                savedTopicId = entry.arguments?.getLong(Route.Chat.ARG_SAVED_TOPIC_ID) ?: 0L)
            chatPane(destination, chatViewModel, this@composable) { navController.popBackStack() }
        }
        composable(
            route = Route.Story.PATTERN,
            arguments = Route.Story.arguments,
            enterTransition = { fadeIn(spring()) },
            // Kept on screen until the container transform has shrunk back
            // into its row. A fade here finished in a fifth of a second
            // while the container took half a second to close, so it went
            // transparent halfway and the row seemed to grow out of an
            // empty box — the "buggy" close. The container's own crossfade
            // is the only fade the way back needs.
            popExitTransition = { ExitTransition.KeepUntilTransitionsFinished }
        ) { entry ->
            val openedStoryId = entry.arguments?.getLong(Route.Story.ARG_STORY_ID) ?: 0L
            // The story arrives as an id in the route and is looked up by its
            // state holder, not held in a variable in this graph. An argument
            // that survives recreation is the difference between a screen that
            // can be rebuilt and one that quietly pops itself on rotation.
            val storyViewModel: StoryViewModel = viewModel(factory = viewModelFactory)
            val state by storyViewModel.uiState.collectAsStateWithLifecycle()
            val story = state.story
            CompositionLocalProvider(LocalNavAnimatedScope provides this@composable) {
            Box(
                Modifier
                    .fillMaxSize()
                    .containerTransform(storyContainerKey(openedStoryId), StoryContainerShape, isScreen = true)
            ) {
            // The minutes left of the eye's while, counted down as the
            // stories play; 0 once it is over or was never on.
            val unseenUntil by com.telegramyou.app.settings.GhostMode.storiesUnseenUntil.collectAsStateWithLifecycle()
            var clock by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(unseenUntil) {
                while (System.currentTimeMillis() < unseenUntil) {
                    clock = System.currentTimeMillis()
                    kotlinx.coroutines.delay(15_000)
                }
                clock = System.currentTimeMillis()
            }
            val unseenMinutesLeft = if (unseenUntil > clock) (((unseenUntil - clock) + 59_999) / 60_000).toInt() else 0
            when {
                // Closed only once the lookup has answered: the first state is
                // "not looked up yet", and closing on that is what made every
                // live story shut the moment it opened.
                state.isGone -> LaunchedEffect(Unit) { navController.popBackStack() }
                story == null || state.isLoading -> Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(color = Color.White)
                }
                else -> StoryViewerScreen(
                    story = story,
                    state = state,
                    onSeen = storyViewModel::markSeen,
                    onNext = storyViewModel::next,
                    onPrevious = storyViewModel::previous,
                    onClose = { navController.popBackStack() },
                    unseenAlways = geekSettings.ghostStories,
                    unseenMinutesLeft = unseenMinutesLeft,
                    onUnseenToggle = {
                        if (com.telegramyou.app.settings.GhostMode.storiesUnseen()) {
                            com.telegramyou.app.settings.GhostMode.stopWatchingUnseen()
                        } else {
                            com.telegramyou.app.settings.GhostMode.watchStoriesUnseen()
                        }
                    }
                )
            }
            }
            }
        }
    }
    // Over every screen: the full player, as a sheet. It goes with the music.
    if (playerOpen && nowPlaying.track != null) {
        val looks by appearance.settings.collectAsStateWithLifecycle()
        com.telegramyou.app.ui.music.PlayerSheet(
            state = nowPlaying,
            actions = musicActions,
            onDismiss = { playerOpen = false },
            // At the track's own message, not the bottom of the chat.
            onOpenChat = { chatId -> openChatAt(chatId, nowPlaying.track?.messageId) },
            coverMoves = looks.coverMoves
        )
    }
    }
    }
}

/** Destinations that open out of an element on the chat list; see containerTransform. */
private val containerRoutes = setOf(Route.Chat.PATTERN, Route.Story.PATTERN)

/** The activity behind a context, through any wrappers the theme put round it. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var current: android.content.Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}

/** What a drop onto a conversation may carry, by the first half of its type. */
private val DROPPABLE = setOf("image", "video", "audio", "application", "text")
