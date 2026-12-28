package com.telegramyou.app.telegram.chats

import com.telegramyou.app.notifications.ScopeNotifications
import com.telegramyou.app.notifications.NotificationScope
import com.telegramyou.app.notifications.ChatNotificationSettings
import com.telegramyou.app.telegram.model.ChatDetail
import com.telegramyou.app.telegram.model.ChatFolder
import com.telegramyou.app.telegram.model.ChatPreview
import com.telegramyou.app.telegram.model.FolderInvite
import com.telegramyou.app.telegram.model.FolderRules
import com.telegramyou.app.telegram.model.InviteLinkPreview
import com.telegramyou.app.telegram.model.TelegramUser
import kotlinx.coroutines.flow.StateFlow

internal const val CHAT_PEEK_LIMIT = 20

/** The list of conversations, and opening one. */
interface TelegramChats {
    val chats: StateFlow<List<ChatPreview>>

    /**
     * The account's chat folders, in the order the account put them.
     *
     * Empty for most accounts, and empty is the normal case rather than a
     * failure: folders are made by hand, and a client that assumes at least
     * one draws a tab strip that filters nothing.
     *
     * Which chats are in a folder is not here. It is on the chat, as
     * [ChatPreview.folderIds], because a chat can be in several and the list
     * is one list either way — folders filter it rather than replace it.
     */
    val folders: StateFlow<List<ChatFolder>>

    suspend fun refreshChats()

    /**
     * Asks for the next chats of a list — the main one for a null
     * [folderId], otherwise that folder — and answers whether there may be
     * more.
     *
     * [refreshChats] loads one page of each list. An account with more chats
     * than that had no way to reach the rest; this is what the list calls as
     * it nears its end. What arrives comes through [chats] as usual.
     */
    suspend fun loadMoreChats(folderId: Int?): Boolean

    /**
     * Everything a conversation screen needs. Returns a fixed window of
     * recent messages today; paging is the next thing this owes.
     */
    suspend fun openChat(chatId: Long): ChatDetail

    /** Local history only. Do not retain, open or mark the chat read. */
    suspend fun peekMessages(chatId: Long): List<com.telegramyou.app.telegram.model.ChatMessage> = emptyList()

    /**
     * A screen showing [chatId] has appeared, and [releaseChat] says it has
     * gone.
     *
     * Telegram wants to know which chats are open — in supergroups and
     * channels some updates only arrive for open ones — and a chat is open
     * from three screens here, each with its own state holder: the
     * conversation, its media grid and its info screen. So this is counted,
     * once per holder rather than once per fetch, and the chat closes when
     * the last holder goes. Not suspending: the release is called as a
     * holder is torn down, with nothing left to wait on.
     */
    fun retainChat(chatId: Long)

    fun releaseChat(chatId: Long)

    /**
     * One chat as the list would show it, whether or not the list holds it
     * yet (2.1.3). A message arrives before its chat moves up the list, and
     * from a chat further down than the list has loaded or in an archive it
     * never opened — and looked up in the list alone, a muted chat there was
     * taken for one that is not muted, and every message of it reached the
     * shade. Null for a chat the backend has not heard of.
     */
    /**
     * Whether the backend is caught up with the server (2.2). False while
     * there is no network or it is still connecting: a chat opened then
     * shows what this device holds, and reloads when this turns true.
     * Always true where there is no server, the demo's case.
     */
    val isConnected: StateFlow<Boolean> get() = AlwaysConnected

    /** No usable network, rather than a connection to Telegram still in progress. */
    val isWaitingForNetwork: StateFlow<Boolean> get() = NeverWaitingForNetwork

    fun knownChat(chatId: Long): ChatPreview? = chats.value.firstOrNull { it.id == chatId }

    /**
     * The chat's photo at full size, downloaded — for the home-screen photo
     * widget (2.2), which shows it far larger than the list's avatar. The
     * list's own small photo where a backend has nothing larger; null when
     * the chat has no photo or it could not be fetched.
     */
    suspend fun chatPhoto(chatId: Long): String? = chats.value.firstOrNull { it.id == chatId }?.photoPath

