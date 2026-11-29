package com.tony3974.temppng

import android.content.Context
import androidx.core.content.edit

/** What automatic cleanup has removed since the app was installed. */
data class CleanupStats(val files: Int = 0, val bytes: Long = 0)

class StatsStore(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)

    fun load() = CleanupStats(prefs.getInt("files", 0), prefs.getLong("bytes", 0))

    fun add(files: Int, bytes: Long) {
        val old = load()
        prefs.edit {
            putInt("files", old.files + files)
            putLong("bytes", old.bytes + bytes)
        }
    }
}

private val cleanupLock = Any()

/** Deletes every expired photo, and its gallery copy if the settings ask for that. */
fun cleanUp(context: Context, store: PhotoStore, settings: AppSettings, now: Long) {
    synchronized(cleanupLock) {
        var files = 0
        var bytes = 0L
        for (photo in store.expired(now, settings.lifetime.millis)) {
            if (settings.deleteSavedCopies) {
                photo.savedUri?.let { Gallery.delete(context, it) }
            }
            val size = photo.file.length()
            store.delete(photo)
            if (!photo.file.exists()) {
                files++
                bytes += size
            }
        }
        if (files > 0) StatsStore(context).add(files, bytes)
    }
}

/** "0 B", "412 KB", "563.7 MB" */
fun sizeLabel(bytes: Long): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    bytes < 1_000_000_000 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1e6)
    else -> String.format(java.util.Locale.US, "%.2f GB", bytes / 1e9)
}
