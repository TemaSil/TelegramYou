package com.telegramyou.app.ui.chat

import androidx.compose.ui.layout.ContentScale
import org.junit.Assert.assertSame
import org.junit.Test

class PhotoPreviewTest {
    @Test fun screenshotsAndPanoramasFitInsideTiles() {
        for (aspect in listOf(1080f / 2400, 9f / 16, 2400f / 1080, 3f)) {
            assertSame(ContentScale.Fit, photoPreviewScale(aspect))
        }
    }

    @Test fun ordinaryPhotosFillTiles() {
        for (aspect in listOf(3f / 4, 1f, 4f / 3, 16f / 9)) {
            assertSame(ContentScale.Crop, photoPreviewScale(aspect))
        }
    }
}
