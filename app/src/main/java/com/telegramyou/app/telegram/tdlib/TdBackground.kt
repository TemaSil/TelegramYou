package com.telegramyou.app.telegram.tdlib

import com.telegramyou.app.telegram.model.ConversationBackground
import org.json.JSONObject

internal fun conversationBackground(value: JSONObject?): ConversationBackground? {
    val background = value?.optJSONObject("background") ?: return null
    val type = background.optJSONObject("type") ?: return null
    val dim = value.optInt("dark_theme_dimming").coerceIn(0, 100)
    return when (type.optString("@type")) {
        "backgroundTypeWallpaper" -> {
            val file = background.optJSONObject("document")?.optJSONObject("document") ?: return null
            val id = file.optInt("id").takeIf { it > 0 } ?: return null
            val local = file.optJSONObject("local")
            ConversationBackground(
                fileId = id,
                path = local?.takeIf { it.optBoolean("is_downloading_completed") }
                    ?.optString("path")?.takeIf { it.isNotBlank() },
                blurred = type.optBoolean("is_blurred"),
                dimPercent = dim
            )
        }
        "backgroundTypeFill", "backgroundTypePattern" -> {
            val fill = type.optJSONObject("fill") ?: return null
            val colors = when (fill.optString("@type")) {
                "backgroundFillSolid" -> listOf(fill.optInt("color", -1))
                "backgroundFillGradient" -> listOf(fill.optInt("top_color", -1), fill.optInt("bottom_color", -1))
                "backgroundFillFreeformGradient" -> {
                    val array = fill.optJSONArray("colors") ?: return null
                    if (array.length() !in 3..4) return null
                    List(array.length()) { array.optInt(it, -1) }
                }
                else -> return null
            }
            if (colors.any { it !in 0..0xFFFFFF }) return null
            val pattern = type.optString("@type") == "backgroundTypePattern"
            val file = if (pattern) background.optJSONObject("document")?.optJSONObject("document") else null
            ConversationBackground(
                colors = colors, rotation = fill.optInt("rotation_angle"), dimPercent = dim,
                fileId = file?.optInt("id")?.takeIf { it > 0 },
                path = file?.optJSONObject("local")?.takeIf { it.optBoolean("is_downloading_completed") }
                    ?.optString("path")?.takeIf { it.isNotBlank() },
                patternIntensity = if (pattern) type.optInt("intensity").coerceIn(0, 100) else null,
                inverted = pattern && type.optBoolean("is_inverted")
            )
        }
        else -> null
    }
}
