package com.tony3974.temppng

import java.io.File
import java.util.concurrent.TimeUnit

/** A saved photo. [takenAt] is in milliseconds since 1970. */
data class Photo(val file: File, val takenAt: Long) {
    fun timeLeft(now: Long): Long = takenAt + PhotoStore.LIFETIME_MS - now
}

/**
 * The temporary photos, one JPEG each in [dir]. The file name is the time the photo was taken,
 * so copying or touching a file can't give it a longer life.
 */
class PhotoStore(private val dir: File) {

    /** Where the camera writes a new photo. It doesn't count as a photo until [keep] is called. */
    fun newPartFile(takenAt: Long): File {
        dir.mkdirs()
        return File(dir, "$takenAt$PART")
    }

    /** Turns a fully written [part] file into a photo. */
    fun keep(part: File): Boolean =
        part.renameTo(File(dir, part.name.removeSuffix(PART) + PHOTO))

    /** Newest first. */
    fun list(): List<Photo> = files()
        .mapNotNull { file -> takenAt(file, PHOTO)?.let { Photo(file, it) } }
        .sortedByDescending { it.takenAt }

    /** Deletes photos that have reached their lifetime, and half-written files left by a crash. */
    fun deleteExpired(now: Long) {
        for (file in files()) {
            val photo = takenAt(file, PHOTO)
            val part = takenAt(file, PART)
            if (photo != null && now - photo >= LIFETIME_MS ||
                part != null && now - part >= PART_LIFETIME_MS
            ) {
                file.delete()
            }
        }
    }

    fun delete(photo: Photo) {
        photo.file.delete()
    }

    private fun files(): List<File> = dir.listFiles()?.toList().orEmpty()

    private fun takenAt(file: File, suffix: String): Long? =
        if (file.name.endsWith(suffix)) file.name.removeSuffix(suffix).toLongOrNull() else null

    companion object {
        val LIFETIME_MS = TimeUnit.HOURS.toMillis(24)

        /** Long enough that a photo still being saved is never deleted. */
        private val PART_LIFETIME_MS = TimeUnit.MINUTES.toMillis(10)
        private const val PHOTO = ".jpg"
        private const val PART = ".part"
    }
}

/** "23h 5m left", rounded up to the next minute so a new photo reads "24h 0m left". */
fun timeLeftLabel(millis: Long): String {
    val minutes = (millis.coerceAtLeast(0) + 59_999) / 60_000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m left" else "${minutes}m left"
}
