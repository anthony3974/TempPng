package com.tony3974.temppng

import kotlin.math.max
import kotlin.math.min

const val MAX_ZOOM = 8f
const val DOUBLE_TAP_ZOOM = 3f

/**
 * How far a photo is enlarged, and how far its middle has moved from the middle of the view, in
 * pixels. Points given to [transform] are measured from the middle of the view too.
 */
data class Zoom(val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f) {

    /**
     * Enlarges by [factor] while the spot of the photo at ([atX], [atY]) moves by
     * ([panX], [panY]). The photo is [imageWidth] by [imageHeight], fitted inside the view; its
     * edges can't be dragged past the view's, and it stays centred where it is the smaller one.
     */
    fun transform(
        atX: Float,
        atY: Float,
        panX: Float,
        panY: Float,
        factor: Float,
        viewWidth: Float,
        viewHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): Zoom {
        val newScale = (scale * factor).coerceIn(1f, MAX_ZOOM)
        val change = newScale / scale
        val fit = min(viewWidth / imageWidth, viewHeight / imageHeight)
        val maxX = max(0f, (imageWidth * fit * newScale - viewWidth) / 2)
        val maxY = max(0f, (imageHeight * fit * newScale - viewHeight) / 2)
        // Adding zero turns -0 into 0, so that a photo put back where it started compares equal.
        return Zoom(
            newScale,
            (atX + panX - (atX - x) * change).coerceIn(-maxX, maxX) + 0f,
            (atY + panY - (atY - y) * change).coerceIn(-maxY, maxY) + 0f,
        )
    }
}
