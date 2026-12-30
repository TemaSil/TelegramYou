package com.telegramyou.app.telegram.tdlib

import androidx.core.graphics.createBitmap
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Telegram Android's standard photo mode. Documents bypass this conversion. */
private const val PHOTO_SIDE = 1280
private const val JPEG_QUALITY = 80

internal suspend fun preparePhoto(context: Context, uri: String, directory: File): String =
    withContext(Dispatchers.IO) {
        // Decode at upload size with EXIF orientation applied, even on Android 8.
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(PHOTO_SIDE)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val source = (result as? SuccessResult)?.image?.toBitmap() ?: error("Cannot decode photo")
        val scale = minOf(1f, PHOTO_SIDE.toFloat() / maxOf(source.width, source.height))
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val bitmap = if (source.hasAlpha() || scale < 1f) {
            createBitmap(width, height).also {
                Canvas(it).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(source, null, android.graphics.Rect(0, 0, width, height),
                        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                }
            }
        } else source
        val file = File.createTempFile("photo_", ".jpg", directory)
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)) }
            file.absolutePath
        } catch (failure: Throwable) {
            file.delete()
            throw failure
        }
    }
