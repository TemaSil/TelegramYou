package com.telegramyou.app.telegram.tdlib

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.telegram.model.SendOptions
import com.telegramyou.app.telegram.model.LocationContent
import com.telegramyou.app.telegram.model.ContactContent
import com.telegramyou.app.telegram.model.customEmojiIdOf
import com.telegramyou.app.telegram.model.customReactionKey
import com.telegramyou.app.telegram.model.ButtonAction
import com.telegramyou.app.telegram.model.InlineButton
import com.telegramyou.app.telegram.model.PollContent
import com.telegramyou.app.telegram.model.PollOption
import com.telegramyou.app.telegram.model.ReplyKey
import com.telegramyou.app.telegram.model.ReplyKeyboard
import com.telegramyou.app.ui.format.Presence
import com.telegramyou.app.telegram.model.ChatMessage
import com.telegramyou.app.telegram.model.EntityType
import com.telegramyou.app.telegram.model.TextEntity
import com.telegramyou.app.telegram.model.clampEntities
import com.telegramyou.app.telegram.model.MessageReaction
import com.telegramyou.app.telegram.model.LinkPreview
import com.telegramyou.app.telegram.model.ProxyKind
import com.telegramyou.app.telegram.model.ProxyServer
import com.telegramyou.app.telegram.model.StickerContent
import com.telegramyou.app.telegram.model.StickerFormat
import com.telegramyou.app.telegram.model.StoryFrame
import com.telegramyou.app.telegram.model.VideoContent
// Aliased: this class has a toggleReaction of its own, with a different job.
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * TDLib's JSON read into this app's model, and the few requests built
 * from plain values: functions of what they are handed and nothing else.
 * Out of TdLibTelegramClient, which keeps the state — the chats, the users,
 * the engine — and was near four thousand lines with these inside it.
 */

internal fun defaultNotificationSettings(): JSONObject = JSONObject()
    .put("@type", "chatNotificationSettings")
    .put("use_default_sound", true)
    .put("use_default_show_preview", true)
    .put("use_default_mute_stories", true)
    .put("use_default_story_sound", true)
    .put("use_default_show_story_poster", true)
    .put("use_default_disable_pinned_message_notifications", true)
    .put("use_default_disable_mention_notifications", true)

/**
 * TDLib expects a reply as an inputMessageReplyToMessage on the send, not
 * a bare id. Absent when nothing is being answered — passing a null
 * message_id would be rejected.
 */
internal fun JSONObject.withReplyTo(replyToId: Long?): JSONObject = apply {
    if (replyToId != null) {
        put(
            "reply_to",
            JSONObject()
                .put("@type", "inputMessageReplyToMessage")
                .put("message_id", replyToId)
        )
    }
}

internal fun storyFrame(story: JSONObject, isSeen: Boolean): StoryFrame {
    val content = story.optJSONObject("content")
    val caption = story.optJSONObject("caption")?.optString("text").orEmpty()
    val base = StoryFrame(
        id = story.optInt("id"),
        caption = caption,
        date = story.optLong("date"),
        isSeen = isSeen
    )
    return when (content?.optString("@type")) {
        "storyContentPhoto" -> {
            // The largest size: a story fills the screen.
            val sizes = content.optJSONObject("photo")?.optJSONArray("sizes")
            val file = sizes?.optJSONObject(sizes.length() - 1)?.optJSONObject("photo")
            base.copy(fileId = file?.optInt("id"), localPath = file?.localPathIfDownloaded())
        }
        "storyContentVideo" -> {
            val video = content.optJSONObject("video")
            val file = video?.optJSONObject("video")
            base.copy(
                fileId = file?.optInt("id"),
                localPath = file?.localPathIfDownloaded(),
                isVideo = true,
                durationSeconds = video?.optDouble("duration") ?: 0.0
            )
        }
        else -> base
    }
}

/** A `proxy` — server, port and a type carrying that type's credentials. */
internal fun proxyObject(proxy: ProxyServer): JSONObject {
    val type = when (proxy.kind) {
        ProxyKind.Socks5 -> JSONObject()
            .put("@type", "proxyTypeSocks5")
            .put("username", proxy.username)
            .put("password", proxy.password)
        ProxyKind.Http -> JSONObject()
            .put("@type", "proxyTypeHttp")
            .put("username", proxy.username)
            .put("password", proxy.password)
            .put("http_only", false)
        ProxyKind.MtProto -> JSONObject()
            .put("@type", "proxyTypeMtproto")
            .put("secret", proxy.secret)
    }
    return JSONObject()
        .put("@type", "proxy")
        .put("server", proxy.server)
        .put("port", proxy.port)
        .put("type", type)
}

