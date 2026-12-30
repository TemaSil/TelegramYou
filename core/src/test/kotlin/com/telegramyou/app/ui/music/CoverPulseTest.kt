package com.telegramyou.app.ui.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPulseTest {

    @Test
    fun `a steady sound is not a beat, however loud`() {
        val beat = BeatFollower()
        var last = 1f
        repeat(500) { last = beat.next(0.8f, 20f) }
        assertTrue("held at $last", last < 0.05f)
    }

    @Test
    fun `a hit after quiet is a full beat, and falls away`() {
        val beat = BeatFollower()
        repeat(100) { beat.next(0.05f, 20f) }
        val hit = beat.next(0.6f, 20f)
        assertEquals(1f, hit, 0.001f)
        var after = hit
        repeat(10) { after = beat.next(0.05f, 20f) }
        assertTrue("still $after after 200 ms", after in 0.2f..0.5f)
    }

    @Test
    fun `quiet music beats as fully as loud music`() {
        // A kick every 400 ms over a bed a fifth as loud, at two volumes.
        fun hits(volume: Float): Float {
            val beat = BeatFollower()
            var last = 0f
            repeat(20) {
                repeat(19) { beat.next(volume * 0.2f, 20f) }
                last = beat.next(volume, 20f)
            }
            return last
        }
        assertEquals(hits(0.9f), hits(0.1f), 0.02f)
        assertTrue(hits(0.1f) > 0.9f)
    }

    @Test
    fun `silence never beats`() {
        val beat = BeatFollower()
        repeat(200) { assertEquals(0f, beat.next(it % 7 * 0.0005f, 20f), 0.0001f) }
    }

    @Test
    fun `loudness of full scale and of nothing`() {
        assertEquals(1f, loudness16(ShortArray(64) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }), 0.001f)
        assertEquals(0f, loudness16(ShortArray(64)), 0f)
    }

    @Test
    fun `attack and release follow elapsed time on different displays`() {
        fun sample(hz: Int, start: Float, target: Float): Float {
            var level = start
            repeat(hz / 4) { level = followCover(level, target, 1000f / hz) }
            return level
        }
        for (start in listOf(0f, 1f)) {
            assertEquals(sample(60, start, 1f - start), sample(120, start, 1f - start), 0.0001f)
        }
        assertTrue(sample(60, 0f, 1f) > 0.9f)
        assertTrue(sample(60, 1f, 0f) in 0.3f..0.5f)
    }

    @Test
    fun `contours crossfade without a jump or overlap at the loop`() {
        for (step in 0..300) {
            val phase = step / 100f
            val weights = (0..2).map { coverWeight(phase, it) }
            assertTrue(weights.all { it in 0f..1f })
            assertEquals(1f, weights.sum(), 0.0001f)
            if (step % 100 == 0) assertEquals(1f, weights[step / 100 % 3], 0f)
        }
    }

    @Test
    fun `a delayed frame cannot snap the cover to a peak`() {
        val afterDelay = followCover(0f, 1f, 1000f)
        assertTrue(afterDelay in 0.6f..0.8f)
        assertEquals(afterDelay, followCover(0f, 2f, 80f), 0.0001f)
        assertEquals(afterDelay, followCover(afterDelay, 0f, 0f), 0f)
    }
}
