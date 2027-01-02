package com.telegramyou.app.telegram.model

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.notifications.ChatNotificationSettings

data class TelegramUser(
    val id: Long,
    val firstName: String,
    val lastName: String = "",
    val username: String? = null,
    val phoneNumber: String? = null,
    val avatarColor: Long = id,
    val isPremium: Boolean = false,
    /**
     * The "about" text on an account.
     *
     * A String rather than a String? and empty rather than null, because
     * nothing distinguishes an account with no bio from one whose bio was
     * cleared, and a nullable field would have every reader deciding that
     * again. It arrives from `getUserFullInfo`, not `getMe` — a separate call,
     * which is why it is empty until that one answers.
     */
    val bio: String = "",
    /** Their profile picture on this device, once downloaded; see ChatPreview. */
    val photoPath: String? = null,
    /**
     * The custom emoji shown after their name — a Premium emoji status —
     * by its id, or null for none or one that has run out.
     */
    val emojiStatusId: Long? = null,
    /**
     * The colour they chose for their profile, as ARGB for a light and a
     * dark theme: the first of Telegram's palette for it. Null for none.
     */
    val profileColor: ProfileColor? = null,
    /** Their birthday, where they show it; from userFullInfo, like [bio]. */
    val birthdate: Birthdate? = null,
    val hasProfilePhoto: Boolean = photoPath != null
) {
    val displayName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { username ?: tr("User", "Пользователь") }

    val initials: String
        get() = displayName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .map { it.first().uppercaseChar() }
            .joinToString("")
            .ifBlank { "?" }
}

/** A profile's colour, for each theme; see TelegramUser.profileColor. */
data class ProfileColor(val light: Int, val dark: Int)

/** One of the colours Telegram offers for a profile, by its id. */
data class ProfileColorChoice(val id: Int, val color: ProfileColor)

enum class AuthState {
    Bootstrapping,
    WaitPhoneNumber,
    WaitCode,
    /**
     * Telegram wants a login email set up before this account can sign in
     * here — new accounts, and places SMS does not reach, are asked for one.
     */
    WaitEmailAddress,
    /** The code went to the account's login email rather than to Telegram or SMS. */
    WaitEmailCode,
    WaitPassword,
    /** Showing a QR code for a phone already signed in to scan. */
    WaitQrScan,
    Ready,
    Closed,
    Error
}

data class AuthUiState(
    val state: AuthState = AuthState.Bootstrapping,
    val phoneNumber: String = "",
    val codeHint: String = "",
    val errorMessage: String? = null,
    val isLoading: Boolean = false,
    val me: TelegramUser? = null,
    /**
     * How many digits the code has, when the server says — the login screen
     * sends it the moment the last one is typed. Zero when unknown.
     */
    val codeLength: Int = 0,
    /** Whether the server offers another way to send the code. */
    val canResend: Boolean = false,
    /** Seconds after [codeSentAtMillis] before asking again is allowed. */
    val resendAfterSeconds: Int = 0,
    val codeSentAtMillis: Long = 0L,
    /**
     * The `tg://login?token=…` link a signed-in phone scans, while
     * [state] is [AuthState.WaitQrScan]. Telegram replaces it every half
     * minute or so, and each replacement arrives here.
     */
    val qrLink: String? = null,
    /**
     * Whether the login email can be dropped for a code by SMS instead, while
     * [state] is [AuthState.WaitEmailCode] — for someone who no longer has
     * that mailbox. Null when the server does not offer it.
     */
    val emailReset: EmailReset? = null
)