/** A TDLib `sticker`, read into the model the screens draw. */
internal fun stickerOf(sticker: JSONObject): StickerContent {
    val file = sticker.optJSONObject("sticker")
    val thumbnail = sticker.optJSONObject("thumbnail")?.optJSONObject("file")
    return StickerContent(
        id = sticker.optInt64("id"),
        emoji = sticker.optString("emoji"),
        format = when (sticker.optJSONObject("format")?.optString("@type")) {
            "stickerFormatTgs" -> StickerFormat.Tgs
            "stickerFormatWebm" -> StickerFormat.Webm
            else -> StickerFormat.Webp
        },
        width = sticker.optInt("width", 512),
        height = sticker.optInt("height", 512),
        fileId = file?.optInt("id")?.takeIf { it != 0 },
        path = file?.localPathIfDownloaded(),
        thumbFileId = thumbnail?.optInt("id")?.takeIf { it != 0 },
        thumbPath = thumbnail?.localPathIfDownloaded(),
        customEmojiId = sticker.optJSONObject("full_type")?.optInt64("custom_emoji_id") ?: 0L,
        setId = sticker.optInt64("set_id")
    )
}

/** A set's own picture, drawn the way a sticker of the same format is. */
internal fun stickerFromThumbnail(thumbnail: JSONObject, title: String): StickerContent? {
    val file = thumbnail.optJSONObject("file") ?: return null
    val fileId = file.optInt("id").takeIf { it != 0 } ?: return null
    return StickerContent(
        emoji = title.take(1),
        format = when (thumbnail.optJSONObject("format")?.optString("@type")) {
            "thumbnailFormatTgs" -> StickerFormat.Tgs
            "thumbnailFormatWebm" -> StickerFormat.Webm
            else -> StickerFormat.Webp
        },
        width = thumbnail.optInt("width"),
        height = thumbnail.optInt("height"),
        fileId = fileId,
        path = file.localPathIfDownloaded(),
        // A webm cover has no still of its own; drawn as its title's
        // first letter until this client plays video stickers.
        thumbFileId = null
    )
}

/**
 * A file on this device, as TDLib takes one.
 *
 * Photos, documents and voice notes each wrap it in an object of their
 * own — `inputPhoto`, `inputDocument`, `inputVoiceNote` — since the TDLib
 * this app is built with. Handing TDLib the bare file where one of those
 * belongs is what made every photo fail with "Input file is not
 * specified": it looked inside for a file and found none.
 */
internal fun localFile(path: String): JSONObject =
    JSONObject().put("@type", "inputFileLocal").put("path", path)

/**
 * [options] onto a request that sends a message — `sendMessage` or
 * `sendMessageAlbum`; anything else is left alone. A time it was already
 * scheduled for stands: "when online" is for a message going now.
 */
internal fun JSONObject.withSendOptions(options: SendOptions): JSONObject = apply {
    if (options.isPlain) return@apply
    if (optString("@type") != "sendMessage" && optString("@type") != "sendMessageAlbum") return@apply
    val sending = optJSONObject("options") ?: JSONObject().put("@type", "messageSendOptions")
    if (options.silent) sending.put("disable_notification", true)
    if (options.whenOnline && sending.optJSONObject("scheduling_state") == null) {
        sending.put("scheduling_state", JSONObject().put("@type", "messageSchedulingStateSendWhenOnline"))
    }
    put("options", sending)
}

internal fun inputPhoto(path: String): JSONObject =
    JSONObject().put("@type", "inputPhoto").put("photo", localFile(path))

/** A video file on this phone, with its length and size, as TDLib's `inputVideo`. */
internal fun inputVideo(path: String, durationSeconds: Int, width: Int, height: Int): JSONObject =
    JSONObject()
        .put("@type", "inputVideo")
        .put("video", localFile(path))
        .put("added_sticker_file_ids", JSONArray())
        .put("duration", durationSeconds)
        .put("width", width)
        .put("height", height)
        .put("supports_streaming", true)

/** A TDLib `userStatus`, read into the tested model in :core. */
internal fun presenceOf(user: JSONObject): Presence {
    val status = user.optJSONObject("status") ?: return Presence.Unknown
    return when (status.optString("@type")) {
        "userStatusOnline" -> Presence.Online(status.optLong("expires"))
        "userStatusOffline" -> Presence.Offline(status.optLong("was_online"))
        "userStatusRecently" -> Presence.Recently
        "userStatusLastWeek" -> Presence.WithinWeek
        "userStatusLastMonth" -> Presence.WithinMonth
        else -> Presence.Unknown
    }
}

internal fun nowSeconds(): Long = System.currentTimeMillis() / 1000

