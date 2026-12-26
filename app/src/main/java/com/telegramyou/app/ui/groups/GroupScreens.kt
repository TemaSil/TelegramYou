package com.telegramyou.app.ui.groups

import com.telegramyou.app.i18n.tr

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.telegramyou.app.ui.glass.GlassDropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.telegramyou.app.telegram.model.ADMIN_TITLE_MAX
import com.telegramyou.app.telegram.model.AdminRight
import com.telegramyou.app.telegram.model.AdminRights
import com.telegramyou.app.telegram.model.ForumTopic
import com.telegramyou.app.telegram.model.JoinRequest
import com.telegramyou.app.telegram.model.MemberRole
import com.telegramyou.app.telegram.model.TopicAction
import com.telegramyou.app.telegram.model.topicActions
import com.telegramyou.app.telegram.model.GroupMember
import com.telegramyou.app.telegram.model.GroupPermission
import com.telegramyou.app.telegram.model.InviteLink
import com.telegramyou.app.telegram.model.LinkExpiry
import com.telegramyou.app.telegram.model.LinkLimit
import com.telegramyou.app.telegram.model.MemberAction
import com.telegramyou.app.telegram.model.inviteLinkSummary
import com.telegramyou.app.telegram.model.memberRoleLabel
import com.telegramyou.app.ui.common.rememberTextCopier
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.components.personShape
import com.telegramyou.app.ui.format.chatListTimeLabel
import com.telegramyou.app.ui.icons.Symbols
import java.time.ZoneId
import kotlinx.coroutines.launch

/** A screen's one-off lines — done, or refused — said in its snackbar. */
@Composable
private fun Announce(
    host: SnackbarHostState,
    notice: String?,
    error: String?,
    onNoticeShown: () -> Unit,
    onErrorShown: () -> Unit
) {
    notice?.let { message ->
        LaunchedEffect(message) {
            host.showSnackbar(message)
            onNoticeShown()
        }
    }
    error?.let { message ->
        LaunchedEffect(message) {
            host.showSnackbar(message)
            onErrorShown()
        }
    }
}

/** A screen of the group's, with the stock bar and a back arrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    host: SnackbarHostState,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        snackbarHost = { SnackbarHost(host) },
        floatingActionButton = floatingActionButton,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Symbols.ArrowBack, contentDescription = tr("Back", "Назад")) }
                }
            )
        },
        content = content
    )
}

/** Material's loading indicator, centred, for a list that has not arrived. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Loading(padding: PaddingValues) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center
    ) { LoadingIndicator() }
}

/**
 * What members may do: one switch each, as the official client and every
 * Android settings screen have it — `ListItem`s with a `Switch`, each
 * saved as it is flipped.
 */
@Composable
fun GroupPermissionsScreen(
    state: GroupUiState,
    onBack: () -> Unit,
    onChange: (GroupPermission, Boolean) -> Unit,
    onErrorShown: () -> Unit
) {
    val host = remember { SnackbarHostState() }
    Announce(host, null, state.errorMessage, {}, onErrorShown)
    GroupScaffold(tr("Permissions", "Разрешения"), state.title, onBack, host) { padding ->
        val management = state.management ?: return@GroupScaffold Loading(padding)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                Text(
                    tr("What members can do", "Что могут участники"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                )
            }
            items(GroupPermission.shownFor(management.isForum)) { permission ->
                val on = permission.isOn(management.permissions)
                ListItem(
                    headlineContent = { Text(permission.label) },
                    trailingContent = {
                        Switch(checked = on, onCheckedChange = { onChange(permission, it) })
                    },
                    modifier = Modifier.clickable { onChange(permission, !on) }
                )
            }
            item {
                Text(
                    tr("Admins can always do all of these.", "Админы могут всё это всегда."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

/**
 * A group member as a row the group's admin can act on: their standing
 * beside the name, and a menu of what may be done to them — Material's
 * `DropdownMenu` from a trailing icon button, only where there is anything.
 */
@Composable
fun ManagedMemberRow(
    member: GroupMember,
    actions: List<MemberAction>,
    onClick: () -> Unit,
    onAction: (MemberAction) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(member.user.displayName) },
        supportingContent = member.user.username
            ?.takeIf { it.isNotBlank() }
            ?.let { handle -> { Text("@$handle") } },
        leadingContent = {
            AvatarBubble(
                title = member.user.displayName,
                seed = member.user.avatarColor,
                size = 40.dp,
                shape = personShape(member.user.avatarColor),
                photoPath = member.user.photoPath
            )
        },
        trailingContent = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    memberRoleLabel(member)?.let { role ->
                        Text(
                            role,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (actions.isNotEmpty()) {
                        IconButton(onClick = { menu = true }) {
                            Icon(Symbols.MoreVert, contentDescription = tr("Manage ${member.user.displayName}", "Управлять: ${member.user.displayName}"))
                        }
                    }
                }
                GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    actions.forEach { action ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    action.label,
                                    color = if (action == MemberAction.Remove) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        Color.Unspecified
                                    }
                                )
                            },
                            onClick = {
                                menu = false
                                onAction(action)
                            }
                        )
                    }
                }
            }
        }
    )
}

