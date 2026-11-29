package com.tony3974.temppng

/** How blurry a photo looks, judged from its [sharpness]. */
enum class BlurLevel(val label: String) { Sharp("Sharp"), Soft("Soft"), Blurry("Blurry") }

private const val SOFT_BELOW = 300.0
private const val BLURRY_BELOW = 100.0
private const val TILES = 8

fun blurLevel(sharpness: Double): BlurLevel = when {
    sharpness < BLURRY_BELOW -> BlurLevel.Blurry
    sharpness < SOFT_BELOW -> BlurLevel.Soft
    else -> BlurLevel.Sharp
}

/**
 * Measures the detail in a greyscale picture: the variance of its Laplacian, which is high
 * where there are crisp edges. It is worked out in tiles and one of the best is used, so a
 * sharp subject in front of a plain or out of focus background still counts as sharp.
 */
fun sharpness(grey: IntArray, width: Int, height: Int): Double {
    require(grey.size == width * height)
    val scores = mutableListOf<Double>()
    for (row in 0 until TILES) {
        for (column in 0 until TILES) {
            // The outermost pixels have no neighbours on one side, so they're left out.
            val left = maxOf(1, column * width / TILES)
            val right = minOf(width - 1, (column + 1) * width / TILES)
            val top = maxOf(1, row * height / TILES)
            val bottom = minOf(height - 1, (row + 1) * height / TILES)
            var count = 0
            var sum = 0.0
            var squares = 0.0
            for (y in top until bottom) {
                for (x in left until right) {
                    val i = y * width + x
                    val value = (grey[i - 1] + grey[i + 1] + grey[i - width] + grey[i + width] -
                        4 * grey[i]).toDouble()
                    count++
                    sum += value
                    squares += value * value
                }
            }
            if (count > 0) {
                val mean = sum / count
                scores += squares / count - mean * mean
            }
        }
    }
    if (scores.isEmpty()) return 0.0
    scores.sort()
    return scores[(scores.size - 1) * 9 / 10]
}