    /**
     * Chats matching [query], best matches first.
     *
     * A blank query returns nothing rather than everything: an empty search
     * field is not a request to list the world, and the chat list is already
     * on screen behind it.
     */
    suspend fun searchChats(query: String, limit: Int = 30): List<ChatPreview>

    /**
     * Public chats — channels, groups, bots — whose name or username matches
     * [query] and that this account is not in. What makes search a way to
     * find Telegram rather than only one's own chats.
     */
    suspend fun searchPublicChats(query: String): List<ChatPreview>

    /**
     * The chat behind an @username, for a mention tapped in a message; null
     * when there is none.
     */
    suspend fun chatByUsername(username: String): Long?

    /** The people this account writes to most, for the top of search. */
    suspend fun topPeople(limit: Int = 12): List<ChatPreview>

    /**
     * Chats opened from search, newest first — Telegram's own list, kept on
     * the account, so it is the same on every device.
     */
    suspend fun recentlyFoundChats(): List<ChatPreview>
    suspend fun addRecentlyFoundChat(chatId: Long)
    suspend fun removeRecentlyFoundChat(chatId: Long)
    suspend fun clearRecentlyFoundChats()

    /** Channels Telegram suggests to this account; empty when it has none. */
    suspend fun recommendedChannels(): List<ChatPreview>

    /**
     * Silences a chat, or stops silencing it.
     *
     * [muted] rather than a toggle, so the caller sends what it drew: a toggle
     * computed on the far side can disagree with the row the finger was on
     * when two updates arrive close together.
     */
    suspend fun setChatMuted(chatId: Long, muted: Boolean)

    /**
     * All of a chat's notification settings at once — the whole object, the
     * way TDLib takes it, so one change cannot reset the others.
     */
    suspend fun setChatNotifications(chatId: Long, settings: ChatNotificationSettings)

    /**
     * Telegram's notification defaults for each kind of chat (2.0) — what
     * every chat of that kind follows until it has its own.
     */
    suspend fun scopeNotifications(): Map<NotificationScope, ScopeNotifications> =
        NotificationScope.entries.associateWith { ScopeNotifications() }

    /** One kind of chat's defaults changed, on the account and so on every device. */
    suspend fun setScopeNotifications(scope: NotificationScope, settings: ScopeNotifications) {}

    /**
     * Pins a chat to the top of the list, or unpins it.
     *
     * [pinned] rather than a toggle, for the reason [setChatMuted] gives: the
     * caller sends what it drew.
     */
    suspend fun setChatPinned(chatId: Long, pinned: Boolean)

    /**
     * Marks everything in a chat as read.
     *
     * Its own method rather than a side effect of opening one, because the
     * point of it is to clear a badge without going in — which is most of why
     * anybody reaches for it. The open conversation calls it too, whenever a
     * message it shows is newer than what it last marked, and only while it
     * is actually on screen: see ChatViewModel.onSeen.
     */
    suspend fun markChatRead(chatId: Long)

    /**
     * Moves a chat into the archive, or back out of it.
     *
     * The archive is a chat list of its own rather than a flag on the chat,
     * which is why this is a move: a chat is in exactly one of the two.
     */
    suspend fun setChatArchived(chatId: Long, archived: Boolean)

    /**
     * The chat's primary invite link, or null when there is none to show.
     *
     * Null rather than an empty string, and null is the common answer: the
     * server hands the link to members who may invite and to nobody else, so
     * a screen that always drew a row for it would draw an empty one for
     * most people in most groups.
     */
    suspend fun chatInviteLink(chatId: Long): String?

    /**
     * Revokes the chat's primary invite link and makes a new one, or makes
     * the first; answers with it. Only an admin who may invite can; the
     * server says no to anyone else.
     */
    suspend fun renewInviteLink(chatId: Long): String? = null

