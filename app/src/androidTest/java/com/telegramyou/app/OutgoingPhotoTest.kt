package com.telegramyou.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.telegramyou.app.telegram.tdlib.preparePhoto
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class OutgoingPhotoTest {
    @Test fun compressesScreenshotsWithoutCroppingOrUpscaling() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for ((width, height) in listOf(1080 to 2400, 2400 to 1080, 320 to 180)) {
            val input = File.createTempFile("source", ".png", context.cacheDir)
            try {
                input.outputStream().use {
                    check(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        .compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                val output = File(preparePhoto(context, Uri.fromFile(input).toString(), context.cacheDir))
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(output.path, bounds)
                    assertEquals("image/jpeg", bounds.outMimeType)
                    assertEquals(minOf(1280, maxOf(width, height)), maxOf(bounds.outWidth, bounds.outHeight))
                    assertEquals(width.toFloat() / height, bounds.outWidth.toFloat() / bounds.outHeight, 0.005f)
                } finally {
                    output.delete()
                }
            } finally {
                input.delete()
            }
        }
    }
}
