package com.tony3974.temppng

import org.junit.Assert.assertEquals
import org.junit.Test

class SharpnessTest {
    private val size = 128

    private fun picture(value: (x: Int, y: Int) -> Int) =
        IntArray(size * size) { value(it % size, it / size) }

    private fun level(grey: IntArray) = blurLevel(sharpness(grey, size, size))

    @Test
    fun crispEdgesAreSharp() {
        assertEquals(BlurLevel.Sharp, level(picture { x, y -> if ((x / 8 + y / 8) % 2 == 0) 40 else 210 }))
    }

    @Test
    fun aSmoothGradientIsBlurry() {
        assertEquals(BlurLevel.Blurry, level(picture { x, _ -> x }))
    }

    @Test
    fun aSharpSubjectOnAPlainBackgroundIsSharp() {
        // Detail in the middle quarter only.
        val grey = picture { x, y ->
            if (x in 32 until 96 && y in 32 until 96 && (x / 4 + y / 4) % 2 == 0) 220 else 100
        }
        assertEquals(BlurLevel.Sharp, level(grey))
    }
}
