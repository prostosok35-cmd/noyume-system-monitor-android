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

    private const val APK_FILE = "noyume-system-monitor-update.apk"
    private const val PREFS = "noyume_update"
    private const val KEY_DOWNLOAD_ID = "download_id"

    fun download(context: Context, url: String) {
        val appContext = context.applicationContext

        // Ask for the "unknown apps" permission now, so the installer can open later.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            openUnknownSourcesSettings(appContext)
        }

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(appContext.getString(R.string.update_download_title))
            .setMimeType(APK_MIME)
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, APK_FILE)

        val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = manager.enqueue(request)

        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_DOWNLOAD_ID, id)
            .apply()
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
