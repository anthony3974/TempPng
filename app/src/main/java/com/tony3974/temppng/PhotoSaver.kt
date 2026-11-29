package com.tony3974.temppng

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SaveResult { Saved, SavedWithoutEdits, Failed }

object PhotoSaver {
    /** Not tied to a screen, so a photo is finished even if the screen goes away. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Measures, edits and keeps a photo the camera has just written to [part]. */
    fun finish(store: PhotoStore, part: File, takenAt: Long, settings: AppSettings) =
        scope.async {
            val sharpness = if (settings.blurDetection) {
                attempt("measure") { measureSharpness(part) }
            } else {
                null
            }
            var edited = true
            if (settings.filter != Filter.None || settings.watermark) {
                val watermark = if (settings.watermark) {
                    "TempPng  " +
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(takenAt))
                } else {
                    null
                }
                val quality = if (settings.highQuality) 100 else 95
                edited = attempt("edit") {
                    editPhoto(part, settings.filter, watermark, quality)
                } != null
            }
            if (!store.keep(part)) {
                SaveResult.Failed
            } else {
                sharpness?.let { value -> attempt("note") { store.setSharpness(takenAt, value) } }
                if (edited) SaveResult.Saved else SaveResult.SavedWithoutEdits
            }
        }

    /** Extras must never cost the photo itself, even when memory runs out on a huge one. */
    private fun <T : Any> attempt(what: String, block: () -> T): T? = try {
        block()
    } catch (e: Exception) {
        Log.e("TempPng", "Couldn't $what the photo", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.e("TempPng", "Not enough memory to $what the photo", e)
        null
    }
}
