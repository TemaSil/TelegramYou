package com.telegramyou.app.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.telegramyou.app.i18n.tr
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.EntityType
import com.telegramyou.app.telegram.model.MessageContentType
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.components.personShape
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.ui.theme.ChatColors

/** Render cached history without mounting ChatScreen or starting its read receipts. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChatPeek(
    chat: ChatPreview,
    messages: List<ChatMessage>?,
    onRetry: (() -> Unit)?,
    useChatColors: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ChatColors(chat, useChatColors) {
            Surface(
                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(.94f).fillMaxHeight(.74f),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 12.dp
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarBubble(
                            title = chat.title, seed = chat.avatarColor, size = 40.dp,
                            shape = personShape(chat.avatarColor), photoPath = chat.photoPath,
                            savedMessages = chat.isSavedMessages
                        )
                        Text(
                            chat.title,
                            Modifier.weight(1f)
                                .clickable(onClickLabel = tr("Open chat", "Открыть чат"), onClick = onOpen)
                                .padding(vertical = 12.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Symbols.Close, contentDescription = tr("Close", "Закрыть"))
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxWidth().chatWallpaper(LocalChatStyle.current.wallpaper),
                        contentAlignment = Alignment.Center
                    ) {
                        ConversationBackgroundLayer(chat, allowDownload = false)
                        when {
                            onRetry != null -> androidx.compose.material3.TextButton(onClick = onRetry) {
                                Text(tr("Preview unavailable. Retry", "Не удалось открыть предпросмотр. Повторить"))
                            }
                            messages == null -> LoadingIndicator()
                            messages.isEmpty() -> Text(tr("No cached messages", "Нет сохранённых на устройстве сообщений"))
                            else -> PeekHistory(messages, chat.isGroup)
                        }
                    }
                    FilledTonalButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(tr("Open chat", "Открыть чат"))
                    }
                }
            }
        }
    }
}

@Composable
private fun PeekHistory(messages: List<ChatMessage>, group: Boolean) {
    val spoiler = tr("Spoiler", "Спойлер")
    val rows = remember(messages, spoiler) {
        messages.map { m ->
            when {
                m.hasSpoiler || m.entities.any { it.type == EntityType.Spoiler } ->
                    ChatMessage(m.id, m.chatId, spoiler, m.isOutgoing, m.timeLabel, m.date, m.senderName, m.senderId)
                // Keep thumbnails but never start inline players in a peek.
                m.contentType == MessageContentType.Animation || m.contentType == MessageContentType.VideoNote ->
                    m.copy(video = m.video?.copy(path = null))
                else -> m
            }
        }
    }
    val albums = remember(rows) { mediaAlbumsByMessage(rows) }
    val visible = remember(rows) {
        rows.filter { message ->
            val album = albums[message.id]
            album == null || album.first().id == message.id
        }.asReversed()
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
        contentPadding = PaddingValues(16.dp)
    ) {
        itemsIndexed(visible, key = { _, m -> m.id }) { index, m ->
            val previous = visible.getOrNull(index + 1)
            val next = visible.getOrNull(index - 1)
            Column {
                if (startsNewDay(previous, m)) DaySeparator(m.date)
                Box(Modifier.fillMaxWidth().clearAndSetSemantics {
                    contentDescription = listOfNotNull(m.senderName, m.text, m.timeLabel).joinToString(", ")
                }) {
                    StyledMessage(outgoing = m.isOutgoing) {
                        MessageBubble(
                            message = m, album = albums[m.id], showAvatar = group,
                            isFirstInRun = endsRun(previous, m), isLastInRun = endsRun(m, next),
                            onCopy = {}, onReply = null, onJumpToMessage = {}, onEdit = {}, onDelete = {},
                            onReact = {}, onReactionToggled = {}, onReactionHeld = {},
                            isSelected = false, isSelecting = false, onSelect = {},
                            voiceState = VoiceState.Idle, voiceProgress = 0f, onVoiceToggled = {}, onVoiceSeek = {},
                            onPhotoVisible = {}, onPhotoOpened = {}, onVideoOpened = {}, transfers = emptyMap()
                        )
                    }
                    // Hit-test this sibling instead of links, menus or playback controls.
                    // Leave motion unconsumed for the scrolling parent.
                    Box(Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    })
                }
            }
        }
    }
}
