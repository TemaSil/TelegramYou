package com.telegramyou.app.telegram.tdlib

import com.telegramyou.app.i18n.tr
import org.json.JSONArray
import org.json.JSONObject

/** A readable text fallback for TDLib rich messages until all page blocks are supported. */
internal fun richMessageText(content: JSONObject): String =
    richBlocks(content.optJSONObject("message")?.optJSONArray("blocks"), 0).joinToString("\n\n")

internal fun unsupportedRichMessage(): String =
    tr("Rich message with unsupported content", "Форматированное сообщение с неподдерживаемым содержимым")

private const val MAX_RICH_DEPTH = 24

private fun richBlocks(blocks: JSONArray?, depth: Int): List<String> =
    blocks.objects().map { richBlock(it, depth) }.filter(String::isNotBlank).toList()

private fun richBlock(block: JSONObject, depth: Int): String {
    if (depth >= MAX_RICH_DEPTH) return ""
    fun field(key: String) = richText(block.optJSONObject(key), depth + 1)
    fun nested() = richBlocks(block.optJSONArray("blocks"), depth + 1).joinToString("\n")
    fun join(vararg lines: String) = lines.filter(String::isNotBlank).joinToString("\n")
    return when (block.optString("@type")) {
        "pageBlockTitle" -> field("title")
        "pageBlockSubtitle" -> field("subtitle")
        "pageBlockHeader", "pageBlockDetails" -> join(field("header"), nested())
        "pageBlockSubheader" -> field("subheader")
        "pageBlockKicker" -> field("kicker")
        "pageBlockFooter" -> field("footer")
        "pageBlockAuthorDate" -> field("author")
        "pageBlockParagraph", "pageBlockPreformatted", "pageBlockSectionHeading" -> field("text")
        "pageBlockBlockQuote", "pageBlockExpandableBlockQuote" -> join(nested(), field("credit"))
        "pageBlockPullQuote" -> join(field("text"), field("credit"))
        "pageBlockList" -> block.optJSONArray("items").objects().mapNotNull { item ->
            val text = richBlocks(item.optJSONArray("blocks"), depth + 1).joinToString("\n")
            text.takeIf(String::isNotBlank)?.let { "${item.optString("label").ifBlank { "•" }} $it" }
        }.joinToString("\n")
        "pageBlockCover" -> block.optJSONObject("cover")?.let { richBlock(it, depth + 1) }.orEmpty()
        "pageBlockTable" -> join(field("caption"), (block.optJSONArray("cells") ?: JSONArray()).let { rows ->
            (0 until rows.length()).map { index ->
                rows.optJSONArray(index).objects().map { richText(it.optJSONObject("text"), depth + 1) }
                    .joinToString(" | ")
            }.filter(String::isNotBlank).joinToString("\n")
        })
        "pageBlockCollage", "pageBlockSlideshow", "pageBlockEmbeddedPost",
        "pageBlockPhoto", "pageBlockVideo", "pageBlockAnimation", "pageBlockAudio",
        "pageBlockVoiceNote", "pageBlockDocument", "pageBlockEmbedded", "pageBlockMap" -> {
            val caption = block.optJSONObject("caption")
            join(nested(), richText(caption?.optJSONObject("text"), depth + 1),
                tr("[Embedded content]", "[Встроенное содержимое]"))
        }
        else -> ""
    }
}

private fun richText(text: JSONObject?, depth: Int): String {
    if (text == null || depth >= MAX_RICH_DEPTH) return ""
    return when (text.optString("@type")) {
        "richTextPlain" -> text.optString("text")
        "richTexts" -> text.optJSONArray("texts").objects().joinToString("") { richText(it, depth + 1) }
        "richTextCustomEmoji" -> text.optString("alternative_text")
        "richTextSpoiler" -> tr("[Spoiler]", "[Спойлер]")
        else -> richText(text.optJSONObject("text"), depth + 1)
    }
}

private fun JSONArray?.objects(): Sequence<JSONObject> = if (this == null) emptySequence()
    else (0 until length()).asSequence().mapNotNull(::optJSONObject)
