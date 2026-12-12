package com.telegramyou.app.ui.chat

/** The screen geometry of a fitted image and the preview it opens from. */
data class MediaFrame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
}

/** A picture of [aspect] (width over height) fitted whole, centred, in [width] × [height]. */
fun fitted(aspect: Float, width: Float, height: Float): MediaFrame {
    val safe = if (aspect.isFinite() && aspect > 0f) aspect else 1f
    return if (safe > width / height) {
        val h = width / safe
        MediaFrame(0f, (height - h) / 2f, width, h)
    } else {
        val w = height * safe
        MediaFrame((width - w) / 2f, 0f, w, height)
    }
}

/** Matches the fitted or centre-cropped preview to the full-screen picture. */
fun scaleToOrigin(aspect: Float, origin: MediaFrame, width: Float, height: Float, cropped: Boolean): Float {
    val fit = fitted(aspect, width, height)
    val x = origin.width / fit.width
    val y = origin.height / fit.height
    return if (cropped) maxOf(x, y) else minOf(x, y)
}

/** The straight blend from [from] at 0 to [to] at 1; past either end it carries on. */
fun blend(from: Float, to: Float, progress: Float): Float = from + (to - from) * progress

/** The clip between [origin] at 0 and the whole [width] × [height] at 1, never inside out. */
fun clipAt(origin: MediaFrame, width: Float, height: Float, progress: Float): MediaFrame = MediaFrame(
    left = blend(origin.left, 0f, progress),
    top = blend(origin.top, 0f, progress),
    width = blend(origin.width, width, progress).coerceAtLeast(0f),
    height = blend(origin.height, height, progress).coerceAtLeast(0f)
)
