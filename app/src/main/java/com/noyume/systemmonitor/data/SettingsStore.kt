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
    val widgetBlocks: String = DashboardLayout.DEFAULT,
    /** Show the charging animation on the unlocked screen. */
    val chargingAnimation: Boolean = false,
    /** 0 pulse, 1 ring, 2 wave. */
    val chargingTheme: Int = 0,
    /** Seconds the animation stays on the screen. */
    val chargingSeconds: Int = 5,
    /** 0 auto, 1 tap, 2 button. */
    val chargingClose: Int = 0,
    val chargingShowPercent: Boolean = true,
    val chargingShowPower: Boolean = true,
    val chargingShowClock: Boolean = true,
    /** React to a wireless charger as well. */
    val chargingWireless: Boolean = true,
    /** Move the AOD carousel to the charging page when the cable goes in. */
    val aodChargeSlide: Boolean = true,
    /** Two quick taps on the AOD screen close it. */
    val aodDoubleTapClose: Boolean = true,
    /** The AOD screen closes when the phone screen goes off. */
    val aodCloseOnScreenOff: Boolean = true,
    /** The AOD screen opens by itself when the phone screen goes off. */
    val aodOnScreenOff: Boolean = false,
    /** Minutes the AOD burns without a charger before it closes itself. */
    val aodMinutes: Int = 15,
    /** The AOD never closes itself: burn-in protection gets stronger instead. */
    val aodNeverClose: Boolean = false,
    /** AOD brightness in percent: 1 is the dimmest, 100 the brightest. */
    val aodBrightness: Int = 1,
    /** Layers of the AOD clock page. */
    val aodShowClock: Boolean = true,
    /** Clock as hands instead of digits. */
    val aodAnalogClock: Boolean = false,
    val aodShowDate: Boolean = true,
    /** 0 text, 1 ring, 2 hidden. */
    val aodBatteryMode: Int = 0,
    /** Mini load chart under the clock. */
    val aodShowCpuChart: Boolean = false,
    /** Player buttons on the clock page of the AOD. */
    val aodShowMusic: Boolean = true,
    /** 0 none, 1 moon, 2 stars, 3 waves. */
    val aodBackdrop: Int = 0,
    /** Path of the user's own AOD picture, empty when there is none. */
    val aodPhoto: String = "",
    /** 0 compact, 1 expanded, 2 edge strip. */
    val widgetStyle: Int = 0,
    /** Background opacity of the floating window, in percent. */
    val widgetAlpha: Int = 95,
    /** Accent color of the floating window, as #RRGGBB. */
    val widgetAccent: String = "#00FFCC",
    /** The window only shows numbers and lets every touch through. */
    val widgetClickThrough: Boolean = false,
    /** Open the AOD screen after the charging animation ends. */
    val chargingToAod: Boolean = true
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
    private const val KEY_CHARGING_ANIMATION = "charging_animation"
    private const val KEY_CHARGING_THEME = "charging_theme"
    private const val KEY_CHARGING_SECONDS = "charging_seconds"
    private const val KEY_CHARGING_CLOSE = "charging_close"
    private const val KEY_CHARGING_PERCENT = "charging_show_percent"
    private const val KEY_CHARGING_POWER = "charging_show_power"
    private const val KEY_CHARGING_CLOCK = "charging_show_clock"
    private const val KEY_CHARGING_WIRELESS = "charging_wireless"
    private const val KEY_AOD_CHARGE_SLIDE = "aod_charge_slide"
    private const val KEY_AOD_DOUBLE_TAP = "aod_double_tap_close"
    private const val KEY_AOD_SCREEN_OFF = "aod_close_on_screen_off"
    private const val KEY_AOD_ON_SCREEN_OFF = "aod_on_screen_off"
    private const val KEY_AOD_MINUTES = "aod_minutes"
    private const val KEY_AOD_NEVER_CLOSE = "aod_never_close"
    private const val KEY_AOD_BRIGHTNESS = "aod_brightness"
    private const val KEY_ONBOARDING_DONE = "onboarding_done"
    private const val KEY_AOD_SHOW_CLOCK = "aod_show_clock"
    private const val KEY_AOD_ANALOG = "aod_analog_clock"
    private const val KEY_AOD_SHOW_DATE = "aod_show_date"
    private const val KEY_AOD_BATTERY_MODE = "aod_battery_mode"
    private const val KEY_AOD_CPU_CHART = "aod_cpu_chart"
    private const val KEY_AOD_SHOW_MUSIC = "aod_show_music"
    private const val KEY_AOD_BACKDROP = "aod_backdrop"
    private const val KEY_AOD_PHOTO = "aod_photo"
    private const val KEY_WIDGET_STYLE = "widget_style"
    private const val KEY_WIDGET_ALPHA = "widget_alpha"
    private const val KEY_WIDGET_ACCENT = "widget_accent"
    private const val KEY_WIDGET_CLICK_THROUGH = "widget_click_through"
    private const val KEY_CHARGING_TO_AOD = "charging_to_aod"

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
                ?: DashboardLayout.DEFAULT,
            chargingAnimation = store.getBoolean(KEY_CHARGING_ANIMATION, false),
            chargingTheme = store.getInt(KEY_CHARGING_THEME, 0),
            chargingSeconds = store.getInt(KEY_CHARGING_SECONDS, 5),
            chargingClose = store.getInt(KEY_CHARGING_CLOSE, 0),
            chargingShowPercent = store.getBoolean(KEY_CHARGING_PERCENT, true),
            chargingShowPower = store.getBoolean(KEY_CHARGING_POWER, true),
            chargingShowClock = store.getBoolean(KEY_CHARGING_CLOCK, true),
            chargingWireless = store.getBoolean(KEY_CHARGING_WIRELESS, true),
            aodChargeSlide = store.getBoolean(KEY_AOD_CHARGE_SLIDE, true),
            aodDoubleTapClose = store.getBoolean(KEY_AOD_DOUBLE_TAP, true),
            aodCloseOnScreenOff = store.getBoolean(KEY_AOD_SCREEN_OFF, true),
            aodOnScreenOff = store.getBoolean(KEY_AOD_ON_SCREEN_OFF, false),
            aodMinutes = store.getInt(KEY_AOD_MINUTES, 15).coerceIn(5, 30),
            aodNeverClose = store.getBoolean(KEY_AOD_NEVER_CLOSE, false),
            aodBrightness = store.getInt(KEY_AOD_BRIGHTNESS, 1).coerceIn(1, 100),
            aodShowClock = store.getBoolean(KEY_AOD_SHOW_CLOCK, true),
            aodAnalogClock = store.getBoolean(KEY_AOD_ANALOG, false),
            aodShowDate = store.getBoolean(KEY_AOD_SHOW_DATE, true),
            aodBatteryMode = store.getInt(KEY_AOD_BATTERY_MODE, 0).coerceIn(0, 2),
            aodShowCpuChart = store.getBoolean(KEY_AOD_CPU_CHART, false),
            aodShowMusic = store.getBoolean(KEY_AOD_SHOW_MUSIC, true),
            aodBackdrop = store.getInt(KEY_AOD_BACKDROP, 0).coerceIn(0, 3),
            aodPhoto = store.getString(KEY_AOD_PHOTO, "") ?: "",
            widgetStyle = store.getInt(KEY_WIDGET_STYLE, 0).coerceIn(0, 2),
            widgetAlpha = store.getInt(KEY_WIDGET_ALPHA, 95).coerceIn(20, 100),
            widgetAccent = store.getString(KEY_WIDGET_ACCENT, "#00FFCC") ?: "#00FFCC",
            widgetClickThrough = store.getBoolean(KEY_WIDGET_CLICK_THROUGH, false),
            chargingToAod = store.getBoolean(KEY_CHARGING_TO_AOD, true)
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

    /** False until the user passes the first-launch walkthrough. */
    fun isOnboardingDone(context: Context): Boolean {
        init(context)
        return prefs?.getBoolean(KEY_ONBOARDING_DONE, false) ?: false
    }

    fun setOnboardingDone(context: Context, value: Boolean) {
        init(context)
        prefs?.edit()?.putBoolean(KEY_ONBOARDING_DONE, value)?.apply()
    }

    /** The current values, for a receiver or a screen without a composable. */
    fun current(context: Context): Settings {
        init(context)
        return _settings.value
    }

    /**
     * Writes the whole set at once. Steps with several related switches
     * (the charging group) change them together, so one save is enough.
     */
    fun save(context: Context, value: Settings) {
        init(context)
        val editor = prefs?.edit() ?: return
        editor
            .putBoolean(KEY_NOTIFICATION_CPU_TEMP, value.notificationCpuTemp)
            .putBoolean(KEY_FLOATING_WIDGET, value.floatingWidget)
            .putBoolean(KEY_AUTO_AOD, value.autoAodOnCharge)
            .putBoolean(KEY_REMIND_UNPLUG, value.remindUnplug)
            .putInt(KEY_UNPLUG_LEVEL, value.unplugLevel)
            .putBoolean(KEY_REMIND_PLUG, value.remindPlug)
            .putInt(KEY_PLUG_LEVEL, value.plugLevel)
            .putBoolean(KEY_OVERHEAT, value.overheatAlert)
            .putInt(KEY_CPU_TEMP_LIMIT, value.cpuTempLimit)
            .putInt(KEY_BATTERY_TEMP_LIMIT, value.batteryTempLimit)
            .putString(KEY_DASHBOARD_CARDS, value.dashboardCards)
            .putString(KEY_WIDGET_BLOCKS, value.widgetBlocks)
            .putBoolean(KEY_CHARGING_ANIMATION, value.chargingAnimation)
            .putInt(KEY_CHARGING_THEME, value.chargingTheme)
            .putInt(KEY_CHARGING_SECONDS, value.chargingSeconds)
            .putInt(KEY_CHARGING_CLOSE, value.chargingClose)
            .putBoolean(KEY_CHARGING_PERCENT, value.chargingShowPercent)
            .putBoolean(KEY_CHARGING_POWER, value.chargingShowPower)
            .putBoolean(KEY_CHARGING_CLOCK, value.chargingShowClock)
            .putBoolean(KEY_CHARGING_WIRELESS, value.chargingWireless)
            .putBoolean(KEY_AOD_CHARGE_SLIDE, value.aodChargeSlide)
            .putBoolean(KEY_AOD_DOUBLE_TAP, value.aodDoubleTapClose)
            .putBoolean(KEY_AOD_SCREEN_OFF, value.aodCloseOnScreenOff)
            .putBoolean(KEY_AOD_ON_SCREEN_OFF, value.aodOnScreenOff)
            .putInt(KEY_AOD_MINUTES, value.aodMinutes.coerceIn(5, 30))
            .putBoolean(KEY_AOD_NEVER_CLOSE, value.aodNeverClose)
            .putInt(KEY_AOD_BRIGHTNESS, value.aodBrightness.coerceIn(1, 100))
            .putBoolean(KEY_AOD_SHOW_CLOCK, value.aodShowClock)
            .putBoolean(KEY_AOD_ANALOG, value.aodAnalogClock)
            .putBoolean(KEY_AOD_SHOW_DATE, value.aodShowDate)
            .putInt(KEY_AOD_BATTERY_MODE, value.aodBatteryMode.coerceIn(0, 2))
            .putBoolean(KEY_AOD_CPU_CHART, value.aodShowCpuChart)
            .putBoolean(KEY_AOD_SHOW_MUSIC, value.aodShowMusic)
            .putInt(KEY_AOD_BACKDROP, value.aodBackdrop.coerceIn(0, 3))
            .putString(KEY_AOD_PHOTO, value.aodPhoto)
            .putInt(KEY_WIDGET_STYLE, value.widgetStyle.coerceIn(0, 2))
            .putInt(KEY_WIDGET_ALPHA, value.widgetAlpha.coerceIn(20, 100))
            .putString(KEY_WIDGET_ACCENT, value.widgetAccent)
            .putBoolean(KEY_WIDGET_CLICK_THROUGH, value.widgetClickThrough)
            .putBoolean(KEY_CHARGING_TO_AOD, value.chargingToAod)
            .apply()
        _settings.value = value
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