data class ChatPreview(
    val id: Long,
    val title: String,
    val lastMessage: String,
    val timestampLabel: String,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    /**
     * Everything about how this chat notifies — [isMuted] is its first
     * question, kept as its own field because the list asks it on every row.
     */
    val notifications: ChatNotificationSettings = ChatNotificationSettings(),
    val isOnline: Boolean = false,
    /** Someone in it is typing right now; the avatar morphs while this holds. */
    val isTyping: Boolean = false,
    /**
     * In a group, who is typing — first names (2.1). Empty in a private
     * chat, where the chat is the person.
     */
    val typingNames: List<String> = emptyList(),
    /**
     * The chat's picture on this device, or null — while it downloads, and
     * for every chat without one. The avatar draws initials until then.
     */
    val photoPath: String? = null,
    val isChannel: Boolean = false,
    /**
     * Where this account stands, for a channel (2.4): posting there, only
     * reading, or not in it — which decides whether its foot is the
     * composer, Mute/Unmute, or Join. Posting for every other kind of chat.
     * See channelStanding.
     */
    val channelStanding: ChannelStanding = ChannelStanding.Posts,
    val isGroup: Boolean = false,
    /** A private chat with a bot rather than a person. */
    val isBot: Boolean = false,
    /**
     * The account's chat with itself. Drawn with a bookmark instead of
     * initials and without a "last seen", as every Telegram client draws it.
     */
    val isSavedMessages: Boolean = false,
    /**
     * What was typed here and not sent, as Telegram keeps it — on the
     * server, so it follows the account to every device. Empty for none.
     */
    val draft: String = "",
    /** Messages are waiting to be sent here later; the header shows a clock. */
    val hasScheduledMessages: Boolean = false,
    val avatarColor: Long = id,
    val hasUnreadMention: Boolean = false,
    /**
     * Messages here mentioning this account, and messages of its own with
     * reactions, not yet seen (2.9.1): each a button over the conversation
     * that goes to the oldest, as in Telegram's own app.
     */
    val unreadMentionCount: Int = 0,
    val unreadReactionCount: Int = 0,
    /**
     * In the archive rather than the main list.
     *
     * A flag on the chat rather than a second list, because every screen that
     * draws a chat draws the same row and only the filter differs — and
     * because a chat moves between the two, so two lists would mean keeping
     * them in step.
     */
    val isArchived: Boolean = false,
    /**
     * The folders this chat is in, by folder id.
     *
     * A set rather than one id: Telegram's folders are filters, and a chat
     * can be in several of them at once — or, most commonly, in none, which
     * is why this is empty by default and why an account with no folders
     * needs nothing here.
     */
    val folderIds: Set<Int> = emptySet(),
    /**
     * Its history can be deleted for the other side as well as this one —
     * Telegram's can_be_deleted_for_all_users. True for most private chats
     * with people; false for bots, Saved Messages, groups and channels. See
     * chatRemovalOf.
     */
    val canDeleteForEveryone: Boolean = false,
    /**
     * A forum: a supergroup split into topics. It opens onto its topics
     * rather than onto one conversation — see ForumTopic.
     */
    val isForum: Boolean = false,
    /**
     * Where the last message stands when it is the account's own — the
     * ticks the official client puts before the time in its chat list,
     * asked for by a user in 1.6.8. Null when the last message is someone
     * else's, and in Saved Messages, where there is nobody to read it.
     */
    val lastMessageStatus: LastMessageStatus? = null,
    val feedPreview: FeedPreview? = null,
    val background: ConversationBackground? = null
) {
    /** Whether a message can be written here; see [channelStanding]. */
    val canPost: Boolean get() = channelStanding == ChannelStanding.Posts

    /**
     * Whether a message here can be answered (2.9.1): only where one can be
     * written. A channel's subscriber was offered Reply on every post — by
     * a swipe, the menu, a double tap — which is a chat's behaviour, and
     * led to a composer the channel has none of.
     */
    val canReply: Boolean get() = canPost
}

/** A chat-specific Telegram background, not the profile or chat avatar. */
data class ConversationBackground(
    val fileId: Int? = null,
    val path: String? = null,
    val blurred: Boolean = false,
    val colors: List<Int> = emptyList(),
    val rotation: Int = 0,
    val dimPercent: Int = 0,
    val patternIntensity: Int? = null,
    val inverted: Boolean = false
)

/** Optional safe caption or cached artwork for the experimental feed. */
data class FeedPreview(
    val excerpt: String? = null,
    val photoPath: String? = null,
    val aspectRatio: Float? = null
)