internal fun feedPreview(message: JSONObject?): com.telegramyou.app.telegram.model.FeedPreview? {
    val content = message?.optJSONObject("content") ?: return null
    val kind = content.optString("@type")
    val formatted = content.optJSONObject(if (kind == "messageText") "text" else "caption")
    val entities = formatted?.optJSONArray("entities")
    if (content.optBoolean("has_spoiler") || content.optBoolean("is_secret") ||
        message.optJSONObject("self_destruct_type") != null ||
        (0 until (entities?.length() ?: 0)).any {
            entities?.optJSONObject(it)?.optJSONObject("type")?.optString("@type") == "textEntityTypeSpoiler"
        }
    ) return com.telegramyou.app.telegram.model.FeedPreview(tr("Spoiler", "Спойлер"))
    // Never initiate downloads just because a folder is displayed.
    val media = when (kind) {
        "messagePhoto" -> {
            val sizes = content.optJSONObject("photo")?.optJSONArray("sizes")
            ((sizes?.length() ?: 0) - 1 downTo 0).firstNotNullOfOrNull {
                sizes?.optJSONObject(it)?.let { size ->
                    size.optJSONObject("photo")?.localPathIfDownloaded()?.let { it to size }
                }
            }
        }
        "messageVideo" -> content.optJSONObject("video")?.optJSONObject("thumbnail")?.let { thumb ->
            thumb.optJSONObject("file")?.localPathIfDownloaded()?.let { it to thumb }
        }
        else -> null
    }
    val path = media?.first
    val ratio = media?.second?.let {
        val width = it.optInt("width")
        val height = it.optInt("height")
        if (width > 0 && height > 0) width.toFloat() / height else null
    }
    val caption = content.optJSONObject("caption")?.optString("text")?.takeIf { it.isNotBlank() }
    if (path == null && caption == null) return null
    return com.telegramyou.app.telegram.model.FeedPreview(caption, path, ratio)
}

internal fun previewText(message: JSONObject?): String {
    message ?: return ""
    val content = message.optJSONObject("content") ?: return ""
    return when (content.optString("@type")) {
        "messageRichMessage" -> richMessageText(content).lineSequence()
            .firstOrNull { it.isNotBlank() } ?: unsupportedRichMessage()
        "messageText" -> content.optJSONObject("text")?.optString("text").orEmpty()
        "messageAnimatedEmoji" -> content.optString("emoji")
        "messagePhoto" -> tr("🖼 Photo", "🖼 Фото")
        "messageVideo" -> tr("🎬 Video", "🎬 Видео")
        "messageAnimation" -> "GIF"
        "messageVideoNote" -> tr("Video message", "Видеосообщение")
        "messageDocument" -> "📎 ${content.optJSONObject("document")?.optString("file_name") ?: tr("File", "Файл")}"
        "messageVoiceNote" -> tr("🎤 Voice", "🎤 Голосовое")
        "messageSticker" -> content.optJSONObject("sticker")?.optString("emoji")
            ?.takeIf { it.isNotBlank() }?.let { tr("$it Sticker", "$it Стикер") } ?: tr("Sticker", "Стикер")
        "messageAudio" -> "🎵 " + (content.optJSONObject("audio")?.let { audio ->
            audio.optString("title").ifBlank { audio.optString("file_name") }
        }?.takeIf { it.isNotBlank() } ?: tr("Audio", "Аудио"))
        "messageContact" -> "👤 " + (content.optJSONObject("contact")?.let(::contactOf)?.displayName
            ?.takeIf { it.isNotBlank() } ?: tr("Contact", "Контакт"))
        "messageLocation" -> tr("📍 Location", "📍 Геопозиция")
        "messageVenue" -> "📍 " + (content.optJSONObject("venue")?.optString("title")?.takeIf { it.isNotBlank() } ?: tr("Location", "Геопозиция"))
        "messageChecklist" -> "☑️ " + (content.optJSONObject("list")?.optJSONObject("title")?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: tr("Checklist", "Чек-лист"))
        "messagePoll" -> "📊 " + (content.optJSONObject("poll")?.textOf("question")
            ?.takeIf { it.isNotBlank() } ?: tr("Poll", "Опрос"))
        else -> content.optString("@type").removePrefix("message")
    }
}

/**
 * Telegram's own card for a link in a message.
 *
 * Only on a text message: a photo with a link in its caption gets no
 * `web_page` from the server, and inventing one here would mean fetching
 * the page from the phone.
 *
 * Use the server's photo sizes and poster files. Never resolve a URL here.
 */
