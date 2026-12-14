package com.noyume.systemmonitor.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.noyume.systemmonitor.R

/**
 * Downloads the new APK with DownloadManager and opens the system installer.
 *
 * There is no listener object to keep in memory: DownloadCompleteReceiver is
 * declared in the manifest, and the download id is kept in preferences.
 */
object ApkUpdater {

    const val APK_MIME = "application/vnd.android.package-archive"

    /** State of a download, for the progress bar in the update dialog. */
    data class Progress(val bytes: Long, val total: Long, val status: Int)

    private const val APK_PREFIX = "noyume-system-monitor-"
    private const val PREFS = "noyume_update"
    private const val KEY_DOWNLOAD_ID = "download_id"

    fun download(context: Context, url: String, version: String): Long {
        val appContext = context.applicationContext

        // Ask for the "unknown apps" permission now, so the installer can open later.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            openUnknownSourcesSettings(appContext)
        }

        // The file carries the version, and the earlier files go away first.
        // DownloadManager refuses a file name that is already there, so an old
        // APK in the folder used to stop every later update without a word.
        val fileName = APK_PREFIX + version + ".apk"
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.listFiles()
            ?.forEach { file -> if (file.name.endsWith(".apk")) file.delete() }

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(appContext.getString(R.string.update_download_title))
            .setMimeType(APK_MIME)
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, fileName)

        val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = manager.enqueue(request)

        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_DOWNLOAD_ID, id)
            .apply()
        return id
    }

    /** Bytes done, total bytes and status of the download, or null when it is gone. */
    fun progress(context: Context, downloadId: Long): Progress? {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return null
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = runCatching { manager.query(query) }.getOrNull() ?: return null

        cursor.use {
            if (!it.moveToFirst()) return null
            val bytesColumn = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalColumn = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val statusColumn = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
            if (bytesColumn < 0 || totalColumn < 0 || statusColumn < 0) return null
            return Progress(
                bytes = it.getLong(bytesColumn).coerceAtLeast(0L),
                total = it.getLong(totalColumn),
                status = it.getInt(statusColumn)
            )
        }
    }

    /** Opens the installer for a finished download. Ignores downloads this app did not start. */
    fun onDownloadComplete(context: Context, downloadId: Long) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        if (prefs.getLong(KEY_DOWNLOAD_ID, -1L) != downloadId) return
        prefs.edit().remove(KEY_DOWNLOAD_ID).apply()

        val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val apkUri = manager.getUriForDownloadedFile(downloadId) ?: return

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
            // The user can install the file from the Downloads folder instead.
        }
    }

    private fun openUnknownSourcesSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            // Not every device has this screen.
        }
    }
}