/** The account's own last message in a chat, as the row's ticks show it. */
enum class LastMessageStatus { Sending, Sent, Read, Failed }

/**
 * One of the account's chat folders.
 *
 * Only what a tab needs. TDLib's folder carries the rules that decide its
 * membership — include these chat types, exclude those — and none of that
 * belongs on this side: the server applies them and says which chats are in,
 * which is what a client would have to trust anyway.
 */
data class ChatFolder(
    val id: Int,
    val title: String,
    /**
     * TDLib's own icon name, such as "Work" or "Cat", or blank.
     *
     * Kept verbatim rather than mapped to a Material icon here: the mapping
     * is a UI decision, and this is the model both backends fill in.
     */
    val iconName: String = ""
)

/**
 * What an invite link leads to, read before joining.
 *
 * Telegram shows this rather than joining on the tap, and so does this client:
 * a link is a stranger's word about where it goes, and the name and the size
 * of the room are what a person needs to decide whether to walk in.
 *
 * [joinedChatId] is set when this account is already a member — the button
 * then opens the chat rather than asking to join something already joined.
 */
data class InviteLinkPreview(
    val link: String,
    val title: String,
    val memberCount: Int,
    val isChannel: Boolean = false,
    val joinedChatId: Long? = null,
    val avatarColor: Long = title.hashCode().toLong()
)

/**
 * One circle in the stories rail: everything one chat has posted in the last
 * day, not a single story. [id] names the chat's circle and stays the same as
 * its stories are watched — it used to name the first unseen story, so it
 * changed the moment that one was seen, under the viewer showing it.
 */
data class StoryItem(
    val id: Long,
    val authorName: String,
    val isOwn: Boolean = false,
    val hasUnseen: Boolean = true,
    val avatarColor: Long = id,
    val previewEmoji: String = "✨",
    val caption: String = "",
    /** The poster's picture, for the circle; see ChatPreview.photoPath. */
    val photoPath: String? = null,
    /**
     * The stories this account has posted and are still up — opened in the
     * viewer like anybody's. [isOwn] is the other entry of this account's,
     * the one that adds a story.
     */
    val isMine: Boolean = false
)

/**
 * Who a story this account posts is shown to — the three the official
 * client offers first. "Selected people" is left for when there is a picker
 * worth having for it.
 */
enum class StoryAudience(private val labelEn: String, private val labelRu: String) {
    Everyone("Everyone", "Все"),
    Contacts("My contacts", "Мои контакты"),
    CloseFriends("Close friends", "Близкие друзья");

    /** Read each time, in the language in use. */
    val label: String get() = com.telegramyou.app.i18n.tr(labelEn, labelRu)
}

/** The longest video Telegram takes as a story, in seconds. */
const val STORY_VIDEO_MAX_SECONDS = 60

/**
 * One story inside a [StoryItem], as the viewer plays it.
 *
 * [fileId] is what TDLib downloads by, and [localPath] is set when the file is
 * already on this device. Both are absent for a story with nothing to show —
 * the demo's, or a kind this client does not play — which the viewer draws
 * from [caption] alone.
 */
data class StoryFrame(
    /** The story's own number within its poster's stories. */
    val id: Int,
    val caption: String = "",
    /** When it was posted, in epoch seconds. */
    val date: Long = 0L,
    val fileId: Int? = null,
    val localPath: String? = null,
    val isVideo: Boolean = false,
    /** A video's length; a photo is shown for a fixed time instead. */
    val durationSeconds: Double = 0.0,
    val isSeen: Boolean = false
)

/** Where the viewer starts: the first story not yet seen, or the first. */
fun List<StoryFrame>.startIndex(): Int = indexOfFirst { !it.isSeen }.coerceAtLeast(0)

/** How long [frame] stays on screen, in milliseconds. */
fun storyFrameMillis(frame: StoryFrame): Long =
    if (frame.isVideo && frame.durationSeconds > 0) {
        (frame.durationSeconds * 1000).toLong().coerceIn(1_000L, 60_000L)
    } else {
        STORY_PHOTO_MILLIS
    }

