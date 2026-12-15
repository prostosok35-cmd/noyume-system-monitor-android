package com.noyume.systemmonitor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Short journal of the AOD and charging events, shown on the Settings screen.
 * It tells why a screen did or did not open on this phone: the receiver, the
 * service poll, the permissions and the start call all leave a line here.
 *
 * Kept in memory only: after a restart the journal is empty again.
 */
object Diag {

    private const val LIMIT = 40
    private val format = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    @Synchronized
    fun log(text: String) {
        val time = format.format(Date())
        _lines.value = (_lines.value + "$time  $text").takeLast(LIMIT)
    }

    @Synchronized
    fun clear() {
        _lines.value = emptyList()
    }
}
