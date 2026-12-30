package com.telegramyou.app.ui.music

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The beat in a stream of loudness, for the player's cover to move on.
 *
 * Fed the loudness of each short slice of audio as it is decoded, it answers
 * 0 to 1: how much of a hit this slice is. Loudness alone would not do — a
 * loud track would hold the cover at its most moved and a quiet one never
 * move it. What moves it is loudness rising above what the music has just
 * been, measured against the biggest such rise of the last few seconds, so
 * a quiet ballad and a loud dance track both pulse on their own beats. A hit
 * then falls away over a fifth of a second, which is what reads as a pulse
 * rather than a flicker.
 */
class BeatFollower {
    private var recent = 0f
    private var biggest = 0f
    private var pulse = 0f

    /** The next slice: its [loudness] (RMS, 0 to 1) and how long it lasts. */
    fun next(loudness: Float, sliceMs: Float): Float {
        recent += (loudness - recent) * (1f - exp(-sliceMs / RECENT_MS))
        val rise = max(0f, loudness - recent)
        biggest = max(rise, biggest * exp(-sliceMs / BIGGEST_MS))
        // Near silence nothing is a hit, however it compares with nothing.
        val hit = if (biggest > FLOOR) rise / biggest else 0f
        pulse = max(hit, pulse * exp(-sliceMs / FALL_MS))
        return pulse
    }

    fun reset() {
        recent = 0f
        biggest = 0f
        pulse = 0f
    }

    private companion object {
        const val RECENT_MS = 350f
        const val BIGGEST_MS = 3_000f
        const val FALL_MS = 200f
        const val FLOOR = 0.01f
    }
}

/** The RMS of 16-bit samples, 0 to 1. */
fun loudness16(samples: ShortArray, from: Int = 0, to: Int = samples.size): Float {
    if (to <= from) return 0f
    var sum = 0.0
    for (i in from until to) {
        val s = samples[i] / 32768.0
        sum += s * s
    }
    return sqrt(sum / (to - from)).toFloat()
}

/** Time constants in milliseconds stay the same across display refresh rates. */
fun followCover(level: Float, beat: Float, elapsedMs: Float): Float {
    val target = beat.coerceIn(0f, 1f)
    val time = if (target > level) 65f else 260f
    return level + (target - level) * (1f - exp(-elapsedMs.coerceIn(0f, 80f) / time))
}

/** A slow cycle through rounded square, one broad dip and two soft dips.
 * Each weight has a flat derivative at both ends, including the wrap. */
fun coverWeight(phase: Float, index: Int): Float {
    val distance = kotlin.math.abs(phase - index)
    val t = (1f - minOf(distance, 3f - distance)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
