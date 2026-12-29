package com.telegramyou.app.settings

import com.telegramyou.app.i18n.tr

import com.telegramyou.app.ui.theme.Accents

/**
 * Light, dark, or whatever the phone is doing.
 *
 * [System] is the default and is not the same as picking the value the system
 * happens to be on right now: it keeps following, including across the
 * scheduled switch at dusk.
 */
enum class ThemeChoice {
    System,
    Light,
    Dark;

    /** Its name on the Appearance screen, in the language in use. */
    val label: String
        get() = when (this) {
            System -> com.telegramyou.app.i18n.tr("System", "Системная")
            Light -> com.telegramyou.app.i18n.tr("Light", "Светлая")
            Dark -> com.telegramyou.app.i18n.tr("Dark", "Тёмная")
        }
}

/**
 * What the user has said about how the app should look.
 *
 * [dynamicColor] is the whole reason this client is called what it is —
 * Material You, the palette Android takes from the wallpaper. It defaults on,
 * and below Android 12 there is nothing to take a palette from, which is why
 * [dynamicColorAvailable] is asked separately rather than folded into this.
 */
data class AppearanceSettings(
    val theme: ThemeChoice = ThemeChoice.System,
    val dynamicColor: Boolean = true,
    /**
     * Whether an avatar takes a shape from Material's library as well as a
     * colour.
     *
     * On by default, because it is the same argument the client is built on:
     * the shape belongs to the person, so somebody is a clover wherever they
     * appear and is recognised before their name is read. It is a switch
     * rather than a rule because a list of circles is what every other
     * messenger looks like, and somebody may want that.
     */
    val shapedAvatars: Boolean = true,
    /** Two lines of the last message in the chat list rather than one. */
    val twoLinePreviews: Boolean = false,
    val chatFeed: Boolean = false,
    val telegramBackgrounds: Boolean = true,
    /**
     * How much larger or smaller than the system's own text this app's is,
     * as a multiple — on top of Android's font size, not instead of it, so
     * somebody who has already made the whole phone larger is not put back.
     */
    val textScale: Float = 1f,
    /**
     * The seed the scheme is built from when it is not the wallpaper's —
     * dynamic colour off, or below Android 12. Teal unless chosen; see
     * Accents.
     */
    val accent: Int = Accents.TEAL,
    /** In the dark theme, black rather than the scheme's near-black page. */
    val pureBlack: Boolean = false,
    /**
     * Each conversation in its own colours, taken from the other side's
     * avatar — the photo's main colour, or the placeholder's colour where
     * there is no photo. The rest of the app keeps the app's colours.
     */
    val chatColorsFromAvatar: Boolean = false,
    /** What the conversation is drawn on; see ChatWallpaper. */
    val chatWallpaper: ChatWallpaper = ChatWallpaper.Plain,
    /** Which tone the account's own messages are filled with. */
    val outgoingTone: OutgoingTone = OutgoingTone.Accent,
    /** How round a message's corners are, in dp; see BubbleCorners. */
    val bubbleCorners: Int = BubbleCorners.DEFAULT,
    /**
     * Messages' own text size, on top of the app's — the official client's
     * "Message text size", which leaves the rest of the interface alone.
     * The same stops as [textScale]; see TextSize.
     */
    val messageTextScale: Float = 1f,
    /**
     * The composer in one capsule, field and buttons together — how it was
     * until 2.0, when the owner found it heavy and it became the field and
     * a round button on the chat's own background, as Google Messages has
     * it. Under For geeks in 2.0 and 2.0.1; here since 2.0.2, being a
     * question of how the chat looks.
     */
    val composerCapsule: Boolean = false,
    val materialGlass: Boolean = false,
    /**
     * Calmer motion, on top of Android's own "Remove animations": screens
     * fade rather than open out of what was tapped, springs settle without
     * bouncing, and a typing avatar holds its shape.
     */
    val reduceMotion: Boolean = false,
    /**
     * The music player's cover rippling a little at its edges on the beat.
     * On by default; Less motion stills it whatever this says.
     */
    val coverMoves: Boolean = true,
    /**
     * The mini player under the screen's title, where it was until 1.6.7,
     * rather than at the foot over the navigation bar or the composer. Off
     * by default; for whoever preferred it there.
     */
    val miniPlayerOnTop: Boolean = false,
    /**
     * A track whose file has no cover gets the one Telegram's server finds
     * for it by its title and performer (2.2). On by default — the owner's
     * word; off for whoever would rather see the note than a guess.
     */
    val findCovers: Boolean = true
)

/**
 * The launcher icon's colours: one per accent, each an `activity-alias` in
 * the manifest named Launcher + [name], with its own adaptive icon.
 *
 * No longer offered: the choice was taken out of Appearance in 1.5 on the
 * owner's word, since the coloured icons did not look good enough yet. The
 * aliases stay for now so that whoever picked another colour in 1.4 is put
 * back on Teal when the app next leaves the screen, rather than left with
 * an icon nothing can change; see AppearanceStore.restoreLauncherIcon. Only the
 * background plane changes — the paper plane stays — and the glyph goes
 * light where the colour is too deep for the dark one to read. Android 13's
 * themed monochrome icon is the same in all of them, so a launcher that tints
 * icons from the wallpaper ignores this, as it should.
 */
