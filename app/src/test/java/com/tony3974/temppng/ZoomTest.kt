package com.tony3974.temppng

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {
    /** A 3:4 photo in a taller view: it fills the width, with space above and below. */
    private fun Zoom.move(
        atX: Float = 0f,
        atY: Float = 0f,
        panX: Float = 0f,
        panY: Float = 0f,
        factor: Float = 1f,
    ) = transform(atX, atY, panX, panY, factor, 1000f, 2000f, 3000f, 4000f)

    @Test
    fun staysBetweenWholePhotoAndLargestZoom() {
        assertEquals(1f, Zoom().move(factor = 0.5f).scale)
        assertEquals(MAX_ZOOM, Zoom().move(factor = 100f).scale)
    }

    @Test
    fun wholePhotoCannotBeDragged() {
        assertEquals(Zoom(), Zoom().move(panX = 300f, panY = -300f))
    }

    @Test
    fun spotUnderTheFingersStaysThere() {
        assertEquals(Zoom(3f, -400f, -600f), Zoom().move(atX = 200f, atY = 300f, factor = 3f))
    }

    @Test
    fun edgesStopAtTheEdgesOfTheView() {
        // At 2x the photo is 2000 by 2667, so it can move 500 sideways and 333 up or down.
        val moved = Zoom(2f).move(panX = 5000f, panY = -5000f)
        assertEquals(500f, moved.x)
        assertEquals(-1000f / 3f, moved.y, 0.01f)
    }

    @Test
    fun staysCentredWhileSmallerThanTheView() {
        // At 1.2x the photo is 1600 tall, still less than the view.
        assertEquals(0f, Zoom().move(atX = 100f, atY = 500f, factor = 1.2f).y)
    }

    @Test
    fun zoomingBackOutRecentres() {
        val zoomed = Zoom().move(atX = 400f, atY = 600f, factor = 4f)
        assertEquals(Zoom(), zoomed.move(factor = 0.25f))
    }
}