internal fun linkPreview(content: JSONObject?): LinkPreview? {
    // `link_preview` since TDLib renamed webPage; `web_page` kept for an
    // older library.
    val page = content?.optJSONObject("link_preview")
        ?: content?.optJSONObject("web_page")
        ?: return null
    val type = page.optJSONObject("type") ?: page
    val media = type.optJSONArray("media")?.optJSONObject(0) ?: type
    val kind = media.optString("@type")
    val embedded = kind == "linkPreviewTypeEmbeddedVideoPlayer"
    val video = (media.optJSONObject("video")?.let { mappedVideo(it, "video") }
        ?: media.optJSONObject("video_note")?.let { mappedVideo(it, "video") }
        ?: media.optJSONObject("animation")?.let { mappedVideo(it, "animation") })
        ?.takeIf { it.fileId != null || it.path != null }
    val photo = media.optJSONObject("cover") ?: media.optJSONObject("photo")
        ?: media.optJSONObject("thumbnail") ?: page.optJSONObject("photo")
    val sizes = photo?.optJSONArray("sizes")
    // Pick the smallest size that fills a bubble, falling back to the largest available.
    val candidates = (0 until (sizes?.length() ?: 0)).mapNotNull { sizes?.optJSONObject(it) }
        .filter { (it.optJSONObject("photo")?.optInt("id") ?: 0) != 0 }
        .sortedBy { it.optInt("width") }
    val size = candidates.firstOrNull { it.optInt("width") >= 640 } ?: candidates.lastOrNull()
    val file = size?.optJSONObject("photo")
    val width = size?.optInt("width") ?: media.optInt("width")
    val height = size?.optInt("height") ?: media.optInt("height")
    val preview = LinkPreview(
        photoPath = file?.localPathIfDownloaded() ?: video?.thumbPath,
        photoFileId = file?.optInt("id") ?: video?.thumbFileId,
        aspect = if (width > 0 && height > 0) width.toFloat() / height else video?.aspect ?: 16f / 9f,
        mini = photo?.miniThumbnail() ?: video?.mini,
        video = video,
        externalVideo = video == null && (embedded || kind == "linkPreviewTypeVideo"),
        duration = video?.durationSeconds ?: media.optInt("duration"),
        url = page.optString("url"),
        siteName = page.optString("site_name"),
        title = page.optString("title"),
        description = page.optJSONObject("description")?.optString("text").orEmpty()
    )
    // A card holding nothing but the URL says less than the link already
    // in the message text.
    return preview.takeIf { it.hasContent }
}

/**
 * Fills in the text and author of quoted messages from the same window.
 *
 * TDLib puts only an id in reply_to, so the quote has to be looked up.
 * Anything referring outside the loaded window stays unresolved and the
 * bubble shows a neutral placeholder — fetching each one separately would
 * mean a request per reply on every chat open.
 */
internal fun resolveReplies(messages: List<ChatMessage>): List<ChatMessage> {
    if (messages.none { it.replyToId != null }) return messages
    val byId = messages.associateBy { it.id }
    return messages.map { message ->
        val target = message.replyToId?.let { byId[it] } ?: return@map message
        message.copy(
            // A quote the sender chose wins over the original's text.
            replyToText = message.replyToText ?: target.text,
            replyToSender = target.senderName
        )
    }
}

/**
 * The words a message's content shows: its text, or a media caption with
 * a fallback where the caption is empty. Null for content with no words
 * of its own — which is how an edit that did not touch them is told
 * apart from one that did.
 */
internal fun contentText(content: JSONObject?): String? = when (content?.optString("@type")) {
    "messageRichMessage" -> richMessageText(content).ifBlank { unsupportedRichMessage() }
    "messageText" -> content.optJSONObject("text")?.optString("text").orEmpty()
    "messageAnimatedEmoji" -> content.optString("emoji")
    "messagePhoto" -> content.optJSONObject("caption")?.optString("text").orEmpty()
        .ifBlank { "Photo" }
    "messageDocument" -> content.optJSONObject("caption")?.optString("text").orEmpty()
        .ifBlank { content.optJSONObject("document")?.optString("file_name").orEmpty() }
    "messageVideo", "messageVoiceNote", "messageAudio", "messageAnimation" ->
        content.optJSONObject("caption")?.optString("text")
    else -> null
}

/** The formatted text a content carries: a text's own, or a caption. */
internal fun formattedOf(content: JSONObject?): JSONObject? = when (content?.optString("@type")) {
    "messageText" -> content.optJSONObject("text")
    null -> null
    else -> content.optJSONObject("caption")
}

/**
 * A `formattedText`'s entities, for [text] as the bubble shows it. When
 * the bubble shows something other than the formatted text itself — a
 * caption's fallback, a file name — the entities belong to other words
 * and none are kept.
 */
