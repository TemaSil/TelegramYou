package com.telegramyou.app.telegram

import androidx.core.content.edit
import com.telegramyou.app.i18n.tr

import com.telegramyou.app.telegram.model.ChatPreview
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import com.telegramyou.app.MainActivity
import com.telegramyou.app.R
import com.telegramyou.app.TelegramYouApp
import com.telegramyou.app.notifications.ConversationShortcuts
import com.telegramyou.app.notifications.NotifiableMessage
import com.telegramyou.app.notifications.conversationId
import androidx.core.content.LocusIdCompat
import androidx.core.graphics.drawable.IconCompat
import com.telegramyou.app.notifications.NotificationContext
import com.telegramyou.app.notifications.NotificationDecision
import com.telegramyou.app.notifications.PostedNotifications
import com.telegramyou.app.notifications.decideNotification
import com.telegramyou.app.notifications.groupForShade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.telegramyou.app.telegram.model.downloadNotificationText

/**
 * Holds the connection to Telegram while the app is not on screen, and turns
 * the messages that arrive over it into notifications.
 *
 * The service existed before this — declared in the manifest, showing its own
 * ongoing notice — but nothing ever started it and it listened to nothing.
 * The ongoing notice is still the price Android charges for staying alive;
 * the point is what happens underneath it.
 *
 * What to notify about is not decided here. `decideNotification` in :core
 * owns that, with tests, because "do not buzz for the chat being read" and
 * "do not buzz twice after a reconnect" are exactly the rules that go wrong
 * quietly and cannot be checked by looking at a screen.
 */
class TelegramForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The one collector of arrivals; see onStartCommand. */
    private var arrivals: Job? = null

    /** The one watcher of downloads, for their notification. */
    private var downloads: Job? = null

    /** The one watcher of contacts' birthdays, for theirs. */
    private var birthdays: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * A foreground service's time is up (Android 15's cap on data sync).
     * Not expected with the type chosen in onStartCommand, but the platform's
     * answer to a service that ignores this is to crash the app, so it stops.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Remote messaging from Android 14, where the type exists: a
        // messenger's connection is what it is for, and it has no time limit.
        // Data sync, the only fitting type before it, is capped at six hours
        // a day from Android 15, and a service still running at the cap is a
        // crash — after hours of use, most likely with music keeping the app
        // alive in the background.
        ServiceCompat.startForeground(
            this,
            ONGOING_NOTIFICATION_ID,
            ongoingNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
        )
        // Once per service, not once per start. The activity starts this in
        // onCreate, so every rotation or theme change is another start — and
        // each used to add another collector, until one message was being
        // posted as many times as the screen had been turned.
        if (arrivals == null) arrivals = observeArrivals()
        if (downloads == null) downloads = observeDownloads()
        if (birthdays == null) birthdays = observeBirthdays()
        if (intent?.action == ACTION_PAUSE_DOWNLOADS) {
            scope.launch { (application as TelegramYouApp).telegramRepository.setAllDownloadsPaused(true) }
        }
        // START_STICKY so a process killed for memory comes back: a messenger
        // that stops delivering after the first low-memory moment is worse
        // than one that never claimed to.
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    /**
     * The chats whose conversation shortcut this service has pushed, with
     * the picture it was pushed with — a bubble shows the same one. See
     * ConversationShortcuts.
     */
    private val conversations = java.util.concurrent.ConcurrentHashMap<Long, IconCompat>()

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeArrivals(): Job {
        val app = application as TelegramYouApp
        return scope.launch {
            // Every open account's arrivals (2.6), not only the one in use:
            // the others are signed in and running, and a message to one of
            // them is as much a message as any. Followed as accounts are
            // added and taken off.
            app.accounts.open.flatMapLatest { open ->
                kotlinx.coroutines.flow.merge(
                    *open.map { (accountId, repository) ->
                        repository.incomingMessages.map { message -> Triple(accountId, repository, message) }
                    }.toTypedArray()
                )
            }.collect { (accountId, repository, message) ->
                val inUse = accountId == app.accounts.activeId
                // Not from the list: the list may not hold it yet, and a muted
                // chat it did not hold notified as if it were not (2.1.3).
                val chat = repository.knownChat(message.chatId)
                val notifiable = NotifiableMessage(
                    chatId = message.chatId,
                    messageId = message.id,
                    chatTitle = chat?.title ?: message.senderName.orEmpty(),
                    senderName = message.senderName,
                    text = message.text,
                    timestampMillis = message.date * 1000L,
                    isOutgoing = message.isOutgoing,
                    isChatMuted = chat?.isMuted == true,
                    showPreview = chat?.notifications?.showPreview ?: true,
                    sound = (chat?.notifications?.sound ?: true) && !silencedStranger(app, repository, chat, message.senderId),
                    // A chat not in the list is one being looked at without
                    // having joined — a channel, as a rule — so it counts.
                    isGroupOrChannel = chat == null || chat.isGroup || chat.isChannel,
                    scope = com.telegramyou.app.notifications.notificationScopeOf(
                        isGroup = chat?.isGroup == true,
                        isChannel = chat?.isChannel == true,
                        inList = chat != null
                    ),
                    accountId = accountId
                )
                val decision = decideNotification(
                    notifiable,
                    NotificationContext(
                        // The chat on screen is the account in use's: the
                        // same id in another account is another chat.
                        openChatId = if (inUse) AppVisibility.openChatId else null,
                        isAppInForeground = AppVisibility.isInForeground,
                        alreadyNotified = PostedNotifications.shownMessageIds(accountId),
                        recentlyOpened = if (inUse) {
                            AppVisibility.recentlyOpened(
                                System.currentTimeMillis(),
                                com.telegramyou.app.notifications.CAUGHT_UP_AFTER_MILLIS
                            )
                        } else {
                            emptySet()
                        }
                    )
                )
                if (decision is NotificationDecision.Notify) {
                    // The chat as a conversation first, so the notification
                    // can name it: that is what files it under Conversations
                    // in the shade (2.1). The account in use's only: a
                    // shortcut opens the app as it stands, on that account.
                    if (chat != null && inUse) {
                        ConversationShortcuts.publish(this@TelegramForegroundService, chat)
                        conversations[chat.id] = ConversationShortcuts.icon(this@TelegramForegroundService, chat)
                    }
                    post(decision.message, inUse = inUse, accountName = accountLabel(app, accountId))
                }
            }
        }
    }

    /**
     * Which account a notification is for, said under it once there is more
     * than one signed in — the official client's "to …" — and nothing when
     * there is only the one.
     */
    private fun accountLabel(app: TelegramYouApp, accountId: Int): String? =
        if (app.accounts.accounts.value.slots.count { it.isSignedIn } > 1) app.accounts.nameOf(accountId) else null

    /**
     * Settings → For geeks → Silence people not in contacts (1.8, after
     * Nekogram): a private message from someone this account has not saved
     * still reaches the shade, without a sound. Bots are left as they are —
     * nobody adds a bot to contacts, and one that was started was asked for.
     */
    private suspend fun silencedStranger(
        app: TelegramYouApp,
        repository: com.telegramyou.app.telegram.TelegramRepository,
        chat: ChatPreview?,
        senderId: Long?
    ): Boolean {
        if (!app.geeks.settings.value.silenceNonContacts) return false
        if (chat == null || chat.isGroup || chat.isChannel) return false
        val sender = senderId ?: return false
        val person = runCatching { repository.person(sender) }.getOrNull() ?: return false
        return !person.isContact && !person.isBot
    }

    /**
     * A download's progress in the shade while it runs — the files a person
     * asked for, never the app's own thumbnails — with Pause all on it, and
     * gone when nothing is downloading. This service already keeps the
     * process alive, which is what keeps a download going with the screen
     * off; the notification is so that it is not going on unseen.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeDownloads(): Job {
        val app = application as TelegramYouApp
        return scope.launch {
            // The account in use's downloads, followed across a switch (2.3).
            app.accounts.active.flatMapLatest { repository ->
                combine(repository.listDownloads, repository.fileTransfers) { ids, transfers -> ids to transfers }
            }.map { (ids, transfers) ->
                if (ids.isEmpty()) {
                    null
                } else {
                    val running = ids.mapNotNull { transfers[it] }.filter { !it.isUpload }
                    val total = running.sumOf { it.totalBytes.coerceAtLeast(0) }
                    val done = running.sumOf { it.doneBytes.coerceAtLeast(0) }
                    // Whole percent, so the shade is not re-posted for every
                    // few kilobytes — Android drops updates that come faster.
                    val percent = if (total > 0) (done * 100 / total).toInt() else -1
                    val text = if (running.isEmpty()) {
                        if (ids.size == 1) {
                            tr("Downloading 1 file", "Скачивается 1 файл")
                        } else {
                            tr("Downloading ${ids.size} files", "Скачивается файлов: ${ids.size}")
                        }
                    } else {
                        downloadNotificationText(running)
                    }
                    text to percent
                }
            }.distinctUntilChanged().collect { shown ->
                val manager = NotificationManagerCompat.from(this@TelegramForegroundService)
                if (shown == null) {
                    manager.cancel(DOWNLOADS_NOTIFICATION_ID)
                } else if (canPost()) {
                    runCatching { manager.tryPost(DOWNLOADS_NOTIFICATION_ID, downloadsNotification(shown.first, shown.second)) }
                }
            }
        }
    }

    /**
     * A contact's birthday in the shade, once on the day, as well as on the
     * chat list's card: the card is only seen by someone who opens the app.
     * Which were posted is kept, so a restart or the list coming round
     * again posts nobody twice; yesterday's keys are dropped.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeBirthdays(): Job {
        val app = application as TelegramYouApp
        val prefs = getSharedPreferences(BIRTHDAY_PREFS, MODE_PRIVATE)
        return scope.launch {
            // Looked at again every quarter of an hour as well as when the
            // list changes: the day turns over at midnight with the same
            // list, and a notice refused for want of permission is due again
            // once it is given.
            val ticks = kotlinx.coroutines.flow.flow {
                while (true) {
                    emit(Unit)
                    kotlinx.coroutines.delay(BIRTHDAY_RECHECK_MS)
                }
            }
            // Every open account's contacts (2.6), each birthday with the
            // account it is in, so its tap opens the chat there.
            app.accounts.open.flatMapLatest { open ->
                if (open.isEmpty()) {
                    kotlinx.coroutines.flow.flowOf(emptyList<Pair<Int, com.telegramyou.app.telegram.model.BirthdayPerson>>())
                } else {
                    kotlinx.coroutines.flow.combine(
                        open.map { (accountId, repository) ->
                            repository.closeBirthdays.map { people -> people.map { accountId to it } }
                        }
                    ) { lists -> lists.toList().flatten() }
                }
            }
                .combine(ticks) { people, _ -> people }
                .collect { withAccounts ->
                val people = withAccounts.map { it.second }
                val accountOf = withAccounts.associate { (accountId, person) -> person.userId to accountId }
                val today = java.time.LocalDate.now()
                val announced = prefs.getStringSet(BIRTHDAY_KEY, emptySet()).orEmpty()
                    .filter { it.startsWith("$today:") }
                    .toSet()
                val due = com.telegramyou.app.telegram.model.birthdaysToAnnounce(people, today, announced)
                if (due.isEmpty() || !canPost()) return@collect
                val manager = NotificationManagerCompat.from(this@TelegramForegroundService)
                val posted = due.filter { person ->
                    runCatching {
                        manager.tryPost(
                            birthdayNotificationId(person.userId),
                            birthdayNotification(person, accountOf[person.userId] ?: 0)
                        )
                    }.getOrDefault(false)
                }
                prefs.edit {
                    putStringSet(
                        BIRTHDAY_KEY,
                        announced + posted.map { com.telegramyou.app.telegram.model.birthdayNoticeKey(it.userId, today) }
                    )
                }
            }
        }
    }

    private fun birthdayNotification(person: com.telegramyou.app.telegram.model.BirthdayPerson, accountId: Int): Notification =
        NotificationCompat.Builder(this, TelegramYouApp.CHANNEL_BIRTHDAYS)
            .setContentTitle(com.telegramyou.app.telegram.model.birthdayNoticeTitle(person))
            .setContentText(tr("Tap to wish them a happy one", "Нажмите, чтобы поздравить"))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            // A group of its own: left ungrouped, Android bundled it with a
            // chat's notification under the app's name, which folded the chat
            // and hid its Reply.
            .setGroup(BIRTHDAY_GROUP)
            .setAutoCancel(true)
            .setContentIntent(openChatIntent(person.chatId, accountId))
            .build()

    /** Apart from the chats' own ids, which are their chat ids folded. */
    private fun birthdayNotificationId(userId: Long): Int = BIRTHDAY_NOTIFICATION_BASE + (userId % 100_000).toInt()

    private fun downloadsNotification(text: String, percent: Int): Notification {
        val open = PendingIntent.getActivity(
            this,
            DOWNLOADS_NOTIFICATION_ID,
            Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_DOWNLOADS, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pause = PendingIntent.getService(
            this,
            DOWNLOADS_NOTIFICATION_ID,
            Intent(this, TelegramForegroundService::class.java).setAction(ACTION_PAUSE_DOWNLOADS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, TelegramYouApp.CHANNEL_DOWNLOADS)
            .setContentTitle(tr("Downloads", "Загрузки"))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(open)
            .addAction(R.drawable.ic_launcher_foreground, tr("Pause all", "Приостановить все"), pause)
            .build()
    }

    private fun post(message: NotifiableMessage, inUse: Boolean = true, accountName: String? = null) {
        // Null when it is already on show: nothing new to post.
        val forChat = PostedNotifications.add(message, MAX_LINES_PER_CHAT) ?: return
        if (!canPost()) return
        val manager = NotificationManagerCompat.from(this)
        groupForShade(forChat).forEach { entry ->
            manager.tryPost(
                PostedNotifications.notificationId(entry.chatId, message.accountId),
                conversationNotification(entry.messages, inUse, accountName)
            )
        }
    }

    /**
     * POST_NOTIFICATIONS is a runtime permission from Android 13, and a
     * service cannot ask for it. Posting without it throws, so this checks
     * and stays quiet — the app asks when a screen is in front of someone.
     */
    private fun canPost(): Boolean =
        NotificationManagerCompat.from(this).areNotificationsEnabled()

    // Permission may be revoked between the enabled check and the binder call.
    private fun NotificationManagerCompat.tryPost(id: Int, notification: Notification): Boolean =
        try {
            notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        }

    private fun conversationNotification(
        messages: List<NotifiableMessage>,
        inUse: Boolean = true,
        accountName: String? = null
    ): Notification {
        val latest = messages.last()
        val account = latest.accountId
        val me = Person.Builder().setName(getString(R.string.app_name)).build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(latest.chatTitle)
            // Only for a group: in a one-to-one chat the sender is the chat,
            // and the title would be repeated above every line.
            .setGroupConversation(messages.any { it.senderName != null })
        messages.forEach { message ->
            val sender = message.senderName
                ?.takeIf { it.isNotBlank() }
                ?.let { Person.Builder().setName(it).build() }
            // With previews off for the chat, the shade says that something
            // came and from where, and not what it says — which is the whole
            // point of the setting on a locked phone.
            val text = if (message.showPreview) message.text else getString(R.string.notification_hidden_preview)
            style.addMessage(text, message.timestampMillis, sender)
        }
        return NotificationCompat.Builder(this, TelegramYouApp.messagesChannel(latest.scope))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setStyle(style)
            .apply {
                // Tied to the chat's conversation shortcut when it has one
                // (2.1): the shade then shows it among Conversations, with the
                // chat's picture, and it can be made a priority one.
                conversations[latest.chatId]?.takeIf { inUse }?.let { icon ->
                    val id = conversationId(latest.chatId)
                    setShortcutId(id)
                    setLocusId(LocusIdCompat(id))
                    // And a bubble, where the person has let this app or
                    // this conversation have them: the chat itself, floating
                    // over whatever is open. Android shows it only then.
                    setBubbleMetadata(bubble(latest.chatId, account, icon))
                }
            }
            // Which account, under the chat's name, with more than one.
            .apply { accountName?.let(::setSubText) }
            .setAutoCancel(true)
            .setContentIntent(openChatIntent(latest.chatId, account))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // The chat's own "no sound": still posted, still in the shade,
            // just not heard.
            .setSilent(!latest.sound)
            .addAction(replyAction(latest.chatId, account))
            .build()
    }

    /**
     * Answering without opening the app, which is most of what a messenger's
     * notification is for.
     *
     * `setAllowGeneratedReplies` lets the system offer its own suggestions
     * beside the field — on a watch that is often the whole interaction, and
     * it costs nothing to permit.
     *
     * `SEMANTIC_ACTION_REPLY` is not decoration: it is how a watch, a car and
     * Android Auto know this action is the reply one rather than a button
     * that happens to be first.
     */
    private fun replyAction(chatId: Long, accountId: Int = 0): NotificationCompat.Action {
        val remoteInput = RemoteInput.Builder(NotificationReplyReceiver.KEY_REPLY)
            .setLabel(getString(R.string.notification_reply_hint))
            .build()
        val intent = Intent(this, NotificationReplyReceiver::class.java)
            .putExtra(NotificationReplyReceiver.EXTRA_CHAT_ID, chatId)
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
        val pending = PendingIntent.getBroadcast(
            this,
            // Per chat, like the open intent: one shared request code would
            // have every reply land in whichever chat was notified first.
            PostedNotifications.notificationId(chatId, accountId),
            intent,
            // MUTABLE, and it has to be: the system writes the typed text
            // into this intent before delivering it. An immutable one arrives
            // with no text at all, which is the classic way this feature
            // fails silently.
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            getString(R.string.notification_reply_label),
            pending
        )
            .addRemoteInput(remoteInput)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setAllowGeneratedReplies(true)
            .build()
    }

    /**
     * The chat in a bubble (2.1): BubbleActivity on it. Mutable, as a
     * bubble's intent must be — the system adds to it as it expands.
     */
    private fun bubble(chatId: Long, accountId: Int, icon: IconCompat): NotificationCompat.BubbleMetadata {
        val intent = Intent(this, com.telegramyou.app.BubbleActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_CHAT_ID, chatId)
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
        val pending = PendingIntent.getActivity(
            this,
            PostedNotifications.notificationId(chatId, accountId),
            intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.BubbleMetadata.Builder(pending, icon)
            .setDesiredHeight(BUBBLE_HEIGHT_DP)
            .build()
    }

    /**
     * Opens the conversation the notification is about.
     *
     * The chat id rides on the launch intent rather than on a deep link URI:
     * the graph's routes are plain strings built in `Route`, and a second
     * spelling of `chat/{chatId}` in a manifest would be one more place for
     * the two to drift apart.
     */
    private fun openChatIntent(chatId: Long, accountId: Int = 0): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_CHAT_ID, chatId)
            // Which account it is in (2.6): the app switches to it first.
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
        return PendingIntent.getActivity(
            this,
            // A request code per chat: one shared code would have every
            // notification reuse the first chat's extras, however
            // FLAG_UPDATE_CURRENT is spelled.
            PostedNotifications.notificationId(chatId, accountId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun ongoingNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, TelegramYouApp.CHANNEL_SYNC)
            .setContentTitle(getString(R.string.notification_title))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            // Below Android 8, where there are no channels: as far down as
            // a notification goes. See TelegramYouApp's channels.
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setShowWhen(false)
            .build()
    }

    companion object {
        const val EXTRA_CHAT_ID = "com.telegramyou.app.EXTRA_CHAT_ID"

        /** The account a notification's chat is in (2.6); absent means the one in use. */
        const val EXTRA_ACCOUNT_ID = "com.telegramyou.app.EXTRA_ACCOUNT_ID"

        /** How tall a chat's bubble opens: room for a few messages and the composer. */
        private const val BUBBLE_HEIGHT_DP = 600
        /** On the downloads notification's tap: open the Downloads screen. */
        const val EXTRA_OPEN_DOWNLOADS = "com.telegramyou.app.EXTRA_OPEN_DOWNLOADS"
        private const val ACTION_PAUSE_DOWNLOADS = "com.telegramyou.app.PAUSE_DOWNLOADS"
        private const val DOWNLOADS_NOTIFICATION_ID = 43

        /** Birthdays' notifications, far from the small ids above and from most chats'. */
        private const val BIRTHDAY_NOTIFICATION_BASE = 0x5B1D0000
        private const val BIRTHDAY_PREFS = "birthday-notices"
        private const val BIRTHDAY_KEY = "announced"
        private const val BIRTHDAY_GROUP = "com.telegramyou.app.BIRTHDAYS"
        private const val BIRTHDAY_RECHECK_MS = 15 * 60 * 1000L

        private const val ONGOING_NOTIFICATION_ID = 42
        private const val MAX_LINES_PER_CHAT = 6

        /** Whether the service is up, so opening the app does not start it again. */
        @Volatile private var running = false

        fun start(context: android.content.Context) {
            // Every start posts its notification again, and the activity
            // starts this each time it is made: a notice swiped away came
            // straight back on the next open. Once is enough.
            if (running) return
            context.startForegroundService(Intent(context, TelegramForegroundService::class.java))
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, TelegramForegroundService::class.java))
        }
    }
}