/** "Remove Nadia from the group?" — asked before it is done. */
@Composable
fun RemoveMemberDialog(member: GroupMember, groupTitle: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Symbols.Logout, contentDescription = null) },
        title = { Text(tr("Remove ${member.user.displayName}?", "Удалить ${member.user.displayName}?")) },
        text = {
            Text(
                tr(
                    "They leave ${groupTitle.ifBlank { "the group" }}. They can be invited back.",
                    "Участник покинет ${groupTitle.ifBlank { "группу" }}. Его можно будет пригласить снова."
                )
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr("Remove", "Удалить")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Отмена")) } }
    )
}

/**
 * The group's invite links: the primary one and any made for a purpose —
 * named, lasting a while, for so many people — with who has joined through
 * each. Tapping one copies it; its menu shares or revokes it; New link
 * makes another.
 */
@Composable
fun InviteLinksScreen(
    state: GroupUiState,
    onBack: () -> Unit,
    onCreate: (String, LinkExpiry, LinkLimit, Boolean) -> Unit,
    onRevoke: (InviteLink) -> Unit,
    onNoticeShown: () -> Unit,
    onErrorShown: () -> Unit
) {
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copy = rememberTextCopier()
    val context = LocalContext.current
    var creating by rememberSaveable { mutableStateOf(false) }
    var revoking by remember { mutableStateOf<InviteLink?>(null) }
    Announce(host, state.notice, state.errorMessage, onNoticeShown, onErrorShown)

    if (creating) {
        NewLinkDialog(
            onDismiss = { creating = false },
            onCreate = { name, expiry, limit, asksFirst ->
                creating = false
                onCreate(name, expiry, limit, asksFirst)
            }
        )
    }
    revoking?.let { link ->
        AlertDialog(
            onDismissRequest = { revoking = null },
            icon = { Icon(Symbols.Link, contentDescription = null) },
            title = { Text(tr("Revoke the link?", "Отозвать ссылку?")) },
            text = { Text(tr("It stops working for anyone who has it. People who joined through it stay.", "Ссылка перестанет работать у всех. Вступившие по ней останутся.")) },
            confirmButton = {
                TextButton(onClick = {
                    revoking = null
                    onRevoke(link)
                }) { Text(tr("Revoke", "Отозвать")) }
            },
            dismissButton = { TextButton(onClick = { revoking = null }) { Text(tr("Cancel", "Отмена")) } }
        )
    }

    GroupScaffold(
        tr("Invite links", "Ссылки-приглашения"),
        state.title,
        onBack,
        host,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                // Named explicitly: the alpha's extended button publishes an
                // empty node otherwise — see ProxyScreen.
                modifier = Modifier.semantics { contentDescription = tr("New link", "Новая ссылка") },
                icon = { Icon(Symbols.Add, contentDescription = null) },
                text = { Text(tr("New link", "Новая ссылка")) }
            )
        }
    ) { padding ->
        val links = state.links ?: return@GroupScaffold Loading(padding)
        val now = System.currentTimeMillis() / 1000
        val (working, revoked) = links.partition { !it.isRevoked }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // Room under the last row for the button standing over it.
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            items(working, key = { it.link }) { link ->
                LinkRow(
                    link = link,
                    now = now,
                    onCopy = {
                        copy(link.link)
                        scope.launch { host.showSnackbar(tr("Link copied", "Ссылка скопирована")) }
                    },
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link.link)
                        context.startActivity(Intent.createChooser(send, tr("Share invite link", "Поделиться ссылкой-приглашением")))
                    },
                    onRevoke = { revoking = link }
                )
            }
            if (revoked.isNotEmpty()) {
                item(key = "revoked-heading") {
                    Text(
                        tr("Revoked", "Отозвана"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
                    )
                }
                items(revoked, key = { "revoked-" + it.link }) { link ->
                    ListItem(
                        headlineContent = {
                            Text(link.name.ifBlank { link.link.removePrefix("https://") }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = { Text(inviteLinkSummary(link, now)) },
                        leadingContent = { Icon(Symbols.Link, contentDescription = null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkRow(link: InviteLink, now: Long, onCopy: () -> Unit, onShare: () -> Unit, onRevoke: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val label = link.name.ifBlank { link.link.removePrefix("https://") }
    ListItem(
        modifier = Modifier.clickable(onClick = onCopy),
        overlineContent = if (link.isPrimary) {
            { Text(tr("Primary link", "Основная ссылка")) }
        } else {
            null
        },
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(inviteLinkSummary(link, now)) },
        leadingContent = { Icon(Symbols.Link, contentDescription = null) },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Symbols.MoreVert, contentDescription = tr("More for $label", "Ещё для $label"))
                }
                GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Copy", "Копировать")) },
                        leadingIcon = { Icon(Symbols.ContentCopy, contentDescription = null) },
                        onClick = {
                            menu = false
                            onCopy()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Share", "Поделиться")) },
                        leadingIcon = { Icon(Symbols.Share, contentDescription = null) },
                        onClick = {
                            menu = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Revoke", "Отозвать"), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(Symbols.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = {
                            menu = false
                            onRevoke()
                        }
                    )
                }
            }
        }
    )
}

/**
 * A new link: a name, how long it lasts and for how many — the two choices
 * as Material's segmented buttons, four stops each, which is what the
 * official client's sliders come down to.
 */
@Composable
private fun NewLinkDialog(onDismiss: () -> Unit, onCreate: (String, LinkExpiry, LinkLimit, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var expiry by rememberSaveable { mutableStateOf(LinkExpiry.Never) }
    var limit by rememberSaveable { mutableStateOf(LinkLimit.Unlimited) }
    var asksFirst by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Symbols.Link, contentDescription = null) },
        title = { Text(tr("New invite link", "Новая ссылка-приглашение")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Name (optional)", "Название (необязательно)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(tr("Lasts", "Срок"), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    LinkExpiry.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = expiry == option,
                            onClick = { expiry = option },
                            shape = SegmentedButtonDefaults.itemShape(index, LinkExpiry.entries.size),
                            icon = {}
                        ) { Text(option.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                // Asking first and a head count do not go together: Telegram
                // refuses a limit on a link an admin approves.
                ListItem(
                    headlineContent = { Text(tr("Admins approve new members", "Админы одобряют новых участников")) },
                    trailingContent = { Switch(checked = asksFirst, onCheckedChange = { asksFirst = it }) },
                    // The dialog's own tone, not a `surface` slab on it.
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { asksFirst = !asksFirst }
                )
                if (!asksFirst) {
                    Text(tr("People who can join", "Сколько людей может вступить"), style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        LinkLimit.entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = limit == option,
                                onClick = { limit = option },
                                shape = SegmentedButtonDefaults.itemShape(index, LinkLimit.entries.size),
                                icon = {}
                            ) { Text(option.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, expiry, limit, asksFirst) }) { Text(tr("Create", "Создать")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Отмена")) } }
    )
}

/**
 * A forum's topics, where a forum opens: each a row with its colour, its
 * newest message and its unread count, General first and pinned ones after
 * it — the chat list's shape, one level down. New topic starts one.
 */
@Composable
fun TopicsScreen(
    state: GroupUiState,
    onBack: () -> Unit,
    onOpenTopic: (ForumTopic) -> Unit,
    onOpenInfo: () -> Unit,
    onCreateTopic: (String) -> Unit,
    onNoticeShown: () -> Unit,
    onErrorShown: () -> Unit,
    onTopicAction: (ForumTopic, TopicAction) -> Unit = { _, _ -> },
    onTopicRenamed: (String) -> Unit = {},
    onTopicDeleteConfirmed: () -> Unit = {},
    onTopicDialogDismissed: () -> Unit = {}
) {
    val host = remember { SnackbarHostState() }
    var creating by rememberSaveable { mutableStateOf(false) }
    Announce(host, state.notice, state.errorMessage, onNoticeShown, onErrorShown)

    state.renamingTopic?.let { topic ->
        var name by rememberSaveable(topic.id) { mutableStateOf(topic.name) }
        AlertDialog(
            onDismissRequest = onTopicDialogDismissed,
            icon = { Icon(Symbols.Edit, contentDescription = null) },
            title = { Text(tr("Rename topic", "Переименовать тему")) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Topic name", "Название темы")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { onTopicRenamed(name) }) { Text(tr("Save", "Сохранить")) }
            },
            dismissButton = { TextButton(onClick = onTopicDialogDismissed) { Text(tr("Cancel", "Отмена")) } }
        )
    }
    state.deletingTopic?.let { topic ->
        AlertDialog(
            onDismissRequest = onTopicDialogDismissed,
            icon = { Icon(Symbols.Delete, contentDescription = null) },
            title = { Text(tr("Delete ${topic.name}?", "Удалить ${topic.name}?")) },
            text = { Text(tr("The topic and every message in it go, for everyone. It cannot be undone.", "Тема и все сообщения в ней удалятся у всех. Это не отменить.")) },
            confirmButton = { TextButton(onClick = onTopicDeleteConfirmed) { Text(tr("Delete", "Удалить")) } },
            dismissButton = { TextButton(onClick = onTopicDialogDismissed) { Text(tr("Cancel", "Отмена")) } }
        )
    }

    if (creating) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false },
            icon = { Icon(Symbols.Forum, contentDescription = null) },
            title = { Text(tr("New topic", "Новая тема")) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Topic name", "Название темы")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        creating = false
                        onCreateTopic(name)
                    }
                ) { Text(tr("Create", "Создать")) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(tr("Cancel", "Отмена")) } }
        )
    }

    GroupScaffold(
        state.title.ifBlank { tr("Topics", "Темы") },
        tr("Topics", "Темы"),
        onBack,
        host,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                // Named explicitly: the alpha's extended button publishes an
                // empty node otherwise — see ProxyScreen.
                modifier = Modifier.semantics { contentDescription = tr("New topic", "Новая тема") },
                icon = { Icon(Symbols.Add, contentDescription = null) },
                text = { Text(tr("New topic", "Новая тема")) }
            )
        }
    ) { padding ->
        val topics = state.topics ?: return@GroupScaffold Loading(padding)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            val canManage = state.management?.rights?.canManageTopics == true
            items(topics, key = { it.id }) { topic ->
                TopicRow(
                    topic = topic,
                    actions = topicActions(canManage, topic),
                    onClick = { onOpenTopic(topic) },
                    onAction = { action -> onTopicAction(topic, action) }
                )
            }
            item(key = "info") {
                ListItem(
                    headlineContent = { Text(tr("Group info", "Инфо группы")) },
                    leadingContent = { Icon(Symbols.Info, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onOpenInfo)
                )
            }
        }
    }
}

