package com.tony3974.temppng

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** Large enough to stay sharp when zoomed, and small enough for the phone to draw. */
private const val VIEWER_PX = MAX_BITMAP_PX

/**
 * A whole photo that can be pinched to zoom and dragged around. A double tap zooms in on that
 * spot, and another one zooms back out.
 */
@Composable
fun ZoomablePhoto(file: File, modifier: Modifier = Modifier) {
    val image = rememberPhoto(file, VIEWER_PX)
    var zoom by remember(file) { mutableStateOf(Zoom()) }
    val scope = rememberCoroutineScope()
    if (image == null) {
        Box(modifier)
        return
    }

    fun PointerInputScope.zoomed(from: Zoom, at: Offset, pan: Offset, factor: Float): Zoom {
        val middle = Offset(size.width / 2f, size.height / 2f)
        return from.transform(
            atX = at.x - middle.x,
            atY = at.y - middle.y,
            panX = pan.x,
            panY = pan.y,
            factor = factor,
            viewWidth = size.width.toFloat(),
            viewHeight = size.height.toFloat(),
            imageWidth = image.width.toFloat(),
            imageHeight = image.height.toFloat(),
        )
    }

    // The double tap animation, which touching the photo again interrupts.
    val animation = remember(file) { arrayOfNulls<Job>(1) }

    Box(
        modifier
            // An enlarged photo must not cover the buttons above it.
            .clipToBounds()
            .pointerInput(image) {
                detectTransformGestures { centroid, pan, factor, _ ->
                    animation[0]?.cancel()
                    zoom = zoomed(zoom, centroid, pan, factor)
                }
            }
            .pointerInput(image) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val from = zoom
                        val to = if (from.scale > 1f) {
                            Zoom()
                        } else {
                            zoomed(from, tap, Offset.Zero, DOUBLE_TAP_ZOOM)
                        }
                        animation[0]?.cancel()
                        animation[0] = scope.launch {
                            animate(0f, 1f) { t, _ ->
                                zoom = Zoom(
                                    lerp(from.scale, to.scale, t),
                                    lerp(from.x, to.x, t),
                                    lerp(from.y, to.y, t),
                                )
                            }
                        }
                    },
                )
            },
    ) {
        Image(
            image,
            stringResource(R.string.photo),
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.x
                translationY = zoom.y
            },
            contentScale = ContentScale.Fit,
        )
    }
}
