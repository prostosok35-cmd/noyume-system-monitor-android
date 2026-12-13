package com.noyume.systemmonitor.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User choices from the "Оформление" and "Настройки" screens. */
data class Settings(
    val notificationCpuTemp: Boolean = true,
    val floatingWidget: Boolean = false,
    val autoAodOnCharge: Boolean = false,
    val remindUnplug: Boolean = false,
    val unplugLevel: Int = 80,
    val remindPlug: Boolean = false,
    val plugLevel: Int = 20,
    val overheatAlert: Boolean = false,
    val cpuTempLimit: Int = 65,
    val batteryTempLimit: Int = 45,
    /** Order and visibility of the main screen cards. */
    val dashboardCards: String = DashboardLayout.DEFAULT,
    /** Lines shown in the floating window. */
    val widgetBlocks: String = DashboardLayout.DEFAULT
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
    private const val KEY_REMIND_UNPLUG = "remind_unplug"
    private const val KEY_UNPLUG_LEVEL = "unplug_level"
    private const val KEY_REMIND_PLUG = "remind_plug"
    private const val KEY_PLUG_LEVEL = "plug_level"
    private const val KEY_OVERHEAT = "overheat_alert"
    private const val KEY_CPU_TEMP_LIMIT = "cpu_temp_limit"
    private const val KEY_BATTERY_TEMP_LIMIT = "battery_temp_limit"
    private const val KEY_DASHBOARD_CARDS = "dashboard_cards"
    private const val KEY_WIDGET_BLOCKS = "widget_blocks"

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
            autoAodOnCharge = store.getBoolean(KEY_AUTO_AOD, false),
            remindUnplug = store.getBoolean(KEY_REMIND_UNPLUG, false),
            unplugLevel = store.getInt(KEY_UNPLUG_LEVEL, 80),
            remindPlug = store.getBoolean(KEY_REMIND_PLUG, false),
            plugLevel = store.getInt(KEY_PLUG_LEVEL, 20),
            overheatAlert = store.getBoolean(KEY_OVERHEAT, false),
            cpuTempLimit = store.getInt(KEY_CPU_TEMP_LIMIT, 65),
            batteryTempLimit = store.getInt(KEY_BATTERY_TEMP_LIMIT, 45),
            dashboardCards = store.getString(KEY_DASHBOARD_CARDS, DashboardLayout.DEFAULT)
                ?: DashboardLayout.DEFAULT,
            widgetBlocks = store.getString(KEY_WIDGET_BLOCKS, DashboardLayout.DEFAULT)
                ?: DashboardLayout.DEFAULT
        )
    }

    fun setNotificationCpuTemp(context: Context, value: Boolean) {
        writeBoolean(context, KEY_NOTIFICATION_CPU_TEMP, value)
        _settings.value = _settings.value.copy(notificationCpuTemp = value)
    }

    fun setFloatingWidget(context: Context, value: Boolean) {
        writeBoolean(context, KEY_FLOATING_WIDGET, value)
        _settings.value = _settings.value.copy(floatingWidget = value)
    }

    fun setAutoAodOnCharge(context: Context, value: Boolean) {
        writeBoolean(context, KEY_AUTO_AOD, value)
        _settings.value = _settings.value.copy(autoAodOnCharge = value)
    }

    fun setRemindUnplug(context: Context, value: Boolean) {
        writeBoolean(context, KEY_REMIND_UNPLUG, value)
        _settings.value = _settings.value.copy(remindUnplug = value)
    }

    fun setUnplugLevel(context: Context, value: Int) {
        writeInt(context, KEY_UNPLUG_LEVEL, value.coerceIn(50, 100))
        _settings.value = _settings.value.copy(unplugLevel = value.coerceIn(50, 100))
    }

    fun setRemindPlug(context: Context, value: Boolean) {
        writeBoolean(context, KEY_REMIND_PLUG, value)
        _settings.value = _settings.value.copy(remindPlug = value)
    }

    fun setPlugLevel(context: Context, value: Int) {
        writeInt(context, KEY_PLUG_LEVEL, value.coerceIn(5, 50))
        _settings.value = _settings.value.copy(plugLevel = value.coerceIn(5, 50))
    }

    fun setOverheatAlert(context: Context, value: Boolean) {
        writeBoolean(context, KEY_OVERHEAT, value)
        _settings.value = _settings.value.copy(overheatAlert = value)
    }

    fun setCpuTempLimit(context: Context, value: Int) {
        writeInt(context, KEY_CPU_TEMP_LIMIT, value.coerceIn(40, 100))
        _settings.value = _settings.value.copy(cpuTempLimit = value.coerceIn(40, 100))
    }

    fun setBatteryTempLimit(context: Context, value: Int) {
        writeInt(context, KEY_BATTERY_TEMP_LIMIT, value.coerceIn(35, 60))
        _settings.value = _settings.value.copy(batteryTempLimit = value.coerceIn(35, 60))
    }

    fun setDashboardCards(context: Context, value: String) {
        writeString(context, KEY_DASHBOARD_CARDS, value)
        _settings.value = _settings.value.copy(dashboardCards = value)
    }

    fun setWidgetBlocks(context: Context, value: String) {
        writeString(context, KEY_WIDGET_BLOCKS, value)
        _settings.value = _settings.value.copy(widgetBlocks = value)
    }

    /** Reads a value without a composable, for example from a receiver. */
    fun autoAodOnCharge(context: Context): Boolean {
        init(context)
        return _settings.value.autoAodOnCharge
    }

    private fun writeBoolean(context: Context, key: String, value: Boolean) {
        init(context)
        prefs?.edit()?.putBoolean(key, value)?.apply()
    }

    private fun writeInt(context: Context, key: String, value: Int) {
        init(context)
        prefs?.edit()?.putInt(key, value)?.apply()
    }

    private fun writeString(context: Context, key: String, value: String) {
        init(context)
        prefs?.edit()?.putString(key, value)?.apply()
    }
}
