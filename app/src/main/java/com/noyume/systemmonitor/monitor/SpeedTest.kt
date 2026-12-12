package com.noyume.systemmonitor.monitor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * Result of one speed test.
 * Ping is in milliseconds, speeds are in megabits per second.
 * Null means "could not measure".
 */
data class SpeedTestResult(
    val pingMs: Int?,
    val downloadMbps: Double?,
    val uploadMbps: Double?
) {
    /** True when at least one speed was measured. */
    val hasSpeed: Boolean
        get() = downloadMbps != null || uploadMbps != null
}

/**
 * Measures ping, download and upload with the public Cloudflare endpoints
 * and the Cloudflare DNS address. It needs no API key and no library.
 *
 * Each step catches its own error, so one failed step does not spoil the others.
 */
object SpeedTest {

    private const val PING_HOST = "1.1.1.1"
    private const val PING_PORT = 443
    private const val PING_TRIES = 3
    private const val PING_TIMEOUT_MS = 3_000

    private const val DOWNLOAD_URL = "https://speed.cloudflare.com/__down?bytes="
    private const val DOWNLOAD_BYTES = 25_000_000L
    private const val DOWNLOAD_SECONDS = 8.0

    private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"
    private const val UPLOAD_BYTES = 10_000_000L

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val BUFFER_SIZE = 64 * 1024

    suspend fun measure(): SpeedTestResult = withContext(Dispatchers.IO) {
        SpeedTestResult(
            pingMs = runCatching { measurePing() }.getOrNull(),
            downloadMbps = runCatching { measureDownload() }.getOrNull(),
            uploadMbps = runCatching { measureUpload() }.getOrNull()
        )
    }

    /**
     * Time to open a TCP connection, in milliseconds.
     * TCP works without root, ICMP echo does not.
     * Takes the best of several tries, because the first one includes DNS and route setup.
     */
    private fun measurePing(): Int? {
        var best = Long.MAX_VALUE

        repeat(PING_TRIES) {
            try {
                Socket().use { socket ->
                    val start = System.nanoTime()
                    socket.connect(InetSocketAddress(PING_HOST, PING_PORT), PING_TIMEOUT_MS)
                    val elapsed = (System.nanoTime() - start) / 1_000_000L
                    best = minOf(best, elapsed)
                }
            } catch (_: Exception) {
                // One failed try is fine: the next one may work.
            }
        }

        return if (best == Long.MAX_VALUE) null else best.toInt()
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
                    if (elapsedSeconds(start) >= DOWNLOAD_SECONDS) break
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
            if (connection.responseCode !in 200..299) return null

            return toMbps(sent, System.nanoTime() - start)
        } finally {
            connection.disconnect()
        }
    }

    private fun elapsedSeconds(startNanos: Long): Double =
        (System.nanoTime() - startNanos) / 1_000_000_000.0

    /** Converts a byte count and a duration to megabits per second. */
    private fun toMbps(bytes: Long, elapsedNanos: Long): Double? {
        val seconds = elapsedNanos / 1_000_000_000.0
        if (bytes <= 0L || seconds <= 0.05) return null
        return bytes * 8.0 / 1_000_000.0 / seconds
    }
}