internal fun entitiesOf(formatted: JSONObject?, text: String): List<TextEntity> {
    if (formatted == null || formatted.optString("text") != text) return emptyList()
    val array = formatted.optJSONArray("entities") ?: return emptyList()
    val entities = (0 until array.length()).mapNotNull { index ->
        val entity = array.optJSONObject(index) ?: return@mapNotNull null
        val type = entity.optJSONObject("type") ?: return@mapNotNull null
        val kind = when (type.optString("@type")) {
            "textEntityTypeBold" -> EntityType.Bold
            "textEntityTypeItalic" -> EntityType.Italic
            "textEntityTypeUnderline" -> EntityType.Underline
            "textEntityTypeStrikethrough" -> EntityType.Strikethrough
            "textEntityTypeSpoiler" -> EntityType.Spoiler
            "textEntityTypeCode" -> EntityType.Code
            "textEntityTypePre", "textEntityTypePreCode" -> EntityType.Pre
            "textEntityTypeBlockQuote", "textEntityTypeExpandableBlockQuote" -> EntityType.BlockQuote
            "textEntityTypeUrl" -> EntityType.Url
            "textEntityTypeTextUrl" -> EntityType.TextUrl(type.optString("url"))
            "textEntityTypeEmailAddress" -> EntityType.Email
            "textEntityTypePhoneNumber" -> EntityType.Phone
            "textEntityTypeMention" -> EntityType.Mention
            "textEntityTypeMentionName" -> EntityType.MentionName(type.optLong("user_id"))
            "textEntityTypeHashtag" -> EntityType.Hashtag
            "textEntityTypeCashtag" -> EntityType.Cashtag
            "textEntityTypeBotCommand" -> EntityType.BotCommand
            "textEntityTypeCustomEmoji" -> EntityType.CustomEmoji(type.optInt64("custom_emoji_id"))
            else -> return@mapNotNull null
        }
        TextEntity(entity.optInt("offset"), entity.optInt("length"), kind)
    }
    return clampEntities(text, entities)
}

/**
 * A `formattedText`'s words, or a plain string where an older TDLib
 * still sends one — a poll's question and options changed from one to
 * the other.
 */
internal fun JSONObject.textOf(key: String): String = when (val value = opt(key)) {
    is JSONObject -> value.optString("text")
    is String -> value
    else -> ""
}

internal fun pollOf(poll: JSONObject?): PollContent? {
    if (poll == null) return null
    val options = poll.optJSONArray("options") ?: JSONArray()
    val type = poll.optJSONObject("type")
    val isQuiz = type?.optString("@type") == "pollTypeQuiz"
    // Newer TDLib lists every right answer; an older one had exactly one.
    val correct = type?.optJSONArray("correct_option_ids")
        ?.let { ids -> (0 until ids.length()).map { ids.optInt(it) }.toSet() }
        ?: type?.optInt("correct_option_id", -1)?.takeIf { it >= 0 }?.let { setOf(it) }
        ?: emptySet()
    return PollContent(
        id = poll.optInt64("id"),
        question = poll.textOf("question"),
        options = (0 until options.length()).mapNotNull { index ->
            val option = options.optJSONObject(index) ?: return@mapNotNull null
            PollOption(
                text = option.textOf("text"),
                voterCount = option.optInt("voter_count"),
                percentage = option.optInt("vote_percentage"),
                isChosen = option.optBoolean("is_chosen")
            )
        },
        totalVoters = poll.optInt("total_voter_count"),
        isAnonymous = poll.optBoolean("is_anonymous", true),
        allowsMultiple = poll.optBoolean("allows_multiple_answers") ||
            type?.optBoolean("allow_multiple_answers") == true,
        allowsRevoting = poll.optBoolean("allows_revoting", true),
        isQuiz = isQuiz,
        correctOptions = correct,
        explanation = type?.optJSONObject("explanation")?.optString("text").orEmpty(),
        isClosed = poll.optBoolean("is_closed"),
        canSeeResults = if (poll.has("can_see_results")) poll.optBoolean("can_see_results") else null,
        optionOrder = poll.optJSONArray("option_order")?.let { order ->
            List(order.length()) { order.optInt(it, -1) }
        }.orEmpty()
    )
}

/** A bot's inline buttons; empty for anything that is not a set of them. */
internal fun inlineKeyboardOf(markup: JSONObject?): List<List<InlineButton>> {
    if (markup?.optString("@type") != "replyMarkupInlineKeyboard") return emptyList()
    return rowsOf(markup) { button -> inlineButton(button, button.optString("text")) }
}