enum class AppIcon(private val labelEn: String, private val labelRu: String, val background: Int) {
    Teal("Teal", "Бирюзовая", 0xFF1EE2A8.toInt()),
    Blue("Blue", "Синяя", 0xFF4285F4.toInt()),
    Violet("Violet", "Фиолетовая", 0xFF7C4DFF.toInt()),
    Pink("Pink", "Розовая", 0xFFE91E63.toInt()),
    Red("Red", "Красная", 0xFFE53935.toInt()),
    Orange("Orange", "Оранжевая", 0xFFFF8A00.toInt()),
    Amber("Amber", "Янтарная", 0xFFFFC107.toInt()),
    Green("Green", "Зелёная", 0xFF4CAF50.toInt());

    /** Read each time, in the language in use. */
    val label: String get() = com.telegramyou.app.i18n.tr(labelEn, labelRu)

    /** The alias's class name, relative to the app's namespace. */
    val alias: String get() = "Launcher$name"

    /**
     * Whether the glyph on this background is drawn light. Decided by
     * contrast against the dark ink the original icon uses, not by eye —
     * the test holds the resources to the same answer.
     */
    val lightGlyph: Boolean get() = contrast(background, WHITE) > contrast(background, ICON_INK)

    companion object {
        /** The dark ink of the original icon's paper plane. */
        const val ICON_INK = 0xFF0B1F1A.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()

        fun from(stored: String?): AppIcon = entries.firstOrNull { it.name == stored } ?: Teal
    }
}

/** WCAG contrast ratio between two opaque ARGB colours. */
fun contrast(a: Int, b: Int): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun relativeLuminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/**
 * What a conversation is drawn on. All of it in the theme's own colours —
 * the wallpaper is on the short list of things this client draws by hand,
 * and a picture in somebody else's colours would fight the scheme.
 *
 * Four, on the owner's word of 29 September: the surface, and three quiet
 * patterns of one mark each. Gradient, Aurora, Waves, Shapes and the rest
 * were withdrawn then; a stored name that is no longer an entry reads as
 * Plain. The names are stored, so an entry may be added but not renamed,
 * and not removed without the owner's word — AppearanceTest holds the four.
 */
enum class ChatWallpaper(private val labelEn: String, private val labelRu: String) {
    /** The surface alone. */
    Plain("Plain", "Без узора"),
    /** A grid of dots, every other row shifted. */
    Dots("Dots", "Точки"),
    /** Four-pointed sparkles, Expressive's star, scattered. */
    Sparkles("Sparkles", "Искры"),
    /** Squared paper: thin lines both ways. */
    Grid("Grid", "Сетка");

    /** Read each time, in the language in use. */
    val label: String get() = com.telegramyou.app.i18n.tr(labelEn, labelRu)
}

/**
 * The fill of the account's own messages: Material's primary (the loud
 * default), its container (softer, for a calmer chat), or the tertiary
 * container (a second colour against the other side's grey).
 */
enum class OutgoingTone(private val labelEn: String, private val labelRu: String) {
    Accent("Accent", "Акцент"),
    Soft("Soft", "Мягкий"),
    Tertiary("Tertiary", "Третичный");

    /** Read each time, in the language in use. */
    val label: String get() = com.telegramyou.app.i18n.tr(labelEn, labelRu)
}

/**
 * The corner slider's range. The tail — the tighter corner where a run of
 * messages continues — stays as it is unless the corners go below it.
 */
object BubbleCorners {
    const val MIN = 6
    const val MAX = 26
    const val DEFAULT = 20
    const val STEP = 2

    /** Stops between the ends, as a Slider counts them. */
    const val SLIDER_STEPS = (MAX - MIN) / STEP - 1

    /** [value] on a stop, inside the range — what a drag or a stored value settles on. */
    fun settle(value: Float): Int =
        (Math.round((value - MIN) / STEP) * STEP + MIN).coerceIn(MIN, MAX)
}

/**
 * The steps the text size slider stops at. Four rather than a continuous
 * range: two sizes a few hundredths apart are indistinguishable on screen,
 * and a stop with a name is one a person can come back to.
 */
object TextSize {
    val steps: List<Float> = listOf(0.85f, 1f, 1.15f, 1.3f)

    /** The step closest to [scale] — what a stored or dragged value settles on. */
    fun nearest(scale: Float): Float = steps.minBy { kotlin.math.abs(it - scale) }

    fun label(scale: Float): String = when (steps.indexOf(nearest(scale))) {
        0 -> tr("Small", "Мелкий")
        1 -> tr("Default", "Обычный")
        2 -> tr("Large", "Крупный")
        else -> tr("Largest", "Самый крупный")
    }
}

/**
 * Whether to draw dark, given the choice and what the system is doing.
 *
 * Trivial, and worth having in one place with a test anyway: the version that
 * reads `choice == Dark || isSystemInDarkTheme()` looks right and quietly
 * ignores an explicit Light on a phone in dark mode.
 */
fun isDark(choice: ThemeChoice, systemIsDark: Boolean): Boolean = when (choice) {
    ThemeChoice.System -> systemIsDark
    ThemeChoice.Light -> false
    ThemeChoice.Dark -> true
}

/**
 * Whether the wallpaper palette is available at all.
 *
 * Dynamic colour arrived in Android 12 (API 31). Below it the switch would be
 * a control that changes nothing, so the screen shows it disabled and says
 * why rather than hiding it — hiding it would leave the client's own premise
 * unexplained on the phones where it does not apply.
 */
fun dynamicColorAvailable(sdkInt: Int): Boolean = sdkInt >= 31