/** Telegram's own time for a photo story. */
const val STORY_PHOTO_MILLIS = 5_000L

/** How far an outgoing message has got. */
enum class SendState { Pending, Sent, Failed }

enum class MessageContentType {
    Text,
    Photo,
    Video,
    Document,
    Voice,
    Sticker,
    /** Telegram's "GIF": a short silent MP4 that plays on its own, looping. */
    Animation,
    /** A round video message, played in place. */
    VideoNote,
    /** A poll or a quiz; [ChatMessage.poll] holds it. */
    Poll,
    /** A music file with its tags; [ChatMessage.audio] holds it. */
    Audio,
    /** Somebody's card — a name and a number; [ChatMessage.contact] holds it. */
    Contact,
    /** A place, or a venue with a name; [ChatMessage.location] holds it. */
    Location,
    /** A list of tasks to tick off (2.9.1); [ChatMessage.checklist] holds it. */
    Checklist
}

/**
 * What Telegram made of a link somebody sent.
 *
 * The server does the fetching and the parsing — a client that went to the
 * page itself would leak who is reading what to every site anyone links, and
 * would show a different card to each person in the conversation.
 *
 * Every field but [url] can be missing, and usually some are: a link to a
 * bare file has a site name and nothing else. A card with only a URL in it is
 * worth less than the link already in the text, so [hasContent] is what
 * decides whether to draw one.
 */
data class LinkPreview(
    val url: String,
    val siteName: String = "",
    val title: String = "",
    val description: String = "",
    /** Only Telegram-hosted thumbnails are loaded before a tap. */
    val photoPath: String? = null,
    val photoFileId: Int? = null,
    val aspect: Float = 16f / 9f,
    val mini: String? = null,
    val video: VideoContent? = null,
    val externalVideo: Boolean = false,
    val duration: Int = 0
) {
    val hasContent: Boolean
        get() = siteName.isNotBlank() || title.isNotBlank() || description.isNotBlank() ||
            photoPath != null || photoFileId != null || video != null || externalVideo || mini != null
}

/**
 * A video message, with everything the bubble needs before the bytes arrive.
 *
 * Its own type rather than six more fields on [ChatMessage]: a photo needs a
 * path and a shape, a video needs those plus a poster, a duration and a
 * second file behind the first, and flattening all of that into the message
 * would leave the reader working out which fields belong together.
 *
 * Both files can be absent, and usually are at first. Telegram sends the
 * dimensions and the duration with the message and the pixels later, which is
 * exactly why the poster is separate from the video: the poster is small
 * enough to fetch on sight, the video is not.
 */
data class VideoContent(
    /** How long it runs, in seconds; 0 when the server did not say. */
    val durationSeconds: Int = 0,
    /** Width over height, so the bubble can reserve the right space. */
    val aspect: Float = 16f / 9f,
    /** The poster frame on this device, once it is here. */
    val thumbPath: String? = null,
    /** TDLib's id for the poster, which a download is asked for by. */
    val thumbFileId: Int? = null,
    /** The video itself on this device, once it is here. */
    val path: String? = null,
    /** TDLib's id for the video file. */
    val fileId: Int? = null,
    /**
     * Telegram's minithumbnail — a JPEG some forty pixels across, as
     * Base64 — shown blurred until the poster arrives; see MiniThumbnail.
     */
    val mini: String? = null
)

data class RichBlock(
    val text: String = "",
    val heading: Boolean = false,
    val rows: List<List<String>> = emptyList(),
    val buttons: List<InlineButton> = emptyList(),
    val file: RichFile? = null
)

data class RichFile(val id: Int, val name: String, val mime: String?, val path: String?)

