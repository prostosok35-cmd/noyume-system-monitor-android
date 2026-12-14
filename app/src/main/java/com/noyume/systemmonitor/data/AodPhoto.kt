package com.noyume.systemmonitor.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * The user's own AOD picture.
 *
 * The picture is copied into the app folder and shrunk to a small size.
 * A full camera photo would take tens of megabytes of memory on a screen that
 * shows it as a dark silhouette, so the app keeps a small copy only.
 */
object AodPhoto {

    private const val NAME = "aod_photo.jpg"

    /** Long edge of the saved copy, in pixels. */
    private const val MAX_EDGE = 1080

    fun file(context: Context): File = File(context.filesDir, NAME)

    /** Copies the picked picture and returns its path, or null when the read failed. */
    fun save(context: Context, uri: Uri): String? {
        val target = file(context)
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return null

            var sample = 1
            while (longest / sample > MAX_EDGE) sample *= 2

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null

            target.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bitmap.recycle()
            target.absolutePath
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
