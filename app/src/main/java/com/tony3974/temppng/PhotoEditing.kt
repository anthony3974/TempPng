package com.tony3974.temppng

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

/** The same colour change is used on the live preview and on the saved photo. */
fun Filter.colorFilter(): ColorMatrixColorFilter? {
    val matrix = when (this) {
        Filter.None -> return null
        Filter.BlackAndWhite -> ColorMatrix().apply { setSaturation(0f) }
        Filter.Sepia -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
    return ColorMatrixColorFilter(matrix)
}

/** Rows filtered at a time, to avoid holding a second copy of a very large photo. */
private const val STRIP = 256

/**
 * Applies a filter and a watermark to the JPEG in [file], keeping the camera's details such
 * as the date and location. [file] is only replaced once the new version is complete.
 */
fun editPhoto(file: File, filter: Filter, watermark: String?, quality: Int) {
    // Decoding turns the picture the right way up.
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
    }
    val edited = File(file.path + ".edit")
    try {
        val canvas = Canvas(bitmap)
        filter.colorFilter()?.let { colors ->
            val paint = Paint().apply { colorFilter = colors }
            for (top in 0 until bitmap.height step STRIP) {
                val strip = Bitmap.createBitmap(
                    bitmap, 0, top, bitmap.width, minOf(STRIP, bitmap.height - top),
                )
                canvas.drawBitmap(strip, 0f, top.toFloat(), paint)
                if (strip !== bitmap) strip.recycle()
            }
        }
        if (watermark != null) drawWatermark(canvas, bitmap.width, bitmap.height, watermark)
        edited.outputStream().use {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) {
                throw IOException("Couldn't write the photo")
            }
        }
        copyDetails(file, edited)
        if (!edited.renameTo(file)) throw IOException("Couldn't replace the photo")
    } finally {
        bitmap.recycle()
        edited.delete()
    }
}

private fun drawWatermark(canvas: Canvas, width: Int, height: Int, text: String) {
    val size = minOf(width, height) * 0.035f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        alpha = 220
        textSize = size
        textAlign = Paint.Align.RIGHT
        isFakeBoldText = true
        setShadowLayer(size * 0.15f, 0f, size * 0.05f, Color.BLACK)
    }
    canvas.drawText(text, width - size, height - size, paint)
}

private val KEPT_TAGS = listOf(
    ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_OFFSET_TIME,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FLASH,
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_DATESTAMP,
)

/** The pixels are now upright, so the rotation tag is deliberately not copied. */
private fun copyDetails(from: File, to: File) {
    val source = ExifInterface(from)
    val target = ExifInterface(to)
    for (tag in KEPT_TAGS) {
        source.getAttribute(tag)?.let { target.setAttribute(tag, it) }
    }
    target.saveAttributes()
}

/** The blur measurement of a photo, always taken at the same size so results compare. */
fun measureSharpness(file: File): Double {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = 640f / maxOf(info.size.width, info.size.height)
        if (scale < 1f) {
            decoder.setTargetSize(
                (info.size.width * scale).toInt(),
                (info.size.height * scale).toInt(),
            )
        }
    }
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    for (i in pixels.indices) {
        val p = pixels[i]
        pixels[i] = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
    }
    return sharpness(pixels, bitmap.width, bitmap.height).also { bitmap.recycle() }
}