data class ChatMessage(
    val id: Long,
    val chatId: Long,
    val text: String,
    val isOutgoing: Boolean,
    val timeLabel: String,
    /**
     * When the message was sent, in epoch seconds.
     *
     * [timeLabel] is already formatted and cannot be grouped by: telling
     * whether two messages fall on the same day, or close enough together to
     * belong to one run, needs the instant itself.
     */
    val date: Long = 0L,
    val senderName: String? = null,
    /** Author, so a group avatar keeps one colour per person. */
    val senderId: Long? = null,
    /** The author's picture on this device, for a group's avatar gutter. */
    val senderPhotoPath: String? = null,
    /**
     * The message this one answers.
     *
     * The quoted text and author are carried alongside the id because the
     * original may not be in the loaded window — a reply to something from
     * last week has to render without it.
     */
    val replyToId: Long? = null,
    val replyToText: String? = null,
    val replyToSender: String? = null,
    /**
     * What Telegram permits on this message, which is not the same as whether
     * it is ours: a group admin can delete anyone's, and an old message may be
     * past the edit window. The menu offers only what the server allows, so a
     * tap cannot fail on a rule the UI knew about.
     */
    val canBeEdited: Boolean = false,
    val canBeDeletedForSelf: Boolean = false,
    val canBeDeletedForEveryone: Boolean = false,
    /** Telegram marks an edited message; hiding that would be dishonest. */
    val isEdited: Boolean = false,
    val isRead: Boolean = false,
    /**
     * Where one of our own messages is on its way out. Always [SendState.Sent]
     * for anyone else's.
     *
     * A photo spends seconds as [SendState.Pending] while it uploads, and a
     * message the server refused stays [SendState.Failed] — which used to be
     * drawn with the same tick as one that arrived.
     */
    val sendState: SendState = SendState.Sent,
    val contentType: MessageContentType = MessageContentType.Text,
    /** The sticker, when this message is one; drawn without a bubble. */
    val sticker: StickerContent? = null,
    val fileName: String? = null,
    val fileSizeLabel: String? = null,
    /** A file's TDLib id, which a download is asked for by. */
    val documentFileId: Int? = null,
    /** The file on this device, once it is here. */
    val documentPath: String? = null,
    /** What the file says it is — "application/pdf" — for opening it. */
    val mimeType: String? = null,
    val mediaEmoji: String? = null,
    /**
     * In the server's order, which is by popularity — not ours to re-sort.
     * Empty for the overwhelming majority of messages, so the chip row costs
     * nothing where there is nothing to show.
     */
    val reactions: List<MessageReaction> = emptyList(),
    /**
     * The card for a link in [text], when Telegram has one.
     *
     * Null for every message without a link and for most with one: the server
     * only builds a preview for pages it can read.
     */
    val linkPreview: LinkPreview? = null,
    /**
     * Where a voice note's audio is, once it is on this device.
     *
     * Null while it is still only on Telegram's servers. A voice message can
     * be shown, and its length read, long before the file arrives — so the
     * bubble draws either way and only the play button waits on this.
     */
    val voicePath: String? = null,
    /**
     * TDLib's id for that file, which is what a download is asked for by.
     *
     * Separate from [voicePath] because one exists before the other: the id
     * comes with the message, the path only after the bytes do.
     */
    val voiceFileId: Int? = null,
    /**
     * The voice note's own picture of itself, as 5-bit samples.
     *
     * Empty when Telegram sent none, or when it is a format this does not
     * read — the bubble then draws a flat row rather than nothing, so a voice
     * message is the same shape whether or not its waveform arrived.
     */
    val waveform: List<Int> = emptyList(),
    /** A voice message's length, in seconds; 0 when unknown. The bubble shows it where the words would be. */
    val voiceDurationSeconds: Int = 0,
    /**
     * What a voice message says, as Telegram wrote it down (2.7) — once
     * someone has asked for it; Telegram keeps it with the message after.
     * Null until then.
     */
    val transcript: String? = null,
    /**
     * A photo's file on this device, once it is here.
     *
     * Null while it is still only on Telegram's servers, which is the normal
     * state for a message that has just scrolled into view.
     */
    val photoPath: String? = null,
    /** TDLib's id for that file, which a download is asked for by. */
    val photoFileId: Int? = null,
    /**
     * The photo's shape, as width divided by height.
     *
     * Carried because the bubble has to reserve the right space before the
     * bytes arrive. Without it every photo would open as a square and then
     * jump, which in a list means everything below it jumps too.
     */
    val photoAspect: Float = 1f,
    /**
     * The photo's minithumbnail, a JPEG some forty pixels across as Base64,
     * which comes with the message: drawn blurred where the photo will be
     * until it arrives, as every Telegram client does.
     */
    val photoMini: String? = null,
    /**
     * The video, when this message is one.
     *
     * Null for everything else, which is almost every message — see
     * [VideoContent] for why it is a type of its own.
     */
    val video: VideoContent? = null,
    /** Optional motion paired with a still. Never substitute it for the photo when sharing. */
    val motionVideo: VideoContent? = null,
    /** The poll, when this message is one. */
    /** A checklist (2.9.1), for [MessageContentType.Checklist]. */
    val checklist: ChecklistContent? = null,
    val poll: PollContent? = null,
    /** The card, when this message is a contact. */
    val contact: ContactContent? = null,
    /** The place, when this message is a location or a venue. */
    val location: LocationContent? = null,
    /**
     * A bot's buttons under the message, row by row.
     *
     * Empty for every message a person sent. A bot can change them later
     * without touching the text — a "Next page" button that pages in place
     * — which arrives as [MessageUpdate.ButtonsChanged].
     */
    val inlineKeyboard: List<List<InlineButton>> = emptyList(),
    /** The music file, when this message is one. */
    val audio: AudioContent? = null,
    /**
     * When a scheduled message will go out, in epoch seconds; null for every
     * message that has been sent. Scheduled messages live in a list of their
     * own and never in the conversation.
     */
    val scheduledAt: Long? = null,
    /** Bold, links, mentions and the rest, over [text]; see [TextEntity]. */
    val entities: List<TextEntity> = emptyList(),
    /**
     * Who a forwarded message first came from, as its line says it; null
     * for a message that was not forwarded.
     */
    val forwardedFrom: String? = null,
    /** Photos sent together share this; see `albumRuns`. */
    val albumId: Long? = null,
    /** Pinned in its chat. */
    val isPinned: Boolean = false,
    /** The forum topic it was written in; 0 outside a forum. */
    val topicId: Int = 0,
    /**
     * A channel post's comments (2.0): how many there are, or null for a
     * message with no comments section — not a channel post, or a channel
     * without a discussion group.
     */
    /** The last few who commented, for the faces on the comments row (2.9.1). */
    val commenters: List<CommentFace> = emptyList(),
    val commentCount: Int? = null,
    /** The comment thread it was written in, in a discussion group; 0 otherwise. */
    val threadId: Long = 0,
    /**
     * In Saved Messages, the topic it is filed under (2.7) — the chat it
     * was saved from, or My notes; 0 anywhere else. See [SavedTopic].
     */
    val savedTopicId: Long = 0,
    /** How many times it has been forwarded, where Telegram says (channel posts mostly); 0 otherwise. */
    val forwardCount: Int = 0,
    /**
     * A photo, video or GIF sent under a spoiler (2.2): covered until it is
     * tapped, as the sender asked.
     */
    val hasSpoiler: Boolean = false,
    val richBlocks: List<RichBlock> = emptyList(),
    val partialRich: PartialRichMessage? = null,
    val replyToChatId: Long? = null
)