/** Telegram's chosen topic emoji, with a Material fallback when none is set. */
@Composable
fun TopicIcon(topic: ForumTopic) {
    val colour = Color(0xFF000000 or topic.iconColor.toLong())
    Box(
        Modifier.size(40.dp).background(colour.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val emoji = topic.iconCustomEmojiId
        if (emoji != null) {
            com.telegramyou.app.ui.chat.ReactionGlyph(
                com.telegramyou.app.telegram.model.customReactionKey(emoji), size = 24.dp
            )
        } else {
            Icon(if (topic.isGeneral) Symbols.Tag else Symbols.Forum, contentDescription = null, tint = colour)
        }
    }
}

@Composable
private fun TopicRow(
    topic: ForumTopic,
    actions: List<TopicAction>,
    onClick: () -> Unit,
    onAction: (TopicAction) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(topic.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            // A draft first, as the chat list shows one: it is what the
            // person was in the middle of.
            if (topic.draft.isNotBlank()) {
                Text(
                    tr("Draft: ${topic.draft}", "Черновик: ${topic.draft}"),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    topic.lastMessage.ifBlank { tr("No messages yet", "Сообщений пока нет") },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        // The topic's own colour, the one thing that tells two topics apart
        // at a glance; the icon is Material's, not Telegram's drawn bubble.
        leadingContent = { TopicIcon(topic) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (topic.timestampLabel.isNotBlank()) {
                    Text(
                        topic.timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    topic.unreadCount > 0 -> Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) { Text(topic.unreadCount.toString()) }
                    topic.isClosed -> Icon(Symbols.Lock, contentDescription = tr("Closed", "Закрыта"), modifier = Modifier.size(16.dp))
                    topic.isPinned -> Icon(Symbols.PushPin, contentDescription = tr("Pinned", "Закреплена"), modifier = Modifier.size(16.dp))
                }
            }
            if (actions.isNotEmpty()) {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Symbols.MoreVert, contentDescription = tr("Manage ${topic.name}", "Управлять: ${topic.name}"))
                    }
                    GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        actions.forEach { action ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        action.label,
                                        color = if (action == TopicAction.Delete) MaterialTheme.colorScheme.error else Color.Unspecified
                                    )
                                },
                                onClick = {
                                    menu = false
                                    onAction(action)
                                }
                            )
                        }
                    }
                }
            }
            }
        }
    )
}

