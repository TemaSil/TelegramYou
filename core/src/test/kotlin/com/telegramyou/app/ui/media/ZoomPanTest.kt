package com.telegramyou.app.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomPanTest {
    @Test
    fun `pan to either edge then page outward and zoom out after rotation`() {
        for (direction in listOf(-1f, 1f)) {
            val zoom = Zoom(scale = 2.5f)
            assertFalse(zoom.pagesAtEdge(direction * 50, 0f, 1080f, 1080f))
            val edge = zoomAfterGesture(zoom, 1f, direction * 5000, 0f, 1080f, 1920f, 1080f, 720f)
            assertTrue(edge.pagesAtEdge(direction * 50, 0f, 1080f, 1080f))
            assertFalse(edge.pagesAtEdge(-direction * 50, 0f, 1080f, 1080f))
            assertFalse(edge.pagesAtEdge(direction * 50, 100f, 1080f, 1080f))
            val rotated = zoomAfterGesture(edge, 1f, 0f, 0f, 1920f, 1080f, 1620f, 1080f)
            assertEquals(edge.offsetX, rotated.offsetX, 0f)
            assertEquals(Zoom(), zoomAfterGesture(rotated, .4f, 0f, 0f, 1920f, 1080f, 1620f, 1080f))
        }
    }


    private val width = 1000f
    private val height = 2000f

    private fun gesture(
        from: Zoom,
        scaleChange: Float = 1f,
        panX: Float = 0f,
        panY: Float = 0f
    ) = zoomAfterGesture(from, scaleChange, panX, panY, width, height)

    @Test
    fun `a photo starts unzoomed and centred`() {
        val zoom = Zoom()
        assertEquals(1f, zoom.scale, 0f)
        assertEquals(0f, zoom.offsetX, 0f)
        assertFalse(zoom.isZoomed)
    }

    @Test
    fun `pinching in multiplies the scale`() {
        assertEquals(2f, gesture(Zoom(), scaleChange = 2f).scale, 0f)
    }

    @Test
    fun `scale cannot go past the maximum`() {
        assertEquals(MAX_SCALE, gesture(Zoom(scale = 4f), scaleChange = 10f).scale, 0f)
    }

    @Test
    fun `pinching out below one snaps back and drops the offset`() {
        // Not merely clamped to 1: an offset kept from a zoomed state would
        // leave the photo off-centre with nothing to move it back.
        val result = gesture(Zoom(scale = 2f, offsetX = 300f, offsetY = -200f), scaleChange = 0.1f)
        assertEquals(Zoom(), result)
    }

    @Test
    fun `panning does nothing at all while fully zoomed out`() {
        val result = gesture(Zoom(), panX = 500f, panY = 500f)
        assertEquals(0f, result.offsetX, 0f)
        assertEquals(0f, result.offsetY, 0f)
    }

    @Test
    fun `panning inside the overhang moves the photo`() {
        // At scale 2 the content is one viewport wider than the frame, so it
        // can move half of one in each direction: 500 here.
        val result = gesture(Zoom(scale = 2f), panX = 100f, panY = -200f)
        assertEquals(100f, result.offsetX, 0f)
        assertEquals(-200f, result.offsetY, 0f)
    }

    @Test
    fun `panning past the edge stops at it`() {
        val result = gesture(Zoom(scale = 2f), panX = 9_000f, panY = 9_000f)
        assertEquals(500f, result.offsetX, 0f)
        assertEquals(1000f, result.offsetY, 0f)
    }

    @Test
    fun `the far edge is bounded too`() {
        val result = gesture(Zoom(scale = 2f), panX = -9_000f)
        assertEquals(-500f, result.offsetX, 0f)
    }

    @Test
    fun `zooming out re-clamps an offset that is now too large`() {
        // Legal at scale 4, off the edge at scale 2 — which is the case a
        // clamp applied only while panning would miss.
        val result = gesture(Zoom(scale = 4f, offsetX = 1_400f), scaleChange = 0.5f)
        assertEquals(2f, result.scale, 0f)
        assertEquals(500f, result.offsetX, 0f)
    }

    @Test
    fun `double tap zooms in from rest and all the way out from anywhere`() {
        assertEquals(DOUBLE_TAP_SCALE, zoomAtPoint(Zoom(), 0f, 0f, width, height).scale, 0f)
        assertEquals(Zoom(), zoomAtPoint(Zoom(3.4f, 120f), 0f, 0f, width, height))
    }

    @Test
    fun `page only outward at the edge including narrow photos`() {
        val right = Zoom(2f, -500f)
        assertTrue(right.pagesAtEdge(-20f, 2f, width, width))
        assertFalse(right.pagesAtEdge(20f, 2f, width, width))
        assertFalse(right.pagesAtEdge(-10f, 30f, width, width))
        assertFalse(Zoom(2f).pagesAtEdge(20f, 0f, width, width))
        assertTrue(Zoom(2f).pagesAtEdge(20f, 0f, width, 400f))
    }

    @Test
    fun `pinch tracks the moving focal point after a pan`() {
        val result = zoomAfterGesture(Zoom(2f, 100f), 1.5f, 10f, 0f, width, height, focusX = 300f)
        assertEquals(260f, result.offsetX, 0.001f)
    }

    @Test
    fun `double tap keeps the tapped image point under the finger`() {
        val x = 250f
        val y = 600f
        val result = zoomAtPoint(Zoom(), x, y, width, height)
        assertEquals(x, width / 2 + (x - width / 2) * result.scale + result.offsetX, 0.001f)
        assertEquals(y, height / 2 + (y - height / 2) * result.scale + result.offsetY, 0.001f)
        assertEquals(Zoom(), zoomAtPoint(result, x, y, width, height))
    }

    @Test
    fun `a letterboxed panorama stays centred until it fills an axis`() {
        val result = zoomAtPoint(Zoom(), 0f, 0f, width, height, width, 300f)
        assertEquals(750f, result.offsetX, 0.001f)
        assertEquals(0f, result.offsetY, 0f)
        val panned = zoomAfterGesture(result, 1f, 90_000f, -90_000f, width, height, width, 300f)
        assertEquals(750f, panned.offsetX, 0.001f)
        assertEquals(0f, panned.offsetY, 0f)
    }

    @Test
    fun `a portrait is bounded by its fitted width and recentred on zoom out`() {
        val result = zoomAtPoint(Zoom(), width, height, width, height, 500f, height)
        assertEquals(-125f, result.offsetX, 0.001f)
        assertEquals(-1500f, result.offsetY, 0.001f)
        assertEquals(Zoom(), zoomAfterGesture(result, 0.1f, 0f, 0f, width, height, 500f, height))
        assertEquals(Zoom(), zoomAtPoint(Zoom(), 10f, 10f, 0f, 0f))
    }

    @Test
    fun `a short drag is only part of the way to dismissing`() {
        // A fifth of the height is the whole gesture, so a tenth is half.
        assertEquals(0.5f, dismissProgress(200f, height), 0.001f)
        assertFalse(shouldDismiss(200f, height))
    }

    @Test
    fun `dragging far enough dismisses`() {
        assertTrue(shouldDismiss(400f, height))
        assertEquals(1f, dismissProgress(400f, height), 0f)
    }

    @Test
    fun `dragging up counts the same as dragging down`() {
        assertEquals(dismissProgress(300f, height), dismissProgress(-300f, height), 0f)
        assertTrue(shouldDismiss(-400f, height))
    }

    @Test
    fun `progress never exceeds one`() {
        assertEquals(1f, dismissProgress(50_000f, height), 0f)
    }

    @Test
    fun `a viewport with no height reports no progress`() {
        // Reachable on the first frame, before anything has been measured.
        assertEquals(0f, dismissProgress(100f, 0f), 0f)
        assertFalse(shouldDismiss(100f, 0f))
    }

    @Test
    fun `a video goes down as a photo does, and a long caption comes up instead`() {
        val h = 1000f
        assertEquals(VideoDrag.Dismiss, videoDragOutcome(250f, h, captionOpen = false, captionLong = true))
        assertEquals(VideoDrag.Stay, videoDragOutcome(100f, h, captionOpen = false, captionLong = false))
        assertEquals(VideoDrag.OpenCaption, videoDragOutcome(-80f, h, captionOpen = false, captionLong = true))
        assertEquals(VideoDrag.Stay, videoDragOutcome(-30f, h, captionOpen = false, captionLong = true))
        // No caption to pull: up throws it away, as it does a photo.
        assertEquals(VideoDrag.Dismiss, videoDragOutcome(-250f, h, captionOpen = false, captionLong = false))
        // An open caption is closed first, however far the drag went.
        assertEquals(VideoDrag.CloseCaption, videoDragOutcome(400f, h, captionOpen = true, captionLong = true))
        assertEquals(VideoDrag.Stay, videoDragOutcome(-400f, h, captionOpen = true, captionLong = true))
        assertTrue(videoDragMoves(50f, captionOpen = false, captionLong = true))
        assertFalse(videoDragMoves(-50f, captionOpen = false, captionLong = true))
        assertFalse(videoDragMoves(50f, captionOpen = true, captionLong = true))
    }
}