internal fun inlineButton(button: JSONObject, label: String): InlineButton {
        val type = button.optJSONObject("type")
        val action = when (type?.optString("@type")) {
            "inlineKeyboardButtonTypeUrl" -> ButtonAction.OpenUrl(type.optString("url"))
            // Opened as the link it is: logging in through it needs a
            // web view of Telegram's own, which this client does not have.
            "inlineKeyboardButtonTypeLoginUrl" -> ButtonAction.OpenUrl(type.optString("url"))
            // A Mini App, opened in the client (2.0).
            "inlineKeyboardButtonTypeWebApp" -> ButtonAction.WebApp(type.optString("url"))
            "inlineKeyboardButtonTypeCallback" -> ButtonAction.Callback(type.optString("data"))
            "inlineKeyboardButtonTypeCopyText" -> ButtonAction.CopyText(type.optString("text"))
            else -> ButtonAction.Unsupported
        }
        return InlineButton(label, action)
}

/** A bot's keyboard under the composer; null for any other markup. */
internal fun replyKeyboardOf(markup: JSONObject?): ReplyKeyboard? {
    if (markup?.optString("@type") != "replyMarkupShowKeyboard") return null
    return ReplyKeyboard(
        rows = rowsOf(markup) { button ->
            ReplyKey(
                text = button.optString("text"),
                sendsText = button.optJSONObject("type")?.optString("@type")
                    .let { it == null || it == "keyboardButtonTypeText" }
            )
        },
        placeholder = markup.optString("input_field_placeholder"),
        oneTime = markup.optBoolean("one_time")
    )
}

internal fun <T> rowsOf(markup: JSONObject, button: (JSONObject) -> T): List<List<T>> {
    val rows = markup.optJSONArray("rows") ?: return emptyList()
    return (0 until rows.length()).mapNotNull { r ->
        val row = rows.optJSONArray(r) ?: return@mapNotNull null
        (0 until row.length()).mapNotNull { index -> row.optJSONObject(index)?.let { button(it) } }
            .takeIf { it.isNotEmpty() }
    }
}

/**
 * Reads `messageVideo` into the model, or answers null for anything else.
 *
 * Two files, and they arrive on different schedules. The poster is a
 * thumbnail a few kilobytes wide and is fetched as soon as the bubble is
 * on screen; the video behind it is not fetched until somebody asks for
 * it, because a chat scrolled past should not pull down a hundred
 * megabytes of things nobody watched.
 *
 * The duration and the dimensions come with the message itself, so the
 * bubble knows its shape and its length before either file exists —
 * which is what lets it reserve the space rather than jump when the
 * poster lands.
 */
/**
 * A video, a GIF or a round video message: the same four files-and-sizes
 * under three different names. A GIF keeps its file under `animation`,
 * and a video message is square, with one `length` for both sides.
 */
internal fun motionVideoOf(content: JSONObject?): VideoContent? {
    if (content?.optString("@type") != "messagePhoto" || content.optBoolean("is_secret")) return null
    val clip = content.optJSONObject("video") ?: return null
    return mappedVideo(clip, "video").takeIf { it.fileId != null || it.path != null }
}

internal fun videoContent(content: JSONObject?): VideoContent? {
    val (video, fileKey) = when (content?.optString("@type")) {
        "messageVideo" -> content.optJSONObject("video") to "video"
        "messageAnimation" -> content.optJSONObject("animation") to "animation"
        "messageVideoNote" -> content.optJSONObject("video_note") to "video"
        else -> null to ""
    }
    return video?.let { mappedVideo(it, fileKey) }
}

private fun mappedVideo(video: JSONObject, fileKey: String): VideoContent {
    val length = video.optInt("length")
    val width = video.optInt("width").takeIf { it > 0 } ?: length
    val height = video.optInt("height").takeIf { it > 0 } ?: length
    val thumbnail = video.optJSONObject("thumbnail")?.optJSONObject("file")
    val file = video.optJSONObject(fileKey)
    return VideoContent(
        durationSeconds = video.optInt("duration"),
        aspect = if (width > 0 && height > 0) width.toFloat() / height else 16f / 9f,
        thumbFileId = thumbnail?.optInt("id")?.takeIf { it != 0 },
        thumbPath = thumbnail?.localPathIfDownloaded(),
        fileId = file?.optInt("id")?.takeIf { it != 0 },
        path = file?.localPathIfDownloaded(),
        mini = video.miniThumbnail()
    )
}

/**
 * A `minithumbnail`'s JPEG, as the Base64 TDLib's JSON already carries it
 * in; null where the object has none.
 */
internal fun JSONObject.miniThumbnail(): String? =
    optJSONObject("minithumbnail")?.optString("data")?.takeIf { it.isNotBlank() }

/**
 * The path of a TDLib `file`, but only once all of it is here.
 *
 * A partially downloaded file has a path too, and it points at bytes that
 * are still arriving — handing that to a player is how you get a video
 * that plays for two seconds and stops.
 */
