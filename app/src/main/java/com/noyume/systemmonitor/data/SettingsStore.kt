package com.noyume.systemmonitor.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User choices from the "Оформление" screen. */
data class Settings(
    val notificationCpuTemp: Boolean = true,
    val floatingWidget: Boolean = false,
    val autoAodOnCharge: Boolean = false
)

/**
 * Small settings store on SharedPreferences.
 * Any screen, service or receiver reads the same values through [settings].
 */
object SettingsStore {

    private const val FILE = "noyume_settings"
    private const val KEY_NOTIFICATION_CPU_TEMP = "notification_cpu_temp"
    private const val KEY_FLOATING_WIDGET = "floating_widget"
    private const val KEY_AUTO_AOD = "auto_aod_on_charge"

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** Safe to call many times and from every component. */
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        _settings.value = Settings(
            notificationCpuTemp = store.getBoolean(KEY_NOTIFICATION_CPU_TEMP, true),
            floatingWidget = store.getBoolean(KEY_FLOATING_WIDGET, false),
            autoAodOnCharge = store.getBoolean(KEY_AUTO_AOD, false)
        )
    }

    fun setNotificationCpuTemp(context: Context, value: Boolean) {
        write(context, KEY_NOTIFICATION_CPU_TEMP, value)
        _settings.value = _settings.value.copy(notificationCpuTemp = value)
    }

    fun setFloatingWidget(context: Context, value: Boolean) {
        write(context, KEY_FLOATING_WIDGET, value)
        _settings.value = _settings.value.copy(floatingWidget = value)
    }

    fun setAutoAodOnCharge(context: Context, value: Boolean) {
        write(context, KEY_AUTO_AOD, value)
        _settings.value = _settings.value.copy(autoAodOnCharge = value)
    }

    /** Reads a value without a composable, for example from a receiver. */
    fun autoAodOnCharge(context: Context): Boolean {
        init(context)
        return _settings.value.autoAodOnCharge
    }

    private fun write(context: Context, key: String, value: Boolean) {
        init(context)
        prefs?.edit()?.putBoolean(key, value)?.apply()
    }
}