/** Where a channel post's comments live: its discussion group, and the thread in it. */
data class CommentThread(val chatId: Long, val threadId: Long)

/** Somebody who commented on a channel post lately (2.9.1), as a face on its comments row. */
data class CommentFace(val id: Long, val name: String, val photoPath: String? = null)

/**
 * One emoji on a message, with how many people chose it.
 *
 * [isChosen] is about us specifically, not about whether anyone reacted: the
 * chip is filled when we are one of the [count], and that is the only way to
 * tell "3 people liked this" from "3 people including me".
 */
data class MessageReaction(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean = false
)

/**
 * A reaction that can be put on a message: its emoji, and — once fetched —
 * Telegram's own animation of it, the one every client plays in its picker.
 * Without one it is drawn as the emoji.
 */
data class ReactionOption(
    /** The emoji, or a custom emoji's key (customReactionKey). */
    val emoji: String,
    val animation: StickerContent? = null,
    /**
     * A custom emoji only Telegram Premium may react with. Offered anyway,
     * dimmed and locked, as the official client offers it — the server has
     * the last word, and says so if tapped.
     */
    val needsPremium: Boolean = false
)

data class ChatDetail(
    val chat: ChatPreview,
    val messages: List<ChatMessage>,
    val memberCountLabel: String? = null,
    val isTyping: Boolean = false,
    /**
     * The chat's pinned message, if it has one.
     *
     * A whole message rather than an id: what is pinned is usually old, so it
     * is rarely in the loaded window, and a bar showing "pinned message" with
     * nothing in it would say less than no bar at all.
     */
    val pinnedMessage: ChatMessage? = null,
    /**
     * Who is in the group, as the server lists them.
     *
     * Empty for a chat with one other person, for a channel, and whenever the
     * call to fetch them failed — the conversation opens either way, and the
     * header falls back to whoever has written in the loaded window. That
     * fallback is what this replaces: it showed who was talking rather than
     * who was present, and anybody quiet was missing from it.
     */
    val members: List<TelegramUser> = emptyList(),
    /**
     * A channel's discussion group, where its posts' comments live (2.9.1):
     * the channel's foot has Discuss beside Mute, as Telegram's has.
     */
    val discussionChatId: Long? = null
)

