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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    feedPosition: Int = 0,
    live: Boolean = false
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
    val compactFeed = feed && with(androidx.compose.ui.platform.LocalDensity.current) {
        fontScale > 1.15f || androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width < 360.dp.roundToPx()
    }
    val diameter = if (feed) feedDiameter(chat, feedPosition).coerceAtMost(if (compactFeed) 104 else 152) else 52
    val illustrated = feed && diameter >= 132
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
                size = diameter.dp,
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
            val parts: @Composable () -> Unit = {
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
            if (feed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { parts() }
            } else {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) { parts() }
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
                        illustrated -> MaterialTheme.typography.headlineSmall
                        feed -> MaterialTheme.typography.titleLarge
                        else -> androidx.compose.material3.LocalTextStyle.current
                    },
                    fontWeight = if (feed) FontWeight.SemiBold else FontWeight.Bold,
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
                avatar, title, metadata, preview, feedPosition, cover, live && !menuOpen && !chat.isTyping && (!compactFeed || cover != null)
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

// Keep sizes stable while typing and give neighbouring chats different silhouettes.
internal fun feedDiameter(chat: ChatPreview, position: Int): Int = when {
    chat.draft.isNotBlank() || chat.isSavedMessages -> 88
    position % 5 == 0 -> 152
    position % 5 == 2 -> 136
    position % 5 == 4 -> 112
    chat.feedPreview?.photoPath != null -> 104
    else -> 80
}

internal fun liveFeedCandidate(chat: ChatPreview, position: Int): Boolean {
    if (chat.draft.isNotBlank() || chat.isSavedMessages || chat.isTyping) return false
    val message = chat.feedPreview?.excerpt ?: chat.lastMessage
    return chat.feedPreview?.photoPath != null ||
        (feedDiameter(chat, position) >= 132 && message.isNotBlank() && message.length <= 32)
}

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
    position: Int,
    cover: String?,
    live: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val inside = live && liveFeedCandidate(chat, position)
    val progress by androidx.compose.animation.core.animateFloatAsState(
        if (inside) 1f else 0f, androidx.compose.animation.core.tween(420), label = "liveChat"
    )
    val bubble: @Composable () -> Unit = {
        Box {
            // Start the shared typing morph from the circular resting shape.
            androidx.compose.runtime.CompositionLocalProvider(LocalShapedAvatars provides false) {
                avatar()
            }
            // The original avatar owns taps and long presses throughout the transition.
            if (!chat.isTyping && progress > 0f) {
                Box(Modifier.matchParentSize().graphicsLayer {
                    alpha = progress
                    scaleX = .84f + .16f * progress
                    scaleY = scaleX
                    translationY = size.height * .08f * (1f - progress)
                }.clip(CircleShape).background(colors.primaryContainer).clearAndSetSemantics {},
                    contentAlignment = Alignment.Center) {
                    if (cover != null) {
                        coil3.compose.AsyncImage(
                            model = java.io.File(cover), contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(chat.feedPreview?.excerpt ?: chat.lastMessage,
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                            color = colors.onPrimaryContainer, modifier = Modifier.padding(18.dp))
                    }
                }
            }
        }
    }
    val right = position % 2 == 1
    androidx.compose.material3.Surface(
        color = if (selected) colors.secondaryContainer else colors.surface,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected }
            .clip(MaterialTheme.shapes.extraLarge)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (!right) bubble()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                title()
                metadata()
                androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.bodyLarge) {
                    Box(Modifier.graphicsLayer {
                        alpha = if (cover == null && !chat.isTyping) 1f - progress else 1f
                    }) {
                        if (chat.isTyping) {
                            Text(chat.draft.ifBlank { chat.feedPreview?.excerpt ?: chat.lastMessage },
                                maxLines = if (chat.draft.isNotBlank()) 1 else if (chat.isChannel) 5 else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {}.alpha(0f))
                        }
                        preview()
                    }
                }
                if (cover != null) {
                    coil3.compose.AsyncImage(
                        model = java.io.File(cover), contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(if ((chat.feedPreview?.aspectRatio ?: 1f) > 1.6f) 72.dp else 56.dp)
                            .graphicsLayer { alpha = 1f - progress }.clip(CircleShape)
                    )
                }
            }
            if (right) bubble()
        }
    }
}
