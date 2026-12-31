package com.telegramyou.app.ui.home

import com.telegramyou.app.ui.chat.LocalChatStyle
import com.telegramyou.app.ui.glass.ChatGlassLayer
import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.GlassFabMenu
import com.telegramyou.app.ui.glass.GlassFabMenuItem
import com.telegramyou.app.ui.glass.GlassFabSize
import com.telegramyou.app.ui.motion.LocalReduceMotion

import com.telegramyou.app.i18n.tr
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.liveRegion

import com.telegramyou.app.ui.theme.centreOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.settings.hiddenLeadingTabs
import com.telegramyou.app.settings.LocalGeekSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import com.telegramyou.app.ui.motion.containerTransform
import com.telegramyou.app.ui.motion.chatContainerKey
import com.telegramyou.app.ui.motion.ChatContainerShape
import com.telegramyou.app.update.LocalAppUpdates
import com.telegramyou.app.update.UpdateState
import androidx.compose.material3.BadgedBox
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.activity.compose.BackHandler
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.isSystemInDarkTheme
import com.telegramyou.app.ui.glass.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.telegramyou.app.settings.isDark
import com.telegramyou.app.ui.components.personShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.ui.chat.ChatPeek
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import com.telegramyou.app.ui.settings.SettingsContent
import com.telegramyou.app.ui.profile.ProfileContent
import com.telegramyou.app.ui.profile.ProfileDraft
import com.telegramyou.app.settings.ThemeChoice
import com.telegramyou.app.settings.AppearanceSettings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Badge
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScope
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.LargeTopAppBar
import com.telegramyou.app.ui.settings.settingsBackground
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telegramyou.app.ui.components.LargeTitle
import com.telegramyou.app.ui.components.withoutBottom
import com.telegramyou.app.telegram.model.StoryItem
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.components.materialShapeAt
import com.telegramyou.app.ui.components.SHAPE_COUNT
import com.telegramyou.app.ui.avatars.avatarShapeIndex
import androidx.compose.foundation.shape.CircleShape
import com.telegramyou.app.ui.components.ChatListRow
import com.telegramyou.app.ui.components.StoriesRail
import com.telegramyou.app.ui.theme.AppTitleStyle

