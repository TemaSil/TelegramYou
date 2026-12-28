package com.telegramyou.app.telegram.tdlib

import com.telegramyou.app.i18n.tr
import com.telegramyou.app.telegram.model.RichBlock
import com.telegramyou.app.telegram.model.RichFile
import org.json.JSONArray
import org.json.JSONObject

/** A readable text fallback for TDLib rich messages until all page blocks are supported. */
internal fun richMessageText(content: JSONObject): String =
    richBlocks(content.optJSONObject("message")?.optJSONArray("blocks"), 0).joinToString("\n\n")

internal fun unsupportedRichMessage(): String =
    tr("Rich message with unsupported content", "Форматированное сообщение с неподдерживаемым содержимым")

private const val MAX_RICH_DEPTH = 24

private fun JSONObject.richButtons() = optJSONArray("buttons").objects().mapNotNull { button ->
    richText(button.optJSONObject("text"), 0).takeIf { it.isNotBlank() }?.let { inlineButton(button, it) }
}.toList()

internal fun richMessageBlocks(content: JSONObject?): List<RichBlock> {
    if (content?.optString("@type") != "messageRichMessage") return emptyList()
    return buildList { appendCards(content.optJSONObject("message")?.optJSONArray("blocks"), 0) }
}

private fun MutableList<RichBlock>.appendCards(blocks: JSONArray?, depth: Int) {
    if (depth >= MAX_RICH_DEPTH) return
    for (block in blocks.objects()) {
        val kind = block.optString("@type")
        // Preserve actionable children instead of flattening them into the summary.
        when (kind) {
            "pageBlockDetails", "pageBlockHeader" -> {
                richText(block.optJSONObject("header"), depth + 1).takeIf { it.isNotBlank() }?.let {
                    add(RichBlock(it, heading = true))
                }
                appendCards(block.optJSONArray("blocks"), depth + 1)
                continue
            }
            "pageBlockBlockQuote", "pageBlockExpandableBlockQuote" -> {
                appendCards(block.optJSONArray("blocks"), depth + 1)
                richText(block.optJSONObject("credit"), depth + 1).takeIf { it.isNotBlank() }?.let {
                    add(RichBlock(it))
                }
                continue
            }
            "pageBlockCover" -> {
                block.optJSONObject("cover")?.let { appendCards(JSONArray().put(it), depth + 1) }
                continue
            }
        }
        val card = when (kind) {
            "pageBlockTable" -> {
                val cells = block.optJSONArray("cells") ?: continue
                val rows = (0 until cells.length()).map { i ->
                    cells.optJSONArray(i).objects().map { richText(it.optJSONObject("text"), 0) }.toList()
                }
                RichBlock(text = richText(block.optJSONObject("caption"), 0), rows = rows)
            }
            "pageBlockButtonRow" -> RichBlock(buttons = block.richButtons())
            "pageBlockAudio", "pageBlockDocument" -> {
                val key = if (kind == "pageBlockAudio") "audio" else "document"
                val info = block.optJSONObject(key)
                val data = info?.optJSONObject(key)
                val name = info?.optString("file_name").orEmpty().substringAfterLast('/').substringAfterLast('\\')
                    .takeUnless { it.isBlank() || it == "." || it == ".." } ?: tr("File", "Файл")
                val file = data?.optInt("id")?.takeIf { it > 0 }?.let { id ->
                    val local = data.optJSONObject("local")
                    RichFile(id, name, info.optString("mime_type").ifBlank { null },
                        local?.takeIf { it.optBoolean("is_downloading_completed") }?.optString("path")?.ifBlank { null })
                }
                RichBlock(text = richText(block.optJSONObject("caption")?.optJSONObject("text"), 0)
                    .ifBlank { if (file == null) name else "" }, file = file)
            }
            else -> RichBlock(richBlock(block, depth).ifBlank { unsupportedRichMessage() },
                heading = kind in setOf("pageBlockTitle", "pageBlockSectionHeading"))
        }
        add(card)
    }
}

private fun richBlocks(blocks: JSONArray?, depth: Int): List<String> =
    blocks.objects().map { richBlock(it, depth) }.filter(String::isNotBlank).toList()

private fun richBlock(block: JSONObject, depth: Int): String {
    if (depth >= MAX_RICH_DEPTH) return ""
    fun field(key: String) = richText(block.optJSONObject(key), depth + 1)
    fun nested() = richBlocks(block.optJSONArray("blocks"), depth + 1).joinToString("\n")
    fun join(vararg lines: String) = lines.filter(String::isNotBlank).joinToString("\n")
    return when (block.optString("@type")) {
        "pageBlockTitle" -> field("title")
        "pageBlockButtonRow" -> block.richButtons().joinToString(" · ") { it.text }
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
