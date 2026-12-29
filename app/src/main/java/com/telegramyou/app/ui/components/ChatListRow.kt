package com.telegramyou.app.ui.components

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.ui.chat.typingLabel
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.telegram.model.LastMessageStatus
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import com.telegramyou.app.ui.glass.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import com.telegramyou.app.ui.avatars.avatarShapeIndex
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.chatRemovalOf

/**
 * One chat in the list.
 *
 * A [SegmentedListItem], not a hand-built Row. The first version laid out its
 * own paddings, heights and text styles and then switched Material's press
 * feedback off with `indication = null` — so a row lit up nowhere on touch.
 * The component brings the spec's metrics and the ripple back,
 * `segmentedColors` gives the run its container tone, and `onLongClick` is
 * carried by the component itself, so the mute menu needs no
 * `combinedClickable` around it.
 *
 * `ListItemDefaults.segmentedShapes(index, count)` gives the run its corners —
 * each row its own rounded container, with the panel behind showing through
 * between them. That panel is drawn by the list, not by the row: see
 * HomeScreen.
 */
/**
 * Appearance → Two-line previews: the last message gets a second line in
 * the chat list. Provided at the root, like the avatar shapes, so every
 * list of chats — the main one, the archive, search — follows it.
 */
val LocalTwoLinePreviews = staticCompositionLocalOf { false }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatListRow(
    chat: ChatPreview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPreview: (() -> Unit)? = null,
    /**
     * Where this row sits in its run and how long the run is. Material turns
     * the pair into corners; a row on its own (the default) keeps all four.
     */
    index: Int = 0,
    count: Int = 1,
    /**
     * Whether the avatar takes a shape from Material's library.
     *
     * The same seed as its colour, so a person is the same shape in every
     * list they appear in — which is the argument for the shape library in
     * the first place. Off, they are all circles, which is what every other
     * messenger looks like and is somebody's preference.
     */
    shapedAvatar: Boolean = true,
    onMutedChange: ((Boolean) -> Unit)? = null,
    /** Pin or unpin. Null where the row is not the chat list's own. */
    onPinnedChange: ((Boolean) -> Unit)? = null,
    /**
     * Renames the right-swipe, which the archive uses to say Unarchive.
     *
     * A label rather than a second callback: the gesture and its wiring
     * are the same, only what it means to that screen differs, and two
     * callbacks would let a caller set one without the other.
     */
    swipeStartLabel: String? = null,
    /** Clear the unread badge without opening the chat. */
    onMarkRead: (() -> Unit)? = null,
    /** Move into the archive, or back out. */
    onArchivedChange: ((Boolean) -> Unit)? = null,
    /**
     * Asks to empty the chat, or to take it away — delete or leave, by what
     * the chat is (see chatRemovalOf). Asks, because both are for good: the
     * list confirms before anything happens.
     */
    onClearHistory: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    /**
     * Whether a sideways drag on the row is the row's own.
     *
     * Off where the list sits in a pager — the chat list with folders — and
     * the same drag means "next folder". Not both: one gesture with two
     * meanings is decided by which way the finger happens to wobble first.
     * Everything the swipes did is in the long-press menu as well, so turning
     * them off takes a shortcut away and nothing else.
     */
    swipeActions: Boolean = true,
    /**
     * The chat open in the pane beside the list (2.8), shown in Material's
     * selected colour — the row the conversation on the right belongs to.
     */
    selected: Boolean = false,
    feed: Boolean = false,
    feedPosition: Int = 0
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)

    // Actions, not deletions, so confirmValueChange does the work and then
    // refuses the change: the row springs back and redraws from whatever the
    // client says next. Letting it dismiss would take the row off a list it is
    // still a member of and put it back a moment later when the flow updates,
    // which is a flicker rather than a result.
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onPinnedChange?.invoke(!chat.isPinned)
                SwipeToDismissBoxValue.EndToStart -> onMutedChange?.invoke(!chat.isMuted)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        }
    )

    val cover = if (feed && chat.draft.isBlank()) chat.feedPreview?.photoPath else null
    val feedLead = feed && feedPosition == 0
    val composition = when {
        feedLead -> FeedLayout.Cover
        !feed -> FeedLayout.Inline
        else -> when (feedPosition % 6) {
            1, 4 -> FeedLayout.Inline
            2, 0 -> FeedLayout.Portrait
            3 -> if (cover != null) FeedLayout.Panorama else FeedLayout.Quote
            else -> if (cover != null) FeedLayout.Cover else FeedLayout.Quote
        }
    }
    val illustrated = composition == FeedLayout.Cover
    val row: @Composable () -> Unit = {
        val avatar: @Composable () -> Unit = {
            AvatarBubble(
                title = chat.title,
                modifier = if (onPreview == null) Modifier else Modifier.semantics {
                    contentDescription = tr("Preview ${chat.title}", "Предпросмотр: ${chat.title}")
                }.combinedClickable(
                    onClick = onClick,
                    onLongClickLabel = tr("Preview without reading", "Посмотреть без прочтения"),
                    onLongClick = onPreview
                ),
                seed = chat.avatarColor,
                size = if (illustrated) 76.dp else if (feed) 64.dp else 52.dp,
                shape = if (shapedAvatar && !feed) {
                    materialShapeAt(avatarShapeIndex(chat.avatarColor, SHAPE_COUNT))
                } else {
                    CircleShape
                },
                showOnline = chat.isOnline && !chat.isChannel && !chat.isGroup,
                typing = chat.isTyping,
                photoPath = chat.photoPath,
                savedMessages = chat.isSavedMessages
            )
        }
        val preview: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // What every Telegram client does while someone writes:
                // the preview gives way to the fact of it.
                if (chat.isTyping) {
                    Text(
                        // Who, in a group (2.1): "Lina is typing…".
                        text = typingLabel(chat.typingNames) + "…",
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (chat.draft.isNotBlank()) {
                    // As Telegram marks it: the word in the error colour,
                    // then what was left unsent, in place of the last
                    // message — it is what this chat is waiting on.
                    val mark = MaterialTheme.colorScheme.error
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = mark)) { append(tr("Draft: ", "Черновик: ")) }
                            append(chat.draft.lineSequence().first())
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = if (feed) chat.feedPreview?.excerpt ?: chat.lastMessage else chat.lastMessage,
                        maxLines = if (feed) { if (chat.isChannel) 5 else 3 } else if (LocalTwoLinePreviews.current) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val metadata: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Our own last message's ticks before the time, as the
                    // official client has them — the same icons as in the
                    // conversation: a clock on its way, one tick sent, two
                    // read (in the accent, so read is seen at a glance),
                    // the error mark if it was refused.
                    chat.lastMessageStatus?.let { status ->
                        Icon(
                            imageVector = when (status) {
                                LastMessageStatus.Sending -> Symbols.Schedule
                                LastMessageStatus.Sent -> Symbols.Done
                                LastMessageStatus.Read -> Symbols.DoneAll
                                LastMessageStatus.Failed -> Symbols.ErrorOutlineFilled
                            },
                            contentDescription = when (status) {
                                LastMessageStatus.Sending -> tr("Sending", "Отправляется")
                                LastMessageStatus.Sent -> tr("Sent", "Отправлено")
                                LastMessageStatus.Read -> tr("Read", "Прочитано")
                                LastMessageStatus.Failed -> tr("Not sent", "Не отправлено")
                            },
                            tint = when (status) {
                                LastMessageStatus.Read -> MaterialTheme.colorScheme.primary
                                LastMessageStatus.Failed -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(16.dp)
                        )
                    }
                    Text(
                        text = chat.timestampLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (chat.unreadCount > 0 && !chat.isMuted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (chat.unreadCount > 0) {
                    // A muted chat still counts, but must not shout:
                    // the badge drops to a surface colour rather than
                    // primary.
                    Badge(
                        containerColor = if (chat.isMuted) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (chat.isMuted) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ) {
                        Text(chat.unreadCount.toString())
                    }
                } else if (chat.isPinned) {
                    // Where Telegram keeps it: in the corner, in the
                    // badge's place. Before the preview text it read as
                    // though the last message were the pinned one.
                    Icon(
                        Symbols.PushPinFilled,
                        contentDescription = tr("Pinned", "Закреплён"),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        val title: @Composable () -> Unit = {
            // Muted is a state of the chat, so it sits with the chat's
            // name, as in every Telegram client — not in front of the
            // last message, which it says nothing about.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.title,
                    style = when {
                        feedLead -> MaterialTheme.typography.displaySmall.copy(
                            fontSize = if (chat.title.length <= 12) 48.sp else 36.sp,
                            lineHeight = if (chat.title.length <= 12) 46.sp else 37.sp,
                            letterSpacing = (-1.4).sp
                        )
                        illustrated -> MaterialTheme.typography.headlineLarge
                        feed -> MaterialTheme.typography.headlineSmall
                        else -> androidx.compose.material3.LocalTextStyle.current
                    },
                    fontWeight = if (illustrated) FontWeight.Black else FontWeight.Bold,
                    maxLines = if (feed) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (chat.isMuted) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Symbols.VolumeOff,
                        contentDescription = tr("Muted", "Без звука"),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (feed) {
            FeedCard(
                chat, selected, onClick, if (onMutedChange == null) null else ({ menuOpen = true }),
                avatar, title, metadata, preview, composition, cover
            )
        } else {
            SegmentedListItem(
                onClick = onClick,
                shapes = shapes,
                // Long press only where there is something to offer, so a row
                // without actions does not grow a menu with nothing in it.
                onLongClick = if (onMutedChange != null) {
                    { menuOpen = true }
                } else {
                    null
                },
                // One colour for every row, pinned or not. The pinned ones used
                // to be tinted, which was a second way of saying what their own
                // container already says — and it made the group look striped
                // rather than whole.
                colors = ListItemDefaults.segmentedColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }
                ),
                modifier = Modifier.semantics { this.selected = selected },
                leadingContent = { avatar() },
                supportingContent = { preview() },
                trailingContent = { metadata() },
                content = { title() }
            )
        }
    }

    Box {
        if (swipeActions) {
            SwipeToDismissBox(
                state = swipe,
                modifier = modifier,
                // Only where there is something to do. A row that swipes open on
                // an action it cannot perform is a row that lies, and the search
                // results reuse this one.
                enableDismissFromStartToEnd = onPinnedChange != null,
                enableDismissFromEndToStart = onMutedChange != null,
                backgroundContent = {
                    SwipeAction(
                        direction = swipe.dismissDirection,
                        isPinned = chat.isPinned,
                        isMuted = chat.isMuted,
                        startLabel = swipeStartLabel,
                        shape = shapes.shape
                    )
                }
            ) {
                row()
            }
        } else {
            Box(modifier) { row() }
        }

        if (onMutedChange != null) {
            GlassDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                // Pinning was the right swipe's alone, which left it out of
                // reach wherever the swipe is off. The archive reuses that
                // callback to mean Unarchive and has its own words for it,
                // so the entry is the main list's only.
                if (onPinnedChange != null && swipeStartLabel == null) {
                    DropdownMenuItem(
                        text = { Text(if (chat.isPinned) tr("Unpin", "Открепить") else tr("Pin", "Закрепить")) },
                        leadingIcon = {
                            Icon(Symbols.PushPinFilled, contentDescription = null)
                        },
                        onClick = {
                            onPinnedChange(!chat.isPinned)
                            menuOpen = false
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (chat.isMuted) tr("Unmute", "Включить звук") else tr("Mute", "Выключить звук")) },
                    leadingIcon = {
                        Icon(
                            if (chat.isMuted) Symbols.NotificationsActive
                            else Symbols.NotificationsOff,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        // The opposite of what is drawn, not of what the server
                        // last said: the row the finger is on is the one the
                        // person means.
                        onMutedChange(!chat.isMuted)
                        menuOpen = false
                    }
                )
                if (onArchivedChange != null) {
                    // In the menu, not on a third swipe direction: there are
                    // two, and both are already spoken for.
                    DropdownMenuItem(
                        text = { Text(if (chat.isArchived) tr("Unarchive", "Вернуть из архива") else tr("Archive", "В архив")) },
                        leadingIcon = {
                            Icon(
                                if (chat.isArchived) Symbols.Unarchive
                                else Symbols.Archive,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            onArchivedChange(!chat.isArchived)
                            menuOpen = false
                        }
                    )
                }
                if (onMarkRead != null && chat.unreadCount > 0) {
                    // In the menu rather than on a third swipe direction, which
                    // there is no room for, and hidden when there is nothing to
                    // clear — an entry that would do nothing is worse than none.
                    DropdownMenuItem(
                        text = { Text(tr("Mark as read", "Прочитано")) },
                        leadingIcon = {
                            Icon(Symbols.MarkChatRead, contentDescription = null)
                        },
                        onClick = {
                            onMarkRead()
                            menuOpen = false
                        }
                    )
                }
                // Last, and the removal in the error colour: the two entries
                // here that cannot be taken back, below everything that can.
                val removal = chatRemovalOf(chat)
                // A local, so it smart-casts: the model is in another module.
                val removeLabel = removal.removeLabel
                if (onClearHistory != null && removal.canClearHistory) {
                    DropdownMenuItem(
                        text = { Text(tr("Clear history", "Очистить историю")) },
                        leadingIcon = { Icon(Symbols.DeleteSweep, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onClearHistory()
                        }
                    )
                }
                if (onRemove != null && removeLabel != null) {
                    DropdownMenuItem(
                        text = { Text(removeLabel) },
                        leadingIcon = {
                            Icon(
                                if (removal.leaves) Symbols.Logout else Symbols.Delete,
                                contentDescription = null
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error
                        ),
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

/**
 * What shows behind a row being swiped.
 *
 * Takes the row's own shape so the colour appears inside the same rounded
 * container rather than as a rectangle poking out from under it, and the icon
 * sits on the side the finger came from — which is what says the gesture is
 * going to do something rather than move the row somewhere.
 */
@Composable
private fun SwipeAction(
    direction: SwipeToDismissBoxValue,
    isPinned: Boolean,
    isMuted: Boolean,
    startLabel: String?,
    shape: Shape
) {
    val settled = direction == SwipeToDismissBoxValue.Settled
    // Animated, so the colour arrives with the gesture rather than appearing
    // the instant a finger moves. The effects spring, because this is a colour
    // and not a position.
    val container by animateColorAsState(
        targetValue = when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.tertiaryContainer
            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.secondaryContainer
            SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "swipeBackground"
    )
    val content = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(container)
            .padding(horizontal = 24.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
            Alignment.CenterStart
        } else {
            Alignment.CenterEnd
        }
    ) {
        if (settled) return@Box
        val icon: ImageVector
        val label: String
        if (direction == SwipeToDismissBoxValue.StartToEnd) {
            // The archive renames this one, and renaming it changes the icon
            // too: a pin over "Unarchive" would say the opposite of the word.
            icon = if (startLabel == null) Symbols.PushPinFilled else Symbols.Unarchive
            label = startLabel ?: if (isPinned) tr("Unpin", "Открепить") else tr("Pin", "Закрепить")
        } else {
            icon = if (isMuted) Symbols.NotificationsActive
            else Symbols.NotificationsOff
            label = if (isMuted) tr("Unmute", "Включить звук") else tr("Mute", "Выключить звук")
        }
        Icon(icon, contentDescription = label, tint = content)
    }
}

private enum class FeedLayout { Cover, Inline, Portrait, Quote, Panorama }

/** Keep the same actions, avatar morph, draft priority and receipt semantics as the list. */
@Composable
private fun FeedCard(
    chat: ChatPreview,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    avatar: @Composable () -> Unit,
    title: @Composable () -> Unit,
    metadata: @Composable () -> Unit,
    preview: @Composable () -> Unit,
    composition: FeedLayout,
    cover: String?
) {
    val colors = MaterialTheme.colorScheme
    val illustrated = composition == FeedLayout.Cover
    val portrait = composition == FeedLayout.Portrait
    val quote = composition == FeedLayout.Quote
    val shape = when {
        selected -> MaterialTheme.shapes.extraLarge
        quote -> androidx.compose.foundation.shape.RoundedCornerShape(32.dp, 32.dp, 32.dp, 6.dp)
        else -> androidx.compose.ui.graphics.RectangleShape
    }
    androidx.compose.material3.Surface(
        color = when {
            selected -> colors.secondaryContainer
            quote -> colors.surfaceContainerHigh
            else -> colors.surface
        },
        shape = shape,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected }
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(Modifier.padding(horizontal = if (quote) 20.dp else 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!illustrated && !portrait) avatar()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    title()
                    if (illustrated || portrait) metadata()
                }
                if (illustrated) {
                    // The entire spread opens the chat. Keep one accessibility action.
                    Box(Modifier.widthIn(max = 340.dp).fillMaxWidth(.29f).aspectRatio(1f)
                        .background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Symbols.ArrowUpward, null, Modifier.size(32.dp).rotate(45f), tint = colors.onPrimary)
                    }
                } else if (portrait) avatar() else metadata()
            }
            if (cover != null && !illustrated) {
                val imageShape = when (composition) {
                    FeedLayout.Panorama -> CircleShape
                    FeedLayout.Portrait -> androidx.compose.foundation.shape.RoundedCornerShape(64.dp, 10.dp, 64.dp, 10.dp)
                    else -> MaterialTheme.shapes.extraLarge
                }
                coil3.compose.AsyncImage(
                    model = java.io.File(cover), contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(when (composition) {
                        FeedLayout.Portrait -> 1.25f
                        FeedLayout.Panorama -> 2.2f
                        else -> 1.7f
                    }).clip(imageShape)
                )
            }
            val typography = MaterialTheme.typography
            androidx.compose.material3.ProvideTextStyle(
                when {
                    quote -> typography.titleLarge
                    portrait -> typography.titleMedium
                    chat.isChannel -> typography.titleMedium
                    else -> typography.bodyLarge
                }
            ) {
                // Reserve the excerpt's height while typing so later cards don't jump.
                Box {
                    if (chat.isTyping) {
                        Text(
                            chat.draft.ifBlank { chat.feedPreview?.excerpt ?: chat.lastMessage },
                            maxLines = if (chat.draft.isNotBlank()) 1 else if (chat.isChannel) 5 else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics {}.alpha(0f)
                        )
                    }
                    preview()
                }
            }
            if (illustrated) {
                Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 400.dp)
                    .fillMaxWidth().aspectRatio(1f)) {
                    FeedCover(chat, cover)
                    Box(Modifier.align(Alignment.TopStart)) { avatar() }
                    Box(Modifier.align(Alignment.BottomEnd).fillMaxWidth(.24f).aspectRatio(1f)
                        .background(colors.tertiaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(
                            when {
                                chat.isSavedMessages -> Symbols.BookmarkFilled
                                chat.isChannel -> Symbols.CampaignFilled
                                chat.isGroup -> Symbols.ForumFilled
                                else -> Symbols.ChatFilled
                            },
                            null, Modifier.size(28.dp), tint = colors.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}

// Two semicircles joined on the diagonal. Clip the image so its horizon stays level.
private val FeedCapsule = GenericShape { size, _ ->
    val d = size.minDimension
    val r = .35f * d
    val far = d - r
    val delta = r * .70710678f
    moveTo(r - delta, far - delta)
    lineTo(far - delta, r - delta)
    arcTo(androidx.compose.ui.geometry.Rect(far - r, 0f, d, 2 * r), 225f, 180f, false)
    lineTo(r + delta, far + delta)
    arcTo(androidx.compose.ui.geometry.Rect(0f, far - r, 2 * r, d), 45f, 180f, false)
    close()
}

@Composable
private fun FeedCover(chat: ChatPreview, cover: String?) {
    val (base, ink) = avatarTones(chat.avatarColor)
    Box(Modifier.fillMaxSize().clip(FeedCapsule).background(base), contentAlignment = Alignment.Center) {
        // Keep a recognisable cover for chats without a downloaded image.
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension
            for (i in 1..5) {
                drawCircle(
                    color = ink.copy(alpha = .14f),
                    radius = radius * (.26f + i * .065f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(radius * .025f)
                )
            }
        }
        Text(
            com.telegramyou.app.notifications.avatarInitials(chat.title),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Black,
            fontSize = 76.sp, lineHeight = 82.sp, maxLines = 1,
            color = ink,
            modifier = Modifier.clearAndSetSemantics {}
        )
        (cover ?: chat.photoPath)?.let { path ->
            coil3.compose.AsyncImage(
                model = java.io.File(path), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