/**
 * An admin's rights and title, chosen when they are made one or later:
 * Material's bottom sheet, a field for the title and a switch a right —
 * the official client's screen, as the one component Android uses for a
 * short form over the screen it belongs to. A basic group has no rights to
 * choose, only the title.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminRightsSheet(
    member: GroupMember,
    isForum: Boolean,
    isBasicGroup: Boolean,
    onDismiss: () -> Unit,
    onSave: (AdminRights, String) -> Unit
) {
    var rights by remember(member.user.id) { mutableStateOf(member.adminRights ?: AdminRights()) }
    var title by rememberSaveable(member.user.id) { mutableStateOf(member.title) }
    val promoting = member.role != MemberRole.Admin
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                if (promoting) {
                    tr("Make ${member.user.displayName} an admin", "Сделать ${member.user.displayName} админом")
                } else {
                    tr("${member.user.displayName}'s rights", "Права: ${member.user.displayName}")
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(ADMIN_TITLE_MAX) },
                label = { Text(tr("Title", "Должность")) },
                placeholder = { Text(tr("Admin", "Админ")) },
                supportingText = { Text(tr("${title.length} / $ADMIN_TITLE_MAX · shown beside their name", "${title.length} / $ADMIN_TITLE_MAX · видно рядом с именем")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )
            val shown = AdminRight.shownFor(isForum, isBasicGroup)
            if (shown.isNotEmpty()) {
                Text(
                    tr("What they can do", "Что может"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp)
                )
            }
            shown.forEach { right ->
                val on = right.isOn(rights)
                ListItem(
                    headlineContent = { Text(right.label) },
                    trailingContent = { Switch(checked = on, onCheckedChange = { rights = right.set(rights, it) }) },
                    // The sheet's own tone, not a `surface` slab on it.
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clickable { rights = right.set(rights, !on) }
                        .padding(horizontal = 8.dp)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                OutlinedButton(onClick = onDismiss) { Text(tr("Cancel", "Отмена")) }
                Button(onClick = { onSave(rights, title) }) { Text(if (promoting) tr("Make admin", "Сделать админом") else tr("Save", "Сохранить")) }
            }
        }
    }
}

/**
 * People asking to join through a link that asks first: who they are,
 * what they say about themselves and when they asked, with Add and Dismiss
 * as a filled tonal and a text button each.
 */
