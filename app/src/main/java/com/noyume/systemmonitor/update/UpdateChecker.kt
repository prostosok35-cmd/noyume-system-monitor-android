package com.noyume.systemmonitor.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** New release found on GitHub. */
data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val pageUrl: String
)

/**
 * Reads the latest release from GitHub and compares it with the installed version.
 * No API key is needed. GitHub allows 60 anonymous requests per hour.
 */
object UpdateChecker {

    private const val REPO = "prostosok35-cmd/noyume-system-monitor-android"
    private const val LATEST_RELEASE = "https://api.github.com/repos/$REPO/releases/latest"

    /** Returns the newer release, or null when the app is up to date or offline. */
    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val connection = try {
            URL(LATEST_RELEASE).openConnection() as HttpURLConnection
        } catch (_: Exception) {
            return@withContext null
        }

        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "NoYume-System-Monitor")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val version = json.optString("tag_name").removePrefix("v")
            if (version.isEmpty() || !isNewer(version, currentVersion)) return@withContext null

            UpdateInfo(
                version = version,
                apkUrl = firstApkUrl(json) ?: return@withContext null,
                pageUrl = json.optString("html_url")
            )
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /** First .apk asset of the release. */
    private fun firstApkUrl(json: JSONObject): String? {
        val assets = json.optJSONArray("assets") ?: return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                return asset.optString("browser_download_url").ifEmpty { null }
            }
        }
        return null
    }

    /** True when [latest] is newer than [current]. Compares the numbers, not the text. */
    fun isNewer(latest: String, current: String): Boolean {
        val latestParts = versionParts(latest)
        val currentParts = versionParts(current)
        val size = maxOf(latestParts.size, currentParts.size)

        for (index in 0 until size) {
            val left = latestParts.getOrElse(index) { 0 }
            val right = currentParts.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    private fun versionParts(version: String): List<Int> =
        version.split(".", "-", "+").map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
}
