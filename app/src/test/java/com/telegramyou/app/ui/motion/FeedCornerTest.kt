package com.telegramyou.app.ui.motion

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedCornerTest {
    private val density = Density(2f)

    @Test fun everyFeedDiameterEndsInACircle() {
        for (size in listOf(0f, 64f, 270f, 960f)) {
            assertEquals(size / 2f, FeedCorner.toPx(Size(size, size), density), 0.001f)
        }
    }

    @Test fun overlayRoundsProgressivelyInEitherOrientation() {
        for ((height, radius) in listOf(800f to 40f, 600f to 120f, 400f to 200f)) {
            assertEquals(radius, FeedCorner.toPx(Size(400f, height), density), 0.001f)
            assertEquals(radius, FeedCorner.toPx(Size(height, 400f), density), 0.001f)
        }
    }
}