internal fun JSONObject.localPathIfDownloaded(): String? = optJSONObject("local")
    ?.takeIf { it.optBoolean("is_downloading_completed") }
    ?.optString("path")
    ?.takeIf { it.isNotBlank() }
    // And still there. A chat or a user is cached as TDLib last described
    // it, and Settings → Storage deleting the files does not redescribe them:
    // the cached object kept calling a deleted avatar downloaded, nothing
    // asked for it again, and every avatar went blank until a restart (1.6.10).
    ?.takeIf { java.io.File(it).exists() }

/**
 * Reactions hang off interaction_info, alongside view and forward counts,
 * and are absent on the overwhelming majority of messages.
 *
 * Custom-emoji reactions (Premium's) are read too, under their key
 * (customReactionKey); the chip fetches the emoji's sticker to draw it.
 * They were left out once, which hid every one a friend with Premium put
 * on a message.
 */
/** A TDLib ReactionType as this client's key, or null for one it does not draw (paid stars). */
internal fun reactionKeyOf(type: JSONObject?): String? = when (type?.optString("@type")) {
    "reactionTypeEmoji" -> type.optString("emoji").takeIf { it.isNotBlank() }
    "reactionTypeCustomEmoji" -> type.optInt64("custom_emoji_id").takeIf { it != 0L }?.let(::customReactionKey)
    else -> null
}

/** This client's key as a TDLib ReactionType. */
internal fun reactionTypeOf(key: String): JSONObject {
    val customId = customEmojiIdOf(key)
    return if (customId != null) {
        JSONObject().put("@type", "reactionTypeCustomEmoji").put("custom_emoji_id", customId)
    } else {
        JSONObject().put("@type", "reactionTypeEmoji").put("emoji", key)
    }
}

internal fun parseReactions(interactionInfo: JSONObject?): List<MessageReaction> {
    val array = interactionInfo
        ?.optJSONObject("reactions")
        ?.optJSONArray("reactions")
        ?: return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        val reaction = array.optJSONObject(index) ?: return@mapNotNull null
        val emoji = reactionKeyOf(reaction.optJSONObject("type")) ?: return@mapNotNull null
        MessageReaction(
            emoji = emoji,
            count = reaction.optInt("total_count"),
            isChosen = reaction.optBoolean("is_chosen")
        )
    }
}

/**
 * The biggest size Telegram offers for a photo.
 *
 * A messagePhoto carries several, smallest first — thumbnails through to
 * the original. The last is the one worth showing: anything smaller is
 * visibly soft at the width a bubble draws it, and TDLib downsamples on
 * request anyway.
 */
internal fun largestPhotoSize(content: JSONObject?): JSONObject? {
    val sizes = content?.optJSONObject("photo")?.optJSONArray("sizes") ?: return null
    return sizes.optJSONObject(sizes.length() - 1)
}

internal fun formatTime(epochSec: Int): String {
    if (epochSec <= 0) return ""
    val date = Date(epochSec * 1000L)
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return fmt.format(date)
}

/** A TDLib `contact`: a name, a number, and a user id where they are on Telegram. */
internal fun contactOf(contact: JSONObject): ContactContent = ContactContent(
    firstName = contact.optString("first_name"),
    lastName = contact.optString("last_name"),
    phoneNumber = contact.optString("phone_number"),
    userId = contact.optLong("user_id")
)

/**
 * A `messageLocation`'s place, or a `messageVenue`'s with its name and
 * address; null for any other content.
 */
internal fun locationOf(content: JSONObject): LocationContent? = when (content.optString("@type")) {
    "messageLocation" -> content.optJSONObject("location")?.let { point ->
        LocationContent(
            latitude = point.optDouble("latitude"),
            longitude = point.optDouble("longitude"),
            isLive = content.optInt("live_period") > 0
        )
    }
    "messageVenue" -> content.optJSONObject("venue")?.let { venue ->
        val point = venue.optJSONObject("location") ?: return@let null
        LocationContent(
            latitude = point.optDouble("latitude"),
            longitude = point.optDouble("longitude"),
            title = venue.optString("title"),
            address = venue.optString("address")
        )
    }
    else -> null
}

/**
 * The animation behind a `messageAnimatedEmoji` — Telegram's own sticker
 * for a message that is one emoji — or null when the content is something
 * else or the server sent none for this emoji.
 */
internal fun animatedEmojiSticker(content: JSONObject?): JSONObject? =
    content?.takeIf { it.optString("@type") == "messageAnimatedEmoji" }
        ?.optJSONObject("animated_emoji")
        ?.optJSONObject("sticker")

