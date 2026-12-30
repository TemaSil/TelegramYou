package com.telegramyou.app.ui.music

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackThemeTest {
    @Test fun playerFollowsAppSurfaceEvenWithContrastingCover() {
        for (seed in listOf(0xff151515.toInt(), 0xffeeeeee.toInt(), 0xffec6178.toInt())) {
            val light = trackScheme(seed, Color.White)
            val dark = trackScheme(seed, Color(0xff202020))
            assertTrue(light.surface.luminance() > 0.5f)
            assertTrue(light.secondaryContainer.luminance() > 0.5f)
            assertTrue(dark.surface.luminance() < 0.5f)
            assertTrue(dark.secondaryContainer.luminance() < 0.5f)
            assertEquals(Color.Black, trackScheme(seed, Color.Black).surface)
        }
    }
}