/**
 * The chat list.
 *
 * Takes a [HomeUiState] and callbacks — no repository, no coroutine scope,
 * nothing remembered that a rotation would lose. Everything it needs to draw
 * itself arrives in [state]; everything it wants to happen leaves through a
 * callback.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    /** The mini player, while something plays; see MiniPlayer. */
    musicBar: @Composable () -> Unit = {},
    state: HomeUiState,
    tab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
    settings: AppearanceSettings,
    onRefresh: () -> Unit,
    onOpenChat: (Long) -> Unit,
    previewMessages: suspend (Long) -> List<ChatMessage> = { emptyList() },
    /** The chat open in the pane beside the list, on a wide window (2.8). */
    selectedChatId: Long? = null,
    onOpenStory: (StoryItem) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    /** Everything else search can do; see SearchActions. */
    searchActions: SearchActions = SearchActions(),
    onMutedChange: (Long, Boolean) -> Unit,
    onPinnedChange: (Long, Boolean) -> Unit,
    onMarkRead: (Long) -> Unit,
    onArchivedChange: (Long, Boolean) -> Unit,
    /** Empty a chat, keeping it; for the other side too when the flag says. */
    onClearHistory: (Long, Boolean) -> Unit = { _, _ -> },
    /** Delete or leave a chat, by what it is; see chatRemovalOf. */
    onDeleteChat: (Long, Boolean) -> Unit = { _, _ -> },
    onOpenArchive: () -> Unit,
    /** The birthday card put away until tomorrow. */
    onBirthdayCardDismissed: () -> Unit = {},
    onFolderSelected: (Int?) -> Unit,
    onThemeChange: (ThemeChoice) -> Unit,
    onProfileDraftChange: (ProfileDraft) -> Unit,
    onProfileSave: () -> Unit,
    onProfileErrorShown: () -> Unit,
    onComposeOpen: () -> Unit,
    onNewGroup: () -> Unit,
    onNewChannel: () -> Unit,
    onJoinLink: () -> Unit,
    onComposeDismiss: () -> Unit,
    onContactPicked: (Long) -> Unit,
    onComposeNavigated: () -> Unit,
    onLogout: () -> Unit,
    /** The accounts on this phone (2.3), for the Profile tab; null for none. */
    accounts: com.telegramyou.app.telegram.accounts.Accounts? = null,
    onSwitchAccount: (Int) -> Unit = {},
    onAddAccount: () -> Unit = {},
    /** Called once a refusal in [HomeUiState.errorMessage] has been shown. */
    onErrorShown: () -> Unit = {},
    /** A list is near its end: the main one for null, else that folder. */
    onListEndReached: (Int?) -> Unit = {},
    onOpenProxy: () -> Unit = {},
    onOpenSavedMessages: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    newsPage: (@Composable () -> Unit)? = null,
    onOpenMyMusic: () -> Unit = {},
    /** The mini player, above the navigation bar. */
    playerBar: @Composable () -> Unit = {},
    /** The Music tab's page; null keeps the tab off the bar. */
    musicPage: (@Composable (foot: Dp) -> Unit)? = null,
    onOpenDownloads: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenFolders: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenGeeks: () -> Unit = {},
    onOpenGhostMode: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onProfilePhotoPicked: (String) -> Unit = {},
    profileLooks: com.telegramyou.app.ui.profile.ProfileLooksActions = com.telegramyou.app.ui.profile.ProfileLooksActions()
) {
    // A snackbar rather than a banner inside the form, for both halves of what
    // a save has to say. A refusal comes from the server with its own wording
    // and belongs over the screen rather than wedged between two fields, and a
    // success has nothing to show once the form has gone back to matching the
    // account — without this, saving would look like nothing happening.
    val snackbarHostState = remember { SnackbarHostState() }

    // The chat a long-press asked to clear, delete or leave, until the
    // dialog is answered. Here rather than in the page: the pager keeps
    // several pages composed, and one dialog belongs to the screen.
    var pendingRemoval by remember { mutableStateOf<PendingRemoval?>(null) }
    var preview by remember { mutableStateOf<ChatPreview?>(null) }
    var peekAttempt by remember { mutableIntStateOf(0) }
    preview?.let { chat ->
        var messages by remember(chat.id) { mutableStateOf<List<ChatMessage>?>(null) }
        var failed by remember(chat.id, peekAttempt) { mutableStateOf(false) }
        LaunchedEffect(chat.id, peekAttempt) {
            messages = null
            messages = try {
                previewMessages(chat.id)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
                emptyList()
            }
        }
        ChatPeek(
            onRetry = if (failed) ({ peekAttempt++ }) else null,
            chat = chat,
            messages = messages,
            useChatColors = settings.chatColorsFromAvatar,
            onDismiss = { preview = null },
            onOpen = { preview = null; onOpenChat(chat.id) }
        )
    }
    pendingRemoval?.let { pending ->
        ChatRemovalDialog(
            pending = pending,
            onDismiss = { pendingRemoval = null },
            onConfirm = { forEveryone ->
                pendingRemoval = null
                when (pending) {
                    is PendingRemoval.Clear -> onClearHistory(pending.chat.id, forEveryone)
                    is PendingRemoval.Remove -> onDeleteChat(pending.chat.id, forEveryone)
                }
            }
        )
    }

    // One-shot: navigate, then tell the view model it happened. Leaving the id
    // in state would reopen the conversation on the next rotation.
    state.compose.openChatId?.let { chatId ->
        LaunchedEffect(chatId) {
            onComposeNavigated()
            onOpenChat(chatId)
        }
    }

    state.errorMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            onErrorShown()
        }
    }

    state.profile.errorMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            onProfileErrorShown()
        }
    }
    // Keyed on the count, not on a boolean: two saves in a row are two
    // acknowledgements, and a flag would only fire for the first.
    LaunchedEffect(state.profile.savedCount) {
        if (state.profile.savedCount > 0) {
            snackbarHostState.showSnackbar(tr("Profile saved", "Профиль сохранён"))
        }
    }

    // The bar becomes a rail where there is width for one — in landscape on
    // a phone, and on a tablet at any angle.
    //
    // `NavigationSuiteScaffold` rather than a breakpoint written here: it is
    // Material's own answer to this, it picks the shape from the window
    // itself, and the Expressive shapes are the ones it picks — a short bar
    // in compact, which is exactly what this screen already had, and a wide
    // rail when there is room. The items are declared once for both.
    // A dot on Settings when a newer build is out — found by the quiet
    // check at launch, and offered in the row under About.
    val updates = LocalAppUpdates.current
    val updateState = updates?.state?.collectAsStateWithLifecycle()?.value
    val updateWaiting = updateState is UpdateState.Available || updateState is UpdateState.Ready
    val newsState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val destinations = remember(musicPage != null, newsPage != null) {
        HomeTab.visible(musicPage != null, newsPage != null)
    }
    val tabFeedback = LocalHapticFeedback.current
    val navigationItems: NavigationSuiteScope.() -> Unit = {
        destinations.forEach { entry ->
            item(
                selected = tab == entry,
                onClick = {
                    if (entry != tab) tabFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onTabSelected(entry)
                },
                icon = {
                    val me = state.me
                    if (entry == HomeTab.Profile && me != null) {
                        // Whose account this is, at a glance, as the
                        // official client shows it: the avatar where the
                        // tab's icon would be, in its shape when shapes are
                        // on. The indicator behind it still says selected.
                        AvatarBubble(
                            title = me.displayName,
                            seed = me.avatarColor,
                            size = 26.dp,
                            photoPath = me.photoPath,
                            shape = if (settings.shapedAvatars) {
                                materialShapeAt(avatarShapeIndex(me.avatarColor, SHAPE_COUNT))
                            } else {
                                CircleShape
                            },
                            modifier = Modifier.semantics { contentDescription = entry.label }
                        )
                    } else {
                        val glyph = if (tab == entry) entry.selectedIcon else entry.icon
                        if (entry == HomeTab.Settings && updateWaiting) {
                            BadgedBox(badge = { Badge() }) {
                                Icon(glyph, contentDescription = tr("${entry.label}, update available", "${entry.label}, есть обновление"))
                            }
                        } else {
                            Icon(glyph, contentDescription = entry.label)
                        }
                    }
                },
                label = {
                    Text(
                        entry.label,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        autoSize = if (destinations.size >= 5) androidx.compose.foundation.text.TextAutoSize.StepBased(
                            minFontSize = 10.sp, maxFontSize = 12.sp, stepSize = 0.5.sp
                        ) else null
                    )
                }
            )
        }
    }

    var composeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var composeMenuBounds by remember { mutableStateOf<Rect?>(null) }
    var navigationCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dismissComposeMenu = if (tab == HomeTab.Chats && composeMenuExpanded) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                val coordinates = navigationCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val bounds = composeMenuBounds ?: return@awaitEachGesture
                if (!bounds.contains(coordinates.localToRoot(down.position))) {
                    // Handle the tap before the chat row or navigation item underneath it.
                    down.consume()
                    waitForUpOrCancellation(PointerEventPass.Initial)?.let { up ->
                        up.consume()
                        composeMenuExpanded = false
                    }
                }
            }
        }
    } else {
        Modifier
    }
    NavigationSuiteScaffold(
        navigationItems,
        modifier = Modifier.onGloballyPositioned { navigationCoordinates = it }.then(dismissComposeMenu)
    ) {
    // Settings' large title folds into a small one as the page scrolls, the
    // way Android's own Settings does.
    // Search's does the same: the two are pages of the same kind.
    val settingsBar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val searchBar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    ChatGlassLayer(LocalChatStyle.current.materialGlass) {
    Scaffold(
        modifier = when (tab) {
            HomeTab.Settings -> Modifier.nestedScroll(settingsBar.nestedScrollConnection)
            HomeTab.Search -> Modifier.nestedScroll(searchBar.nestedScrollConnection)
            else -> Modifier
        },
        // The mini player sits here, above the navigation bar, where the
        // thumb is — the owner's call for 1.6.7. A voice message stays at the
        // top of the screen.
        bottomBar = { playerBar() },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            // On the chat list the bar is the top of a header that scrolls
            // away with the chats, so it is drawn with them, below.
            //
            // It is the chat list's alone. Profile and Settings used to hang
            // from the same grey "TelegramYou" bar, which said nothing there
            // and on Profile stacked a second overflow over the profile's own.
            // Profile has no bar: its header — QR, avatar, name — is the top
            // of the screen, as in the official client. Settings has what
            // Android's Settings has: its name, large, on its own background,
            // folding away as the groups scroll up, set like the app's name
            // on the chat list rather than in the scale's plain headline.
            //
            // Search has no bar either. It had a large "Search" over its
            // field for a while, and the word only repeated the tab and the
            // field's own placeholder; the field is the top of the page, as
            // in Gmail — see SearchPage.
            when (tab) {
                HomeTab.Chats, HomeTab.Profile, HomeTab.Music, HomeTab.News -> return@Scaffold
                // Named large, as Settings is, over its field — asked for
                // again in 1.6.7 so the three pages of the bar match.
                HomeTab.Search -> LargeTopAppBar(
                    title = { LargeTitle(tr("Search", "Поиск"), searchBar.state.collapsedFraction) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = settingsBackground(),
                        scrolledContainerColor = settingsBackground()
                    ),
                    scrollBehavior = searchBar
                )
                HomeTab.Settings -> LargeTopAppBar(
                    title = {
                        // Larger than the name on Home while the bar is open
                        // — it is the page's only heading, and at Home's 26
                        // it read small in the tall bar — shrinking to the
                        // folded bar's size as the groups scroll up. One
                        // lambda draws both of the bar's title slots, so
                        // following the fold keeps them the same size.
                        LargeTitle(tr("Settings", "Настройки"), settingsBar.state.collapsedFraction)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = settingsBackground(),
                        scrolledContainerColor = settingsBackground()
                    ),
                    scrollBehavior = settingsBar
                )
            }
        },
        floatingActionButton = {
            // Only where composing means anything. On Profile or Settings a
            // pencil is a button with nowhere to go.
            if (tab != HomeTab.Chats) return@Scaffold
            ComposeFabMenu(
                expanded = composeMenuExpanded,
                onExpandedChange = { composeMenuExpanded = it },
                modifier = Modifier.onGloballyPositioned { composeMenuBounds = it.boundsInRoot() },
                onNewMessage = onComposeOpen,
                onNewGroup = onNewGroup,
                onNewChannel = onNewChannel,
                onJoinLink = onJoinLink
            )
        }
    ) { padding ->
        if (state.compose.sheetOpen) {
            ContactPickerSheet(
                compose = state.compose,
                onDismiss = onComposeDismiss,
                onPick = onContactPicked
            )
        }

        // Fade through between the bottom tabs, which is what Material's
        // motion guidance gives navigation-bar destinations: they are
        // separate places rather than neighbours, so nothing slides — the
        // old one fades out, and the new one fades in growing slightly into
        // place, on the theme's springs. Search is a page of its own now,
        // like Settings.
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = tab,

            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) +
                    scaleIn(motion.defaultSpatialSpec(), initialScale = FADE_THROUGH_SCALE)) togetherWith
                    fadeOut(motion.fastEffectsSpec())
            },
            label = "homeTab"
        ) { shownTab ->
            // Profile and Settings are their own content, not another list with
            // a gradient behind it, so they take the padding and stop there.
            when (shownTab) {
                HomeTab.Profile -> {
                    ProfileContent(
                        me = state.me,
                        profile = state.profile,
                        onDraftChange = onProfileDraftChange,
                        onSave = onProfileSave,
                        contentPadding = padding,
                        onPhotoPicked = onProfilePhotoPicked,
                        onOpenSettings = { onTabSelected(HomeTab.Settings) },
                        accounts = accounts,
                        onSwitchAccount = onSwitchAccount,
                        onAddAccount = onAddAccount,
                        looks = profileLooks
                    )
                    return@AnimatedContent
                }
                HomeTab.Settings -> {
                    SettingsContent(
                        settings = settings,
                        me = state.me,
                        onLogout = onLogout,
                        contentPadding = padding,
                        onOpenDevices = onOpenDevices,
                        onOpenStorage = onOpenStorage,
                        onOpenNotifications = onOpenNotifications,
                        onOpenPrivacy = onOpenPrivacy,
                        onOpenGeeks = onOpenGeeks,
                        onOpenGhostMode = onOpenGhostMode,
                        onOpenProxy = onOpenProxy,
                        onOpenUpdates = onOpenUpdates,
                        onOpenProfile = { onTabSelected(HomeTab.Profile) },
                        onOpenAppearance = onOpenAppearance,
                        onOpenFolders = onOpenFolders
                    )
                    return@AnimatedContent
                }
                HomeTab.Search -> {
                    SearchPage(
                        search = state.search,
                        onQueryChange = onSearchQueryChange,
                        onExpandedChange = onSearchExpandedChange,
                        actions = searchActions,
                        // Search stays where it was under the chat, so the
                        // chat can shrink back into the row it came from.
                        onOpenChat = { id ->
                            searchActions.onResultOpened(id)
                            onOpenChat(id)
                        },
                        contentPadding = padding,
                        musicBar = musicBar
                    )
                    return@AnimatedContent
                }
                HomeTab.News -> {
                    Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
                        newsState.SaveableStateProvider("news") { newsPage?.invoke() }
                    }
                    return@AnimatedContent
                }
                HomeTab.Music -> {
                    // Its own page with its own bar, which reaches under the
                    // status bar itself; Home's padding would do that twice.
                    // The bottom's goes to its lists, which run on under the
                    // mini player floating there.
                    musicPage?.invoke(padding.calculateBottomPadding())
                    return@AnimatedContent
                }
                HomeTab.Chats -> Unit
            }

            // Expanded or hidden, the header's position is Material's own state:
            // the one a TopAppBar keeps, driven by the enterAlways behaviour. It
            // goes as the chats scroll down and comes back the moment they scroll
            // up, from anywhere in the list rather than only at its top, and when
            // the finger lifts halfway it settles to one end or the other on the
            // motion scheme's spatial spring — the bounce Expressive gives
            // anything that moves — so it never stops half-hidden.
            //
            // The whole header goes, folders included. Those were pinned while
            // the header was only the bar, on the argument that a filter should
            // stay in reach; they still are — one flick up, or a swipe sideways
            // on the list itself, which is what the pager below is for.
            val header = TopAppBarDefaults.enterAlwaysScrollBehavior(
                snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
            )
            val haptics = LocalHapticFeedback.current
            // One light tick as the header finishes going, and none as it comes
            // back. The tick marks the screen being handed to the list — a detent,
            // which is what the segment tick is for — and a second one on the way
            // back would make every scroll up and down buzz twice.
            LaunchedEffect(header.state) {
                snapshotFlow { header.state.collapsedFraction >= 1f }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { hidden ->
                        if (hidden) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
            }

            // The folders are pages. The view model still owns which one is
            // chosen — it survives a rotation there, and it filters — so the
            // pager starts on that page and reports each page it settles on.
            // Settings → For geeks can take the All tab away when there are
            // folders to be in instead. The tabs, their counts and their pages
            // are three lists in step, so all three move by the same amount.
            val geeks = LocalGeekSettings.current
            // Worded here rather than kept from the view model, which outlives
            // a change of language: the archive's line stayed English after it.
            val archiveLine = archiveSummary(state.archivedChats, { true }, { it.unreadCount })
            val allFolderIds = remember(state.folderTabs) { state.folderTabs.map { it.id } }
            val skipped = hiddenLeadingTabs(allFolderIds, geeks.hideAllChatsTab)
            val tabs = remember(state.folderTabs, skipped) { state.folderTabs.drop(skipped) }
            val unreadByTab = remember(state.folderUnread, skipped) { state.folderUnread.drop(skipped) }
            val selectedIndex = tabs.indexOfFirst { it.id == state.selectedFolderId }
                .coerceAtLeast(0)
            val folderIds = remember(allFolderIds, skipped) { allFolderIds.drop(skipped) }
            // The ViewModel already saves the chosen folder. Do not restore a
            // second page number when the full list is recomposed after unfolding.
            val pager = remember(folderIds) { PagerState(currentPage = selectedIndex) { folderIds.size } }
            val scope = rememberCoroutineScope()
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.drop(1).collect { page ->
                    if (page in folderIds.indices) onFolderSelected(folderIds[page])
                }
            }
            // And the other way, for a selection that moved without the pager:
            // a folder deleted on another device, which the view model answers
            // by falling back to All.
            LaunchedEffect(selectedIndex) {
                if (!pager.isScrollInProgress && pager.settledPage != selectedIndex) {
                    pager.scrollToPage(selectedIndex)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The darker of the two tones on this screen: what sits
                    // behind the header, and what shows if the list is
                    // overscrolled past its top.
                    //
                    // Before the padding, not after: a modifier chain paints
                    // where it stands, and insetting first would leave the
                    // system bars sitting over bare window colour.
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    // Not the foot: the chats run on under the mini player,
                    // which floats over them (see withoutBottom).
                    .padding(padding.withoutBottom())
            ) {
                // On the column, so the scroll of whichever page is showing
                // reaches the header on its way up. Only the vertical half is
                // taken: a sideways drag passes through to the pager untouched.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(header.nestedScrollConnection)
                ) {
                    CollapsingHeader(header.state) {
                        HomeTitleBar(
                            windowInsets = WindowInsets(0),
                            isConnected = state.isConnected,
                            isWaitingForNetwork = state.isWaitingForNetwork,
                            isDark = isDark(settings.theme, isSystemInDarkTheme()),
                            onThemeChange = onThemeChange,
                            onOpenProxy = onOpenProxy,
                            onOpenSavedMessages = onOpenSavedMessages,
                            onOpenContacts = onOpenContacts,
                            onOpenMyMusic = onOpenMyMusic,
                            onOpenDownloads = onOpenDownloads,
                            onOpenArchive = if (skipped > 0 && archiveLine != null) onOpenArchive else null
                        )
                        // Stories first, then the folders: the tabs choose what
                        // the list below shows, so they sit against it, and the
                        // stories — which are not a filter of anything — sit
                        // above, with the name.
                        //
                        // In the header rather than as the list's first item, and
                        // that is what makes the panel below look like a panel:
                        // as a row inside the list it painted itself back to the
                        // header's tone across the full width, which squared off
                        // the rounded corners it was sitting on.
                        if (!geeks.hideStories) {
                            StoriesRail(
                                stories = state.stories,
                                onStoryClick = onOpenStory
                            )
                        }
                        FolderTabs(
                            tabs = tabs,
                            unread = unreadByTab,
                            // The page being swiped towards, not the one last
                            // settled on: the indicator moves with the finger.
                            selectedIndex = pager.targetPage,
                            onSelected = { index ->
                                scope.launch { pager.animateScrollToPage(index) }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    // Under the header rather than in it: the header folds
                    // away as the chats scroll, and the music should not.
                    musicBar()
                    // Settings → For geeks → Pull down for the archive, as
                    // Nekogram does it: the pull that otherwise refreshes
                    // opens the archive instead, while there is one.
                    val pullOpensArchive = geeks.openArchiveOnPull && archiveLine != null
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing && !pullOpensArchive,
                        onRefresh = if (pullOpensArchive) onOpenArchive else onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val page: @Composable (List<ChatPreview>, Int?, Boolean, Boolean) -> Unit =
                            { chats, folderId, inPager, current ->
                                val isAll = folderId == null
                                ChatListPage(
                                    chats = chats,
                                    onNearEnd = { onListEndReached(folderId) },
                                    archiveSummary = if (isAll) archiveLine else null,
                                    birthdayCard = if (isAll) state.birthdayCard else null,
                                    onBirthdayCardDismissed = onBirthdayCardDismissed,
                                    chatFeed = settings.chatFeed,
                                    currentPage = current,
                                    shapedAvatars = settings.shapedAvatars,
                                    // A sideways drag is the pager's where there
                                    // is one; see ChatListRow.
                                    swipeActions = !inPager,
                                    // Only the page on screen opens its chats
                                    // out of their rows: the pager keeps its
                                    // neighbours composed, and a chat in two
                                    // folders would be two rows with one key.
                                    opensOutOfRows = current,
                                    selectedChatId = selectedChatId,
                                    onOpenArchive = onOpenArchive,
                                    onOpenChat = onOpenChat,
                                    onPreview = { preview = it },
                                    onMutedChange = onMutedChange,
                                    onPinnedChange = onPinnedChange,
                                    onMarkRead = onMarkRead,
                                    onArchivedChange = onArchivedChange,
                                    onClearHistory = { chat -> pendingRemoval = PendingRemoval.Clear(chat) },
                                    onRemove = { chat -> pendingRemoval = PendingRemoval.Remove(chat) },
                                    bottom = padding.calculateBottomPadding()
                                )
                            }
                        // The panel under the chats, rounded where it meets the
                        // header. Here, around the pager, rather than on each
                        // page's list: there it travelled with the page, so a
                        // swipe between folders slid the whole rounded card
                        // sideways. The panel stays put and only the rows move
                        // across it, clipped to its corners.
                        //
                        // Painted in its shape, not clipped to it: a clip here,
                        // around the pager, left the accessibility tree
                        // reporting the All page's rows over whichever folder
                        // was on screen. Each page clips itself, as before.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (settings.chatFeed) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow, PanelShape)
                        ) {
                        if (tabs.isEmpty()) {
                            // No folders, nothing to page between: one list, and
                            // the rows keep their own swipes.
                            page(state.chats, /* folderId = */ null, /* inPager = */ false, /* current = */ true)
                        } else {
                            HorizontalPager(
                                state = pager,
                                modifier = Modifier.fillMaxSize(),
                                // Each page is its own list with its own scroll
                                // position, so they are told apart by folder
                                // rather than by where they happen to sit.
                                key = { index -> tabs.getOrNull(index)?.id ?: -1 },
                                verticalAlignment = Alignment.Top
                            ) { index ->
                                page(
                                    state.folderChats.getOrElse(index + skipped) { emptyList() },
                                    /* folderId = */ tabs.getOrNull(index)?.id,
                                    /* inPager = */ true,
                                    /* current = */ index == pager.currentPage
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

/**
 * The header over the chat list — bar, folders, stories — shrinking as
 * [state] says.
 *
 * Measured at its full height and then laid out shorter, with its content
 * slid up by the same amount and clipped, so what goes first is the top of
 * it and the list below grows into the room as it is made. Reading the offset
 * in the layout pass rather than in composition keeps a scroll to a relayout:
 * nothing here is recomposed for each pixel the finger moves.
 *
 * It also tells [state] how far it can go, which a TopAppBar would normally
 * do for itself — here the height is whatever the folders and the stories
 * add up to, so only the measurement knows it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollapsingHeader(
    state: TopAppBarState,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                )
                val full = placeable.height
                if (state.heightOffsetLimit != -full.toFloat()) {
                    state.heightOffsetLimit = -full.toFloat()
                }
                val offset = state.heightOffset.roundToInt().coerceIn(-full, 0)
                layout(placeable.width, full + offset) {
                    placeable.place(0, offset)
                }
            }
            // Fading as it goes, the way a large app bar's title does, so the
            // last few points under the status bar leave as a dissolve rather
            // than as a hard edge sliding out of sight.
            .graphicsLayer { alpha = 1f - state.collapsedFraction },
        content = content
    )
}

/**
 * One folder's chats, or all of them, on the lighter panel.
 */
@Composable
private fun ChatListPage(
    chats: List<ChatPreview>,
    onNearEnd: () -> Unit,
    archiveSummary: String?,
    chatFeed: Boolean,
    currentPage: Boolean,
    shapedAvatars: Boolean,
    swipeActions: Boolean,
    opensOutOfRows: Boolean,
    selectedChatId: Long? = null,
    onOpenArchive: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onPreview: (ChatPreview) -> Unit,
    onMutedChange: (Long, Boolean) -> Unit,
    onPinnedChange: (Long, Boolean) -> Unit,
    onMarkRead: (Long) -> Unit,
    onArchivedChange: (Long, Boolean) -> Unit,
    birthdayCard: com.telegramyou.app.telegram.model.BirthdayCard? = null,
    onBirthdayCardDismissed: () -> Unit = {},
    onClearHistory: (ChatPreview) -> Unit,
    onRemove: (ChatPreview) -> Unit,
    /** The mini player's height, when it floats over the foot of the list. */
    bottom: Dp
) {
    val listState = rememberLazyListState()
    var liveId by remember { mutableStateOf<Long?>(null) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val largeFeedText = chatFeed && androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    val animateFeed = chatFeed && currentPage && !com.telegramyou.app.ui.motion.LocalReduceMotion.current
    LaunchedEffect(animateFeed, listState, lifecycle) {
        liveId = null
        if (!animateFeed) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            var turn = 0
            snapshotFlow {
                if (listState.isScrollInProgress) emptyList() else {
                    val info = listState.layoutInfo
                    info.visibleItemsInfo.mapNotNull {
                        if (it.contentType == "live-chat" && it.offset >= info.viewportStartOffset &&
                            it.offset + it.size <= info.viewportEndOffset) it.key as? Long else null
                    }
                }
            }.collectLatest { visible ->
                if (visible.isEmpty()) return@collectLatest
                try {
                    while (true) {
                        kotlinx.coroutines.delay(3600)
                        liveId = visible[turn++ % visible.size]
                        kotlinx.coroutines.delay(3200)
                        liveId = null
                    }
                } finally {
                    liveId = null
                }
            }
        }
    }
    // Near the end rather than at it, so the next chats are on their way
    // before the last row is reached. derivedStateOf keeps a scroll from
    // recomposing the page for every pixel.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - LOAD_MORE_AHEAD
        }
    }
    LaunchedEffect(nearEnd, chats.size) {
        if (nearEnd && chats.isNotEmpty()) onNearEnd()
    }
    val origin = LocalFeedOrigin.current
    val renderChat: @Composable (ChatPreview, Int, Int, Dp?, FeedSlot?) -> Unit = { chat, index, count, span, slot ->
        val width = slot?.let { requireNotNull(span) * it.size }
        val mask = if (slot != null && span != null) {
            remember(slot, span) { FeedMask(span * slot.height, slot.shape) }
        } else ChatContainerShape
        ChatListRow(
            chat = chat,
            index = index,
            count = count,
            feedWidth = width,
            feedHeight = slot?.let { requireNotNull(span) * it.height },
            feedShape = slot?.shape ?: androidx.compose.foundation.shape.CircleShape,
            live = chat.id == liveId,
            shapedAvatar = shapedAvatars,
            swipeActions = swipeActions,
            selected = chat.id == selectedChatId,
            onClick = {
                origin?.chatId = chat.id
                origin?.mask = mask
                onOpenChat(chat.id)
            },
            onPreview = { onPreview(chat) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (width == null) 12.dp else 0.dp)
                .then(
                    if (opensOutOfRows) {
                        Modifier.containerTransform(
                            chatContainerKey(chat.id),
                            mask,
                            isChat = true
                        )
                    } else {
                        Modifier
                    }
                ),
            onMutedChange = { muted -> onMutedChange(chat.id, muted) },
            onPinnedChange = { pinned ->
                onPinnedChange(chat.id, pinned)
            },
            onMarkRead = { onMarkRead(chat.id) },
            onArchivedChange = { archived ->
                onArchivedChange(chat.id, archived)
            },
            onClearHistory = { onClearHistory(chat) },
            onRemove = { onRemove(chat) }
        )
    }
    LazyColumn(
        state = listState,
        // The lighter panel the chats sit on — Material's "contain content
        // for emphasis": rows lightest, the panel a step darker, the header
        // darker still — is drawn around the pager rather than here, so it
        // stays still while pages swipe across it. The list stays lazy
        // either way. The list still clips to the panel's corners itself, so
        // rows pass under the rounded top rather than over it.
        modifier = Modifier
            .fillMaxSize()
            .clip(PanelShape),
        // Twenty above, so the first row sits inside the panel
        // rather than wedged into its rounded corner. Below, room for
        // the floating button and only for it: the navigation bar is
        // outside this Scaffold, under the suite, so clearing it too
        // would leave a gap below the last chat. The mini player, which
        // floats over the list and lifts the button, adds its own height.
        contentPadding = PaddingValues(top = 20.dp, bottom = 96.dp + bottom),
        // The hairline Material leaves between segmented list
        // items, through which the panel behind them shows.
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Grouped into containers rather than laid out as one
        // card per chat. Material's fourth expressive principle
        // is to contain content: a run of rows sharing a
        // container reads as one informative grouping, where the
        // same rows floating separately read as a pile of
        // unrelated things. Pinned chats get a container of their
        // own, because chosen and recent are different kinds of
        // thing and the separation then needs no heading.
        //
        // No AnimatedVisibility here. It wrapped every row with
        // visible = true, which never transitions, so the enter
        // animation could not run — a composition layer that cost
        // something and did nothing.
        //
        // Above the chats and below the stories, which is where
        // Telegram puts it — and absent entirely when the archive
        // is empty, which the summary being null already says.
        // Contacts' birthdays, first of all, as the official client puts
        // them: a tap writes to them, the cross puts it away for the day.
        birthdayCard?.let { card ->
            item(key = "birthday-card") {
                BirthdayCardRow(
                    card = card,
                    onClick = { onOpenChat(card.people.first().chatId) },
                    onDismiss = onBirthdayCardDismissed,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        archiveSummary?.let { summary ->
            item(key = "archive-entry") {
                ArchiveEntryRow(
                    summary = summary,
                    onClick = onOpenArchive,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (chatFeed) {
            var start = 0
            var pattern = 0
            while (start < chats.size) {
                val first = start
                val slots = feedSlots(pattern++, chats.size - first, largeFeedText)
                start += slots.size
                item(key = chats[first].id, contentType = "live-chat") {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        val span = minOf(maxWidth, 540.dp)
                        val margin = (maxWidth - span) / 2
                        Spacer(Modifier.height(span * slots.maxOf { it.y + it.height }))
                        slots.forEachIndexed { index, slot ->
                            val chat = chats[first + index]
                            val diameter = span * slot.size
                            androidx.compose.runtime.key(chat.id) {
                                Box(Modifier.offset(margin + span * slot.x, span * slot.y).size(diameter, span * slot.height)) {
                                    renderChat(chat, 0, 1, span, slot)
                                }
                            }
                        }
                    }
                }
            }
        } else groupChats(chats) { it.isPinned }.forEach { group ->
            itemsIndexed(group, key = { _, chat -> chat.id }) { index, chat ->
                renderChat(chat, index, group.size, null, null)
            }
            // Between containers, not between rows: the gap is
            // what makes two groups read as two.
            item(key = "gap-${group.first().id}") {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * The app's name, as the bar the home screen hangs from.
 *
 * Its own function because it stands in two places: fixed at the top of
 * Profile and Settings, and at the top of the chat list's header, where it
 * scrolls away with the folders and the stories. [windowInsets] is empty
 * there — the screen has already stepped below the status bar, and the bar
 * padding itself for it a second time would open a gap the height of one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTitleBar(
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    isConnected: Boolean = true,
    isWaitingForNetwork: Boolean = false,
    isDark: Boolean = false,
    onThemeChange: (ThemeChoice) -> Unit = {},
    onOpenProxy: () -> Unit = {},
    onOpenSavedMessages: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    onOpenMyMusic: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    /** Set when the All tab is hidden, whose top row is the only other way in. */
    onOpenArchive: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    // The theme item's icon, on the screen: the new theme spreads out of it
    // (ThemeReveal).
    var themeIcon by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val reveal = com.telegramyou.app.ui.theme.LocalThemeReveal.current
    TopAppBar(
        // The overflow: things reached for from the chat list that are not
        // chats — the light, a way round a block, the chat with oneself and
        // the people one knows. A menu rather than icons, which would crowd the
        // name the bar exists to carry.
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Symbols.MoreVert, contentDescription = tr("More", "Ещё"))
                }
                GlassDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (isDark) tr("Light theme", "Светлая тема") else tr("Dark theme", "Тёмная тема")) },
                        leadingIcon = {
                            Icon(
                                if (isDark) Symbols.LightMode else Symbols.DarkMode,
                                contentDescription = null,
                                modifier = Modifier.onGloballyPositioned { themeIcon = it.centreOnScreen() }
                            )
                        },
                        onClick = {
                            menuOpen = false
                            // A choice, not "follow the system" — it is what
                            // was asked for from here. Settings still offers
                            // System to go back to.
                            val choice = if (isDark) ThemeChoice.Light else ThemeChoice.Dark
                            if (reveal != null) {
                                // After the menu has gone, so that it is neither
                                // in the picture nor seen turning colour.
                                reveal.switch(themeIcon, settle = MENU_EXIT_MILLIS) { onThemeChange(choice) }
                            } else {
                                onThemeChange(choice)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Proxy", "Прокси")) },
                        leadingIcon = { Icon(Symbols.VpnKey, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenProxy()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Contacts", "Контакты")) },
                        leadingIcon = { Icon(Symbols.Contacts, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenContacts()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Saved Messages", "Избранное")) },
                        leadingIcon = { Icon(Symbols.BookmarkFilled, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenSavedMessages()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("My music", "Моя музыка")) },
                        leadingIcon = { Icon(Symbols.LibraryMusic, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenMyMusic()
                        }
                    )
                    // Here, not only in search as the official client has it:
                    // the complaint about Telegram's is that nobody finds it.
                    DropdownMenuItem(
                        text = { Text(tr("Downloads", "Загрузки")) },
                        leadingIcon = { Icon(Symbols.Download, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenDownloads()
                        }
                    )
                    // The archive's row heads the All tab and no other, so
                    // with For geeks → Hide the All tab on, the archive had
                    // no way in at all until 1.6.10.
                    onOpenArchive?.let { open ->
                        DropdownMenuItem(
                            text = { Text(tr("Archived chats", "Архив")) },
                            leadingIcon = { Icon(Symbols.Archive, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                open()
                            }
                        )
                    }
                }
            }
        },
        title = {
            // One line, and it is the app's name. Expressive's
            // argument for type is contrast — a display size set
            // tight, against body text that stays quiet — so the
            // name is `displayMedium` with its tracking pulled in
            // rather than a headline shouted in Black.
            //
            // What used to sit under it — "You Expressive" — said
            // nothing the screen does not already show, and the
            // avatar that sat beside it repeated the Profile tab two
            // inches below.
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        enabled = !isConnected,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = tr("Open proxies", "Открыть прокси"),
                        onClick = onOpenProxy
                    )
                    .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically
            ) {
            Text(
                when {
                    isWaitingForNetwork -> tr("Waiting for network…", "Ожидание сети…")
                    isConnected -> "TelegramYou"
                    else -> tr("Connecting…", "Подключение…")
                },
                // Google Sans Flex, the face Google's own apps set their
                // names in — see AppTitleStyle. Only the titles: the rest
                // of the screen stays on the system face, which is what
                // makes this read as one.
                style = AppTitleStyle,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            }
        },
        // Darkest of the three levels on this screen. The bar is the
        // container the screen hangs from, the background sits below
        // it, and the chats are the lightest because they are the
        // content — which is the order Material's fourth principle
        // asks for: the important thing gets the brightest surface.
        //
        // Opaque, unlike the conversation's bar. There the gradient
        // is meant to run behind it; here the bar is a level of its
        // own and has to be seen to be one.
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        windowInsets = windowInsets,
        modifier = modifier
    )
}

/**
 * The account's folders, as a tab strip over the one chat list.
 *
 * `PrimaryScrollableTabRow` because that is what Material ships for exactly
 * this — a row of tabs that may be wider than the screen — and because
 * primary tabs are the ones that belong directly under an app bar. Nothing
 * is drawn by hand here, indicator included.
 *
 * Absent entirely when the account has no folders: [tabs] is empty then, and
 * a strip with a single "All" tab in it would be chrome that filters nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderTabs(
    tabs: List<FolderTab>,
    unread: List<Int>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit
) {
    if (tabs.isEmpty()) return

    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex.coerceIn(0, tabs.lastIndex),
        // Flush with everything else on the screen. The default edge padding
        // for a scrollable tab row is 52dp, which is Material's allowance for
        // a row that starts under a navigation icon — this one starts under
        // the app's name, and the gap read as the strip having slipped
        // sideways.
        edgePadding = 16.dp,
        // The header's tone, because that is what this is part of: the
        // lighter panel starts below, where the chats do.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        // No divider. The step down in tone at the top of the list already
        // separates the two, and a line as well would be saying it twice.
        divider = {},
        // Each tab as wide as its name, as the official client has them:
        // at Material's default of 90dp a short "All" took as much of the
        // strip as a long folder name, and fewer folders fitted on screen.
        minTabWidth = 0.dp
    ) {
        tabs.forEachIndexed { index, folder ->
            val count = unread.getOrElse(index) { 0 }
            Tab(
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // All is ours, not a folder's name: in the language
                        // of the moment, not the one the list was made in.
                        Text(if (folder.id == null) tr("All", "Все") else folder.title)
                        if (count > 0) {
                            Spacer(Modifier.width(6.dp))
                            // Material's own badge rather than a number in
                            // brackets: this is the same thing the navigation
                            // bar puts on an icon, and it should look like it.
                            //
                            // In primary, not the badge's default error red:
                            // unread is not a fault, and on the dark schemes
                            // error's container reads as brown. Loud on the
                            // folder being looked at, tonal on the others,
                            // as the chat rows' own counts are.
                            val selected = index == selectedIndex
                            Badge(
                                containerColor = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            ) { Text(count.toString()) }
                        }
                    }
                }
            )
        }
    }
}

/**
 * The pencil, opened into what it can start: Material 3 Expressive's FAB
 * menu. A toggle FAB whose pencil turns to a close mark, and the choices
 * rising from it — where they used to be three rows at the top of a sheet
 * that opened first, which was one tap and one sheet too many for anything
 * but a message.
 *
 * Back closes it, as it closes every other thing that opens over the list.
 * The semantics are the sample's: a screen reader hears one toggle with its
 * state, then the items.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposeFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onNewMessage: () -> Unit,
    onNewGroup: () -> Unit,
    onNewChannel: () -> Unit,
    onJoinLink: () -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        Triple(Symbols.Edit, tr("New message", "Новое сообщение"), onNewMessage),
        Triple(Symbols.Group, tr("New group", "Новая группа"), onNewGroup),
        Triple(Symbols.Campaign, tr("New channel", "Новый канал"), onNewChannel),
        Triple(Symbols.Link, tr("Join with a link", "Вступить по ссылке"), onJoinLink)
    )
    val glass = LocalChatGlass.current
    if (glass != null) {
        glass.GlassFabMenu(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            // Match FloatingActionButtonMenu's insets inside Scaffold's FAB slot.
            modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            fabSize = GlassFabSize.Baseline,
            reduceMotion = LocalReduceMotion.current,
            fabIcon = { progress ->
                Icon(
                    if (progress() > 0.5f) Symbols.Close else Symbols.Edit,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        ) {
            items.forEach { (icon, label, action) ->
                GlassFabMenuItem(
                    onClick = { onExpandedChange(false); action() },
                    icon = { Icon(icon, contentDescription = null) },
                    text = { Text(label) }
                )
            }
        }
        return
    }

    BackHandler(expanded) { onExpandedChange(false) }
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                modifier = Modifier.semantics {
                    traversalIndex = -1f
                    stateDescription = if (expanded) tr("Expanded", "Развёрнуто") else tr("Collapsed", "Свёрнуто")
                    // "Compose" still, so it is found by the name it has
                    // always had.
                    contentDescription = tr("Compose", "Написать")
                }
            ) {
                val icon by remember {
                    derivedStateOf { if (checkedProgress > 0.5f) Symbols.Close else Symbols.Edit }
                }
                Icon(
                    painter = rememberVectorPainter(icon),
                    contentDescription = null,
                    modifier = Modifier.animateIcon({ checkedProgress })
                )
            }
        }
    ) {
        items.forEach { (icon, label, action) ->
            FloatingActionButtonMenuItem(
                onClick = {
                    onExpandedChange(false)
                    action()
                },
                icon = { Icon(icon, contentDescription = null) },
                text = { Text(label) }
            )
        }
    }
}

/**
 * Who to start a conversation with.
 *
 * A `ModalBottomSheet` rather than a screen: picking one name is a step on the
 * way somewhere, and a screen would put a back stack entry between the chat
 * list and the conversation that opens.
 *
 * Contacts, not everyone ever spoken to — the chat list already is the second,
 * and this button exists as the alternative to scrolling it.
 */
// Both opt-ins: ModalBottomSheet is ExperimentalMaterial3Api and
// LoadingIndicator is Expressive, which are separate annotations and separate
// mistakes to make.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContactPickerSheet(
    compose: ComposeState,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // Rows take the sheet's tone rather than painting their own: a
        // ListItem defaults to `surface`, a sheet is `surfaceContainerLow`,
        // and the difference reads as pale slabs with seams between them.
        val sheetRow = ListItemDefaults.colors(containerColor = Color.Transparent)
        Text(
            tr("New message", "Новое сообщение"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
        )
        // Only people. A group, a channel and a link are the FAB menu's
        // other items, one step earlier — see ComposeFabMenu.
        when {
            compose.isLoading && compose.contacts.isEmpty() -> {
                // The stock Expressive indicator rather than a spinner drawn
                // here, for the reason ROADMAP.md gives about the last one.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator()
                }
            }
            compose.contacts.isEmpty() -> {
                ListItem(
                    headlineContent = { Text(tr("No contacts", "Нет контактов")) },
                    supportingContent = {
                        Text(tr("Nobody in this account's contact list to write to yet", "В контактах этого аккаунта пока никого нет"))
                    },
                    colors = sheetRow
                )
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(compose.contacts, key = { it.id }) { person ->
                        ListItem(
                            colors = sheetRow,
                            headlineContent = { Text(person.displayName) },
                            supportingContent = person.username?.let { name ->
                                { Text("@$name") }
                            },
                            leadingContent = {
                                AvatarBubble(
                                    title = person.displayName,
                                    seed = person.avatarColor,
                                    shape = personShape(person.avatarColor),
                                    photoPath = person.photoPath
                                )
                            },
                            modifier = Modifier.clickable { onPick(person.id) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The way into the archive.
 *
 * A `ListItem` on the same container as a chat row, because it is one more
 * thing in the same list and dressing it differently would make it look like
 * a setting. Its own shape rather than a segmented one: it is a run of a
 * single row, and it belongs to no group.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArchiveEntryRow(
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        modifier = modifier,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        // In a circle the size of an avatar, as Telegram draws it: a bare
        // icon left "Archived" starting a good way left of every chat's
        // name under it.
        leadingContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
            ) {
                Icon(
                    Symbols.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        },
        supportingContent = { Text(summary) },
        content = { Text(tr("Archived", "Архив"), fontWeight = FontWeight.Bold) }
    )
}

/**
 * Contacts' birthdays over the chat list: a cake on the tertiary container —
 * the role Material keeps for an accent that stands apart from the rest —
 * who it is, and a cross that puts it away until tomorrow.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BirthdayCardRow(
    card: com.telegramyou.app.telegram.model.BirthdayCard,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        modifier = modifier,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        ),
        leadingContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.tertiary, CircleShape)
            ) {
                Icon(Symbols.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary)
            }
        },
        supportingContent = {
            Text(
                if (card.isToday) tr("Tap to wish them a happy one", "Нажмите, чтобы поздравить") else tr("Tap to write to them", "Нажмите, чтобы написать"),
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        },
        trailingContent = {
            IconButton(onClick = onDismiss) {
                Icon(
                    Symbols.Close,
                    contentDescription = tr("Hide birthdays", "Скрыть дни рождения"),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        },
        content = {
            Text(card.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    )
}

/** The chat panel's outline: rounded where it meets the header. */
private val PanelShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** How many rows from the end a chat list asks for its next page. */
private const val LOAD_MORE_AHEAD = 8

/** How far a tab's content grows into place as it fades in. */
private const val FADE_THROUGH_SCALE = 0.92f

/** The Settings title with its bar open, and folded — see HomeScreen's top bar. */

/** A dropdown menu's way out, and a frame to spare, before the theme turns. */
private const val MENU_EXIT_MILLIS = 120L
