package com.noyume.systemmonitor.monitor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Result of one speed test.
 * Download and upload are in megabits per second. Null means "could not measure".
 */
data class SpeedTestResult(
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val failed: Boolean,
    val timestampMs: Long
)

/**
 * Measures download and upload speed with the public Cloudflare speed test endpoints.
 * It needs no API key and adds no library.
 *
 * The download is time limited, so a slow connection does not block the test for long.
 */
object SpeedTest {

    private const val DOWNLOAD_URL = "https://speed.cloudflare.com/__down?bytes="
    private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"

    /** Bytes we try to download. The test stops earlier when the time limit is reached. */
    private const val DOWNLOAD_BYTES = 25_000_000L
    private const val DOWNLOAD_SECONDS = 8.0

    /** Bytes we send for the upload test. */
    private const val UPLOAD_BYTES = 10_000_000L

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val BUFFER_SIZE = 64 * 1024

    suspend fun measure(): SpeedTestResult = withContext(Dispatchers.IO) {
        val download = try {
            measureDownload()
        } catch (_: Exception) {
            null
        }

        val upload = try {
            measureUpload()
        } catch (_: Exception) {
            null
        }

        SpeedTestResult(
            downloadMbps = download,
            uploadMbps = upload,
            failed = download == null && upload == null,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun measureDownload(): Double? {
        val connection = (URL("$DOWNLOAD_URL$DOWNLOAD_BYTES").openConnection() as HttpURLConnection)
            .apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
            }

        try {
            connection.connect()
            val start = System.nanoTime()
            var totalBytes = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            connection.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    val elapsedSeconds = (System.nanoTime() - start) / 1_000_000_000.0
                    if (elapsedSeconds >= DOWNLOAD_SECONDS) break
                }
            }

            return toMbps(totalBytes, System.nanoTime() - start)
        } finally {
            connection.disconnect()
        }
    }

    private fun measureUpload(): Double? {
        val connection = (URL(UPLOAD_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(UPLOAD_BYTES.toInt())
            setRequestProperty("Content-Type", "application/octet-stream")
        }

        try {
            connection.connect()
            val buffer = ByteArray(BUFFER_SIZE)
            val start = System.nanoTime()
            var sent = 0L

            connection.outputStream.use { output ->
                while (sent < UPLOAD_BYTES) {
                    val chunk = minOf(BUFFER_SIZE.toLong(), UPLOAD_BYTES - sent).toInt()
                    output.write(buffer, 0, chunk)
                    sent += chunk
                }
                output.flush()
            }

            // Read the response, so the time includes what the server received.
            val code = connection.responseCode
            val elapsed = System.nanoTime() - start
            if (code !in 200..299) return null

            return toMbps(sent, elapsed)
        } finally {
            connection.disconnect()
        }
    }

    /** Converts a byte count and a duration to megabits per second. */
    private fun toMbps(bytes: Long, elapsedNanos: Long): Double? {
        val seconds = elapsedNanos / 1_000_000_000.0
        if (bytes <= 0L || seconds <= 0.05) return null
        return bytes * 8.0 / 1_000_000.0 / seconds
    }
}