@Composable
fun JoinRequestsScreen(
    state: GroupUiState,
    onBack: () -> Unit,
    onAnswer: (JoinRequest, Boolean) -> Unit,
    onPersonClick: (Long) -> Unit,
    onNoticeShown: () -> Unit,
    onErrorShown: () -> Unit
) {
    val host = remember { SnackbarHostState() }
    Announce(host, state.notice, state.errorMessage, onNoticeShown, onErrorShown)
    GroupScaffold(tr("Join requests", "Заявки на вступление"), state.title, onBack, host) { padding ->
        val requests = state.joinRequests ?: return@GroupScaffold Loading(padding)
        if (requests.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tr("Nobody is waiting to join", "Заявок нет"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@GroupScaffold
        }
        val now = System.currentTimeMillis() / 1000
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            items(requests, key = { it.user.id }) { request ->
                Column {
                    ListItem(
                        modifier = Modifier.clickable { onPersonClick(request.user.id) },
                        headlineContent = { Text(request.user.displayName) },
                        supportingContent = request.bio.takeIf { it.isNotBlank() }?.let { bio -> { Text(bio) } },
                        overlineContent = {
                            Text(tr("Asked ", "Заявка: ") + chatListTimeLabel(request.date, now, ZoneId.systemDefault()))
                        },
                        leadingContent = {
                            AvatarBubble(
                                title = request.user.displayName,
                                seed = request.user.avatarColor,
                                size = 40.dp,
                                shape = personShape(request.user.avatarColor),
                                photoPath = request.user.photoPath
                            )
                        }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp)
                    ) {
                        FilledTonalButton(onClick = { onAnswer(request, true) }) { Text(tr("Add to group", "Добавить в группу")) }
                        TextButton(onClick = { onAnswer(request, false) }) { Text(tr("Dismiss", "Отклонить")) }
                    }
                }
            }
        }
    }
}