/**
 * One of an inline bot's results (2.0): what it is, its words, and a
 * picture for it where there is one Android can draw — a JPEG, WebP or PNG
 * thumbnail; an MP4 or animated one is left out and the row goes without.
 */
internal fun inlineResultOf(result: JSONObject?): com.telegramyou.app.telegram.model.InlineResult? {
    if (result == null) return null
    val id = result.optString("id").takeIf { it.isNotBlank() } ?: return null
    fun still(thumbnail: JSONObject?): JSONObject? = thumbnail?.takeIf {
        it.optJSONObject("format")?.optString("@type") in STILL_THUMBNAILS
    }?.optJSONObject("file")
    fun smallest(photo: JSONObject?): JSONObject? {
        val sizes = photo?.optJSONArray("sizes") ?: return null
        return List(sizes.length()) { sizes.optJSONObject(it) }
            .filterNotNull()
            .sortedBy { it.optInt("width") }
            .firstOrNull { it.optInt("width") >= 160 }
            ?.optJSONObject("photo")
            ?: sizes.optJSONObject(sizes.length() - 1)?.optJSONObject("photo")
    }
    val kind: com.telegramyou.app.telegram.model.InlineResultKind
    val title: String
    val description: String
    val thumb: JSONObject?
    when (result.optString("@type")) {
        "inlineQueryResultArticle" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Article
            title = result.optString("title")
            description = result.optString("description")
            thumb = still(result.optJSONObject("thumbnail"))
        }
        "inlineQueryResultPhoto" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Photo
            title = result.optString("title")
            description = result.optString("description")
            thumb = smallest(result.optJSONObject("photo"))
        }
        "inlineQueryResultAnimation" -> {
            val animation = result.optJSONObject("animation")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Gif
            title = result.optString("title")
            description = ""
            thumb = still(animation?.optJSONObject("thumbnail"))
        }
        "inlineQueryResultVideo" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Video
            title = result.optString("title")
            description = result.optString("description")
            thumb = still(result.optJSONObject("video")?.optJSONObject("thumbnail"))
        }
        "inlineQueryResultSticker" -> {
            val sticker = result.optJSONObject("sticker")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Sticker
            title = sticker?.optString("emoji").orEmpty()
            description = ""
            thumb = still(sticker?.optJSONObject("thumbnail"))
                ?: sticker?.takeIf { it.optJSONObject("format")?.optString("@type") == "stickerFormatWebp" }
                    ?.optJSONObject("sticker")
        }
        "inlineQueryResultAudio" -> {
            val audio = result.optJSONObject("audio")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Audio
            title = audio?.optString("title")?.ifBlank { null } ?: audio?.optString("file_name").orEmpty()
            description = audio?.optString("performer").orEmpty()
            thumb = still(audio?.optJSONObject("album_cover_thumbnail"))
        }
        "inlineQueryResultVoiceNote" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Voice
            title = result.optString("title").ifBlank { "Voice message" }
            description = ""
            thumb = null
        }
        "inlineQueryResultDocument" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Document
            title = result.optString("title")
            description = result.optString("description")
            thumb = still(result.optJSONObject("document")?.optJSONObject("thumbnail"))
        }
        "inlineQueryResultLocation" -> {
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Place
            title = result.optString("title")
            description = ""
            thumb = still(result.optJSONObject("thumbnail"))
        }
        "inlineQueryResultVenue" -> {
            val venue = result.optJSONObject("venue")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Place
            title = venue?.optString("title").orEmpty()
            description = venue?.optString("address").orEmpty()
            thumb = still(result.optJSONObject("thumbnail"))
        }
        "inlineQueryResultContact" -> {
            val contact = result.optJSONObject("contact")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Contact
            title = listOfNotNull(contact?.optString("first_name"), contact?.optString("last_name"))
                .filter { it.isNotBlank() }.joinToString(" ")
            description = contact?.optString("phone_number").orEmpty()
            thumb = still(result.optJSONObject("thumbnail"))
        }
        "inlineQueryResultGame" -> {
            val game = result.optJSONObject("game")
            kind = com.telegramyou.app.telegram.model.InlineResultKind.Game
            title = game?.optString("title").orEmpty()
            description = game?.optString("description").orEmpty()
            thumb = smallest(game?.optJSONObject("photo"))
        }
        else -> return null
    }
    return com.telegramyou.app.telegram.model.InlineResult(
        id = id,
        kind = kind,
        title = title,
        description = description,
        thumbFileId = thumb?.optInt("id")?.takeIf { it != 0 },
        thumbPath = thumb?.localPathIfDownloaded()
    )
}

private val STILL_THUMBNAILS = setOf("thumbnailFormatJpeg", "thumbnailFormatWebp", "thumbnailFormatPng")
