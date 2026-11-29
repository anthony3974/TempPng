package com.tony3974.temppng

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.net.toUri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Permanent copies in the phone's gallery, in Pictures/TempPng. An app may add pictures, and
 * delete the ones it added, without any storage permission.
 */
object Gallery {

    /** Returns the new copy's address, or null if it couldn't be saved. */
    fun save(context: Context, file: File, takenAt: Long): String? {
        val resolver = context.contentResolver
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(takenAt))
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "TempPng_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TempPng")
            put(MediaStore.Images.Media.DATE_TAKEN, takenAt)
            // Hidden from other apps until the copy is complete.
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        var uri: Uri? = null
        return try {
            uri = resolver.insert(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            ) ?: return null
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
            uri.toString()
        } catch (e: Exception) {
            Log.e("TempPng", "Couldn't save to the gallery", e)
            uri?.let { delete(context, it.toString()) }
            null
        }
    }

    /** False once the copy has been deleted from the gallery. */
    fun exists(context: Context, uri: String): Boolean = try {
        context.contentResolver
            .query(uri.toUri(), arrayOf(MediaStore.Images.Media._ID), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (_: Exception) {
        false
    }

    fun delete(context: Context, uri: String) {
        try {
            context.contentResolver.delete(uri.toUri(), null, null)
        } catch (e: Exception) {
            // Android no longer treats the copy as ours, so it stays.
            Log.w("TempPng", "Couldn't delete the gallery copy", e)
        }
    }
}
