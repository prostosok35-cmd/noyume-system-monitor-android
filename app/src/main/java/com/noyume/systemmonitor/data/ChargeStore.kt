package com.noyume.systemmonitor.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One completed charge: from plugging in to unplugging. */
data class ChargeSession(
    val startedAt: Long,
    val endedAt: Long,
    val startLevel: Double,
    val endLevel: Double,
    val averageMilliAmps: Int,
    val peakMilliAmps: Int,
    val addedMah: Int,
    val plugged: String,
    val chargeType: String?
) {
    val minutes: Long get() = ((endedAt - startedAt) / 60_000L).coerceAtLeast(0L)
    val levelGain: Double get() = (endLevel - startLevel).coerceAtLeast(0.0)
}

/**
 * Everything the battery screen learns over time, saved between app starts:
 * the current calibration, the best charging current, the total charge moved
 * and the last charge sessions.
 */
object ChargeStore {

    private const val FILE = "noyume_charge"
    private const val KEY_SESSIONS = "sessions"
    private const val KEY_CURRENT_SCALE = "current_scale"
    private const val KEY_BEST_CURRENT = "best_current_ma"
    private const val KEY_THROUGHPUT = "throughput_mah"
    private const val KEY_ESTIMATED_FULL = "estimated_full_mah"
    private const val MAX_SESSIONS = 40

    private var prefs: SharedPreferences? = null

    private val _sessions = MutableStateFlow<List<ChargeSession>>(emptyList())
    val sessions: StateFlow<List<ChargeSession>> = _sessions.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _sessions.value = readSessions(store.getString(KEY_SESSIONS, null))
    }

    fun currentScale(context: Context): Double {
        init(context)
        return prefs?.getString(KEY_CURRENT_SCALE, null)?.toDoubleOrNull() ?: 1.0
    }

    fun setCurrentScale(context: Context, scale: Double) {
        init(context)
        prefs?.edit()?.putString(KEY_CURRENT_SCALE, scale.toString())?.apply()
    }

    fun bestChargingMilliAmps(context: Context): Int {
        init(context)
        return prefs?.getInt(KEY_BEST_CURRENT, 0) ?: 0
    }

    fun setBestChargingMilliAmps(context: Context, value: Int) {
        init(context)
        prefs?.edit()?.putInt(KEY_BEST_CURRENT, value)?.apply()
    }

    fun throughputMah(context: Context): Long {
        init(context)
        return prefs?.getLong(KEY_THROUGHPUT, 0L) ?: 0L
    }

    fun addThroughput(context: Context, mah: Int) {
        if (mah <= 0) return
        init(context)
        val total = throughputMah(context) + mah
        prefs?.edit()?.putLong(KEY_THROUGHPUT, total)?.apply()
    }

    /** Measured capacity of the battery, from a full charge or from two charge points. */
    fun estimatedFullMah(context: Context): Int {
        init(context)
        return prefs?.getInt(KEY_ESTIMATED_FULL, 0) ?: 0
    }

    fun setEstimatedFullMah(context: Context, value: Int) {
        init(context)
        prefs?.edit()?.putInt(KEY_ESTIMATED_FULL, value)?.apply()
    }

    /** Keeps the newest session first and drops the oldest ones. */
    fun addSession(context: Context, session: ChargeSession) {
        init(context)
        val updated = (listOf(session) + _sessions.value).take(MAX_SESSIONS)
        _sessions.value = updated
        prefs?.edit()?.putString(KEY_SESSIONS, writeSessions(updated))?.apply()
    }

    fun clearSessions(context: Context) {
        init(context)
        _sessions.value = emptyList()
        prefs?.edit()?.remove(KEY_SESSIONS)?.apply()
    }

    private fun writeSessions(sessions: List<ChargeSession>): String {
        val array = JSONArray()
        sessions.forEach { session ->
            array.put(
                JSONObject()
                    .put("startedAt", session.startedAt)
                    .put("endedAt", session.endedAt)
                    .put("startLevel", session.startLevel)
                    .put("endLevel", session.endLevel)
                    .put("average", session.averageMilliAmps)
                    .put("peak", session.peakMilliAmps)
                    .put("added", session.addedMah)
                    .put("plugged", session.plugged)
                    .put("type", session.chargeType ?: "")
            )
        }
        return array.toString()
    }

    private fun readSessions(raw: String?): List<ChargeSession> {
        if (raw.isNullOrEmpty()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                ChargeSession(
                    startedAt = item.optLong("startedAt"),
                    endedAt = item.optLong("endedAt"),
                    startLevel = item.optDouble("startLevel"),
                    endLevel = item.optDouble("endLevel"),
                    averageMilliAmps = item.optInt("average"),
                    peakMilliAmps = item.optInt("peak"),
                    addedMah = item.optInt("added"),
                    plugged = item.optString("plugged", "OTHER"),
                    chargeType = item.optString("type").ifEmpty { null }
                )
            }
        }.getOrDefault(emptyList())
    }
}