/**
 * A message found by searching, with the conversation it belongs to.
 *
 * Global search spans every chat, so a hit without its chat is unreadable:
 * the same sentence means different things depending on who said it where.
 */
data class MessageHit(
    val chat: ChatPreview,
    val message: ChatMessage
)

sealed interface AttachmentDraft {
    data class Files(val uris: List<String>, val names: List<String>) : AttachmentDraft
    /**
     * Photos waiting to go, in order; [spoilered] the ones to go under a
     * spoiler (2.2), by their uri — which stays a photo's own through a move
     * or another's removal, where an index would not. [videos] the ones that
     * are videos, picked from the same gallery (2.8.1): they go in the same
     * album, as videos rather than photos.
     */
    data class Photos(
        val uris: List<String>,
        val spoilered: Set<String> = emptySet(),
        val videos: Set<String> = emptySet()
    ) : AttachmentDraft

    /**
     * A recording made in the composer.
     *
     * [path] is a real file in the app's cache rather than a Uri, for the same
     * reason the pickers copy what they return: TDLib opens a filesystem path.
     * [durationSeconds] travels with it because the file's own header is not
     * read anywhere, and a voice message with no length is a bubble that says
     * nothing about what tapping it costs.
     */
    data class Voice(
        val path: String,
        val durationSeconds: Int,
        /**
         * Amplitudes measured while recording, as 5-bit samples.
         *
         * Captured rather than derived: reading them back out of an encoded
         * Opus file would mean decoding it, and the recorder already has the
         * numbers as it writes.
         */
        val waveform: List<Int> = emptyList()
    ) : AttachmentDraft

    /**
     * A round video message recorded in the composer: a square video in the
     * app's cache, [length] pixels a side — Telegram draws it as a circle
     * and wants the side, as it wants a voice message's length.
     */
    data class VideoNote(
        val path: String,
        val durationSeconds: Int,
        val length: Int
    ) : AttachmentDraft
}

/**
 * The file a message carries, by TDLib's id, when it is on this phone —
 * for For geeks → Delete downloaded file (1.8). Null when the message has
 * none, or it has not been downloaded: there is nothing to free then.
 */
fun ChatMessage.downloadedFileId(): Int? = when {
    documentPath != null -> documentFileId
    audio?.path != null -> audio?.fileId
    video?.path != null -> video?.fileId
    voicePath != null -> voiceFileId
    photoPath != null && !photoPath.contains("://") -> photoFileId
    else -> null
}
