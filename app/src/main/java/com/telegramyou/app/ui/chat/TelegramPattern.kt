package com.telegramyou.app.ui.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Xml
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.GZIPInputStream
import org.xmlpull.v1.XmlPullParser

// TDLib sends PNG masks or TGV (gzipped SVG paths). Never resolve external SVG resources.
internal fun readPattern(file: File): Bitmap? = try {
    file.inputStream().buffered().use { input ->
        input.mark(2)
        val compressed = input.read() == 31 && input.read() == 139
        input.reset()
        if (compressed) {
            GZIPInputStream(input).use { gzip ->
                val bytes = ByteArray(2 * 1024 * 1024)
                var n = 0
                while (n < bytes.size) {
                    val read = gzip.read(bytes, n, bytes.size - n)
                    if (read < 0) break
                    n += read
                }
                require(n < bytes.size)
                vectorMask(ByteArrayInputStream(bytes, 0, n))
            }
        } else {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inSampleSize = 1
            }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192)
            bounds.inJustDecodeBounds = false
            while (maxOf(bounds.outWidth, bounds.outHeight) / bounds.inSampleSize > 1536) {
                bounds.inSampleSize *= 2
            }
            BitmapFactory.decodeStream(input, null, bounds)
        }
    }
} catch (_: Exception) {
    null
}

private fun vectorMask(input: ByteArrayInputStream): Bitmap? {
    val xml = Xml.newPullParser().apply { setInput(input, "UTF-8") }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var bitmap: Bitmap? = null
    var canvas: Canvas? = null
    var paths = 0
    while (xml.nextToken() != XmlPullParser.END_DOCUMENT) {
        if (xml.eventType == XmlPullParser.DOCDECL) return null
        if (xml.eventType != XmlPullParser.START_TAG) continue
        fun attr(name: String) = xml.getAttributeValue(null, name)
        when (xml.name) {
            "svg" -> {
                require(bitmap == null)
                val view = attr("viewBox")?.trim()?.split(Regex("[,\\s]+"))?.map { it.toFloat() }
                val w = view?.get(2) ?: attr("width")?.removeSuffix("px")?.toFloat() ?: return null
                val h = view?.get(3) ?: attr("height")?.removeSuffix("px")?.toFloat() ?: return null
                require(w in 1f..32768f && h in 1f..32768f && h / w in .125f..8f)
                val scale = 1080f / maxOf(w, h)
                val tile = createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
                bitmap = tile
                canvas = Canvas(tile).apply {
                    scale(scale, scale)
                    if (view != null) translate(-view[0], -view[1])
                }
            }
            "path" -> {
                val path = PathParser.createPathFromPathData(attr("d") ?: continue)
                if (attr("fill-rule") == "evenodd") path.fillType = android.graphics.Path.FillType.EVEN_ODD
                canvas?.drawPath(path, paint) ?: return null
                paths++
            }
        }
    }
    return bitmap?.takeIf { paths > 0 }
}