    /**
     * Leaves a group or channel.
     *
     * The chat leaves the list on its own, through the same update that any
     * other client's change arrives by — nothing here removes it by hand.
     */
    suspend fun leaveChat(chatId: Long)

    /**
     * Deletes every message this account has sent in a group, for everyone,
     * and answers with how many went — the forks' "delete all my messages".
     * Found page by page with a sender filter and deleted a page at a time;
     * TDLib's own call for this needs admin rights, which a member deleting
     * their own words should not.
     */
    suspend fun deleteAllMyMessages(chatId: Long): Int = 0

    /**
     * Empties a private chat or Saved Messages and keeps it in the list —
     * for the other person too when [forEveryone], which Telegram allows
     * where ChatPreview.canDeleteForEveryone says so.
     */
    suspend fun clearHistory(chatId: Long, forEveryone: Boolean)

    /**
     * Takes a chat out of the list for good: a private chat's history is
     * deleted (for both sides when [forEveryone]), and a group or channel is
     * left and then removed. See chatRemovalOf for which is which.
     */
    suspend fun deleteChat(chatId: Long, forEveryone: Boolean)

    /** [folderId]'s name and rules, for editing it. */
    suspend fun folderRules(folderId: Int): FolderRules

    /**
     * Makes a folder, for a null [folderId], or changes one; answers with
     * its id. The folder list itself arrives through [folders], as every
     * change to it does.
     */
    suspend fun saveFolder(folderId: Int?, rules: FolderRules): Int

    /** Deletes the folder. Its chats stay where they are; a folder is a filter. */
    suspend fun deleteFolder(folderId: Int)

    /** Puts the folders in the order of [folderIds]. */
    suspend fun reorderFolders(folderIds: List<Int>)

    /**
     * A shared folder's link, t.me/addlist/… (2.7), read: the folder's name
     * and its chats. Null for a link that is not one, or has expired.
     */
    suspend fun folderInvite(link: String): FolderInvite? = null

    /** The folder from [link] added, with [chatIds] of its chats joined. */
    suspend fun addFolderByLink(link: String, chatIds: List<Long>) {}

    /**
     * A link to [folderId] for others to add it, with its chats that can be
     * shared — groups and channels — in it; made shareable on the way.
     */
    suspend fun folderLink(folderId: Int): String? = null

    /**
     * Makes a group with [memberIds] in it and answers with its chat id.
     *
     * The id rather than the chat, because the caller's next move is to open
     * it — and the chat list learns about it the same way it learns about
     * everything else, through the backend's own updates.
     */
    suspend fun createGroup(title: String, memberIds: List<Long>): Long

    /** Makes a channel and answers with its chat id. */
    suspend fun createChannel(title: String, description: String): Long

    /**
     * What an invite link leads to, or null when it leads nowhere.
     *
     * Null covers expired, revoked and never-existed alike: the server does
     * not distinguish them usefully, and neither does anybody holding one.
     */
    suspend fun checkInviteLink(link: String): InviteLinkPreview?

    /** Joins through an invite link and answers with the chat's id. */
    suspend fun joinByInviteLink(link: String): Long

    /** Joins a public chat by its id — a channel found, or one left (2.4). */
    suspend fun joinChat(chatId: Long)

    /**
     * The account's own contacts, for starting a conversation.
     *
     * Contacts rather than "everybody you have ever spoken to": the chat list
     * already holds the second, and a picker that repeats it is a longer way
     * to reach what is behind the button.
     */
    suspend fun contacts(): List<TelegramUser>

    /**
     * The private chat with [userId], creating it if there is not one yet.
     *
     * Returns its id, because the caller's next move is to navigate there and
     * the chat may not have existed a moment ago.
     */
    suspend fun openPrivateChat(userId: Long): Long
}

/** isConnected for a backend with no server to lose. */
private val AlwaysConnected: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(true)
private val NeverWaitingForNetwork: StateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(false)
