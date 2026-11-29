package com.tony3974.temppng

import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit

/**
 * A temporary photo. [takenAt] is in milliseconds since 1970. [savedUri] is the copy in the
 * gallery, if one was saved, and [sharpness] is the blur measurement, if one was made.
 */
data class Photo(
    val file: File,
    val takenAt: Long,
    val savedUri: String? = null,
    val sharpness: Double? = null,
) {
    fun timeLeft(now: Long, lifetime: Long): Long = takenAt + lifetime - now

    fun isExpired(now: Long, lifetime: Long): Boolean = timeLeft(now, lifetime) <= 0
}

/**
 * The temporary photos, one JPEG each in [dir]. The file name is the time the photo was taken,
 * so copying or touching a file can't give it a longer life. Anything else known about a photo
 * is in a small file beside it.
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
        .mapNotNull { file ->
            val takenAt = takenAt(file, PHOTO) ?: return@mapNotNull null
            val info = readInfo(takenAt)
            Photo(
                file = file,
                takenAt = takenAt,
                savedUri = info.getProperty(SAVED_URI),
                sharpness = info.getProperty(SHARPNESS)?.toDoubleOrNull(),
            )
        }
        .sortedByDescending { it.takenAt }

    /** The photos that have reached the end of their [lifetime]. */
    fun expired(now: Long, lifetime: Long): List<Photo> =
        list().filter { it.isExpired(now, lifetime) }

    fun delete(photo: Photo) {
        photo.file.delete()
        // If the picture couldn't be deleted, keep what's known about it.
        if (!photo.file.exists()) infoFile(photo.takenAt).delete()
    }

    fun setSavedUri(takenAt: Long, uri: String) = writeInfo(takenAt, SAVED_URI, uri)

    fun setSharpness(takenAt: Long, value: Double) = writeInfo(takenAt, SHARPNESS, value.toString())

    /** Removes half-written files left by a crash, and details of photos that are gone. */
    fun deleteLeftovers(now: Long) {
        for (file in files()) {
            if (takenAt(file, PHOTO) != null) continue
            val info = takenAt(file, INFO)
            val leftover = if (info != null) {
                !File(dir, "$info$PHOTO").exists()
            } else {
                // A photo being written, edited or annotated: "<time>.something".
                val started = file.name.substringBefore('.').toLongOrNull()
                started != null && now - started >= PART_LIFETIME_MS &&
                    now - file.lastModified() >= PART_LIFETIME_MS
            }
            if (leftover) file.delete()
        }
    }

    @Synchronized
    private fun writeInfo(takenAt: Long, key: String, value: String) {
        val info = readInfo(takenAt)
        info.setProperty(key, value)
        dir.mkdirs()
        val temp = File(dir, "$takenAt$INFO.tmp")
        temp.outputStream().use { info.store(it, null) }
        temp.renameTo(infoFile(takenAt))
    }

    private fun readInfo(takenAt: Long) = Properties().apply {
        val file = infoFile(takenAt)
        if (file.exists()) file.inputStream().use { load(it) }
    }

    private fun infoFile(takenAt: Long) = File(dir, "$takenAt$INFO")

    private fun files(): List<File> = dir.listFiles()?.toList().orEmpty()

    private fun takenAt(file: File, suffix: String): Long? =
        if (file.name.endsWith(suffix)) file.name.removeSuffix(suffix).toLongOrNull() else null

    private companion object {
        /** Long enough that a photo still being saved is never deleted. */
        val PART_LIFETIME_MS = TimeUnit.MINUTES.toMillis(10)
        const val PHOTO = ".jpg"
        const val PART = ".part"
        const val INFO = ".info"
        const val SAVED_URI = "savedUri"
        const val SHARPNESS = "sharpness"
    }
}

/** "23h 5m left", rounded up to the next minute so a new 1 day photo reads "24h 0m left". */
fun timeLeftLabel(millis: Long): String {
    if (millis <= 0) return "Expired"
    val minutes = (millis + 59_999) / 60_000
    return when {
        minutes >= 48 * 60 -> "${minutes / (24 * 60)}d ${minutes / 60 % 24}h left"
        minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m left"
        else -> "${minutes}m left"
    }
}
