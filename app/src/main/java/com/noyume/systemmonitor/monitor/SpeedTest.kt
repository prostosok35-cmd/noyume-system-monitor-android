package com.noyume.systemmonitor.monitor

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs

/**
 * Result of one speed test.
 * Ping and jitter are in milliseconds, speeds are in megabits per second.
 * [loadedPingMs] is the ping while the download was running: a big difference
 * from [pingMs] means the connection suffers under load.
 * Null means "could not measure".
 */
data class SpeedTestResult(
    val pingMs: Int?,
    val jitterMs: Int? = null,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val loadedPingMs: Int? = null
) {
    /** True when at least one speed was measured. */
    val hasSpeed: Boolean
        get() = downloadMbps != null || uploadMbps != null
}

/**
 * Measures ping, jitter, download and upload with the public Cloudflare endpoints
 * and the Cloudflare DNS address. It needs no API key and no library.
 *
 * Each step catches its own error, so one failed step does not spoil the others.
 * [measure] also reports the speed while it downloads, for the live chart.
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
    private const val SAMPLE_INTERVAL_MS = 250L

    suspend fun measure(onSpeed: (Double) -> Unit = {}): SpeedTestResult =
        withContext(Dispatchers.IO) {
            val (ping, jitter) = runCatching { pingNow(PING_TRIES) }
                .getOrNull() ?: (null to null)

            var download: Double? = null
            var loadedPing: Int? = null
            coroutineScope {
                // The same ping runs again while the download loads the line.
                val duringLoad = async {
                    delay(2_500)
                    runCatching { pingNow(1).first }.getOrNull()
                }
                download = runCatching { measureDownload(onSpeed) }.getOrNull()
                // A stopped service must stop the test too, so cancellation goes on.
                loadedPing = try {
                    duringLoad.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }

            SpeedTestResult(
                pingMs = ping,
                jitterMs = jitter,
                downloadMbps = download,
                uploadMbps = runCatching { measureUpload() }.getOrNull(),
                loadedPingMs = loadedPing
            )
        }

    /** True when a connection to a public DNS server works. */
    fun hasInternet(): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(PING_HOST, PING_PORT), 2_500)
            true
        }
    } catch (_: Exception) {
        false
    }

    /**
     * Time to open a TCP connection: best time and jitter.
     * TCP works without root, ICMP echo does not.
     */
    private fun pingNow(tries: Int): Pair<Int?, Int?> {
        val times = mutableListOf<Long>()

        repeat(tries) {
            try {
                Socket().use { socket ->
                    val start = System.nanoTime()
                    socket.connect(InetSocketAddress(PING_HOST, PING_PORT), PING_TIMEOUT_MS)
                    times += (System.nanoTime() - start) / 1_000_000L
                }
            } catch (_: Exception) {
                // One failed try is fine: the next one may work.
            }
        }

        if (times.isEmpty()) return null to null
        val jitter = if (times.size < 2) {
            null
        } else {
            times.zipWithNext { a, b -> abs(b - a) }.average().toInt()
        }
        return times.min().toInt() to jitter
    }

    private fun measureDownload(onSpeed: (Double) -> Unit): Double? {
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
            var lastSampleAt = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            connection.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read

                    val elapsedMs = (System.nanoTime() - start) / 1_000_000L
                    if (elapsedMs - lastSampleAt >= SAMPLE_INTERVAL_MS) {
                        lastSampleAt = elapsedMs
                        toMbps(totalBytes, System.nanoTime() - start)?.let(onSpeed)
                    }
                    if (elapsedMs / 1000.0 >= DOWNLOAD_SECONDS) break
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

    /** Converts a byte count and a duration to megabits per second. */
    private fun toMbps(bytes: Long, elapsedNanos: Long): Double? {
        val seconds = elapsedNanos / 1_000_000_000.0
        if (bytes <= 0L || seconds <= 0.05) return null
        return bytes * 8.0 / 1_000_000.0 / seconds
    }
}
