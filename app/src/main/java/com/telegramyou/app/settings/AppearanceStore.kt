package com.telegramyou.app.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.telegramyou.app.ui.theme.Accents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Where the appearance choice is kept between launches.
 *
 * SharedPreferences rather than DataStore: a handful of values, read once at startup
 * and written when a switch is flipped. DataStore would be a dependency and a
 * coroutine boundary for something the platform already does synchronously in
 * memory after the first read.
 *
 * The flow is the source of truth for the whole app — the activity collects it
 * to pick a colour scheme, and the settings screen collects it to draw the
 * controls — so a change is on screen before the write to disk finishes.
 */
class AppearanceStore(context: Context) {

    private val appContext = context.applicationContext

    private val preferences =
        appContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    fun setTheme(choice: ThemeChoice) {
        _settings.update { it.copy(theme = choice) }
        preferences.edit().putString(KEY_THEME, choice.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _settings.update { it.copy(dynamicColor = enabled) }
        preferences.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
    }

    fun setShapedAvatars(enabled: Boolean) {
        _settings.update { it.copy(shapedAvatars = enabled) }
        preferences.edit().putBoolean(KEY_SHAPED_AVATARS, enabled).apply()
    }

    fun setChatFeed(enabled: Boolean) {
        _settings.update { it.copy(chatFeed = enabled) }
        preferences.edit().putBoolean(KEY_CHAT_FEED, enabled).apply()
    }

    fun setTwoLinePreviews(enabled: Boolean) {
        _settings.update { it.copy(twoLinePreviews = enabled) }
        preferences.edit().putBoolean(KEY_TWO_LINE_PREVIEWS, enabled).apply()
    }

    fun setMaterialGlass(enabled: Boolean) {
        _settings.update { it.copy(materialGlass = enabled) }
        preferences.edit().putBoolean(KEY_MATERIAL_GLASS, enabled).apply()
    }

    fun setReduceMotion(enabled: Boolean) {
        _settings.update { it.copy(reduceMotion = enabled) }
        preferences.edit().putBoolean(KEY_REDUCE_MOTION, enabled).apply()
    }

    fun setCoverMoves(enabled: Boolean) {
        _settings.update { it.copy(coverMoves = enabled) }
        preferences.edit().putBoolean(KEY_COVER_MOVES, enabled).apply()
    }

    fun setFindCovers(enabled: Boolean) {
        _settings.update { it.copy(findCovers = enabled) }
        preferences.edit().putBoolean(KEY_FIND_COVERS, enabled).apply()
    }

    fun setMiniPlayerOnTop(enabled: Boolean) {
        _settings.update { it.copy(miniPlayerOnTop = enabled) }
        preferences.edit().putBoolean(KEY_MINI_PLAYER_ON_TOP, enabled).apply()
    }

    /**
     * Puts the launcher back on the Teal icon: its alias on, every other one
     * off. The icon colour was a choice in 1.4 and is not any more, so an
     * install that picked another is returned to the default. Called as the
     * activity stops, because switching the alias a task was started through
     * closes that task on a good many launchers; does nothing when Teal is
     * already the one showing, which is nearly every time.
     */
    fun restoreLauncherIcon() {
        val packages = appContext.packageManager
        AppIcon.entries.forEach { icon ->
            val component = ComponentName(appContext, "$ALIAS_PACKAGE.${icon.alias}")
            val wanted = if (icon == AppIcon.Teal) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val current = packages.getComponentEnabledSetting(component)
            // DEFAULT means whatever the manifest says: Teal on, others off.
            val effective = if (current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
                if (icon == AppIcon.Teal) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                current
            }
            if (effective != wanted) {
                packages.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
            }
        }
    }

    fun setTextScale(scale: Float) {
        val step = TextSize.nearest(scale)
        _settings.update { it.copy(textScale = step) }
        preferences.edit().putFloat(KEY_TEXT_SCALE, step).apply()
    }

    fun setAccent(seed: Int) {
        _settings.update { it.copy(accent = seed) }
        preferences.edit().putInt(KEY_ACCENT, seed).apply()
    }

    fun setPureBlack(enabled: Boolean) {
        _settings.update { it.copy(pureBlack = enabled) }
        preferences.edit().putBoolean(KEY_PURE_BLACK, enabled).apply()
    }

    fun setChatColorsFromAvatar(enabled: Boolean) {
        _settings.update { it.copy(chatColorsFromAvatar = enabled) }
        preferences.edit().putBoolean(KEY_CHAT_COLORS, enabled).apply()
    }

    fun setTelegramBackgrounds(enabled: Boolean) {
        _settings.update { it.copy(telegramBackgrounds = enabled) }
        preferences.edit().putBoolean(KEY_TELEGRAM_BACKGROUNDS, enabled).apply()
    }

    fun setChatWallpaper(wallpaper: ChatWallpaper) {
        _settings.update { it.copy(chatWallpaper = wallpaper) }
        preferences.edit().putString(KEY_WALLPAPER, wallpaper.name).apply()
    }

    fun setOutgoingTone(tone: OutgoingTone) {
        _settings.update { it.copy(outgoingTone = tone) }
        preferences.edit().putString(KEY_OUTGOING_TONE, tone.name).apply()
    }

    fun setBubbleCorners(corners: Int) {
        val settled = BubbleCorners.settle(corners.toFloat())
        _settings.update { it.copy(bubbleCorners = settled) }
        preferences.edit().putInt(KEY_BUBBLE_CORNERS, settled).apply()
    }

    fun setMessageTextScale(scale: Float) {
        val step = TextSize.nearest(scale)
        _settings.update { it.copy(messageTextScale = step) }
        preferences.edit().putFloat(KEY_MESSAGE_TEXT_SCALE, step).apply()
    }

    fun setComposerCapsule(enabled: Boolean) {
        _settings.update { it.copy(composerCapsule = enabled) }
        preferences.edit().putBoolean(KEY_COMPOSER_CAPSULE, enabled).apply()
    }

    /**
     * The capsule's switch as it was left under For geeks (2.0, 2.0.1), until
     * this store has its own: somebody who turned it on keeps it on.
     */
    private fun composerCapsule(): Boolean =
        if (preferences.contains(KEY_COMPOSER_CAPSULE)) {
            preferences.getBoolean(KEY_COMPOSER_CAPSULE, false)
        } else {
            appContext.getSharedPreferences(GEEKS_NAME, Context.MODE_PRIVATE)
                .getBoolean(GEEKS_KEY_COMPOSER_CAPSULE, false)
        }

    private fun read(): AppearanceSettings {
        val stored = preferences.getString(KEY_THEME, null)
        return AppearanceSettings(
            // An unrecognised value means a downgrade or a corrupt file, and
            // the default is a better answer than a crash on startup.
            theme = ThemeChoice.entries.firstOrNull { it.name == stored } ?: ThemeChoice.System,
            dynamicColor = preferences.getBoolean(KEY_DYNAMIC, true),
            shapedAvatars = preferences.getBoolean(KEY_SHAPED_AVATARS, true),
            chatFeed = preferences.getBoolean(KEY_CHAT_FEED, false),
            twoLinePreviews = preferences.getBoolean(KEY_TWO_LINE_PREVIEWS, false),
            textScale = TextSize.nearest(preferences.getFloat(KEY_TEXT_SCALE, 1f)),
            accent = preferences.getInt(KEY_ACCENT, Accents.TEAL),
            pureBlack = preferences.getBoolean(KEY_PURE_BLACK, false),
            chatColorsFromAvatar = preferences.getBoolean(KEY_CHAT_COLORS, false),
            telegramBackgrounds = preferences.getBoolean(KEY_TELEGRAM_BACKGROUNDS, true),
            chatWallpaper = preferences.getString(KEY_WALLPAPER, null)
                .let { name -> ChatWallpaper.entries.firstOrNull { it.name == name } }
                // The withdrawn ones — Gradient, Aurora, Waves, Shapes and
                // the rest — are no longer entries, and whoever had one gets
                // the plain surface.
                ?: ChatWallpaper.Plain,
            outgoingTone = preferences.getString(KEY_OUTGOING_TONE, null)
                .let { name -> OutgoingTone.entries.firstOrNull { it.name == name } }
                ?: OutgoingTone.Accent,
            bubbleCorners = BubbleCorners.settle(
                preferences.getInt(KEY_BUBBLE_CORNERS, BubbleCorners.DEFAULT).toFloat()
            ),
            messageTextScale = TextSize.nearest(preferences.getFloat(KEY_MESSAGE_TEXT_SCALE, 1f)),
            composerCapsule = composerCapsule(),
            materialGlass = preferences.getBoolean(KEY_MATERIAL_GLASS, false),
            reduceMotion = preferences.getBoolean(KEY_REDUCE_MOTION, false),
            coverMoves = preferences.getBoolean(KEY_COVER_MOVES, true),
            miniPlayerOnTop = preferences.getBoolean(KEY_MINI_PLAYER_ON_TOP, false),
            findCovers = preferences.getBoolean(KEY_FIND_COVERS, true)
        )
    }

    private companion object {
        const val NAME = "appearance"
        const val KEY_MATERIAL_GLASS = "material_glass"
        const val KEY_THEME = "theme"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_SHAPED_AVATARS = "shaped_avatars"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_ACCENT = "accent"
        const val KEY_PURE_BLACK = "pure_black"
        const val KEY_CHAT_COLORS = "chat_colors_from_avatar"
        const val KEY_TELEGRAM_BACKGROUNDS = "telegram_backgrounds"
        const val KEY_WALLPAPER = "chat_wallpaper"
        const val KEY_OUTGOING_TONE = "outgoing_tone"
        const val KEY_BUBBLE_CORNERS = "bubble_corners"
        const val KEY_MESSAGE_TEXT_SCALE = "message_text_scale"
        const val KEY_COMPOSER_CAPSULE = "composer_capsule"

        /** Where GeekStore kept the capsule's switch before 2.0.2. */
        const val GEEKS_NAME = "geeks"
        const val GEEKS_KEY_COMPOSER_CAPSULE = "composer_capsule"
        const val KEY_CHAT_FEED = "chat_feed"
        const val KEY_TWO_LINE_PREVIEWS = "two_line_previews"
        const val KEY_REDUCE_MOTION = "reduce_motion"
        const val KEY_COVER_MOVES = "cover_moves"
        const val KEY_MINI_PLAYER_ON_TOP = "mini_player_on_top"
        const val KEY_FIND_COVERS = "find_covers"

        /** The namespace the manifest's launcher aliases are named in. */
        const val ALIAS_PACKAGE = "com.telegramyou.app"
    }
}
