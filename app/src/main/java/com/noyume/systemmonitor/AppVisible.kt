package com.noyume.systemmonitor

/**
 * True while the main screen of the app is in front.
 *
 * Android 10 and newer blocks a screen start from the background. When the app
 * is in front, the start is allowed and happens at once. When it is not, the app
 * uses a full screen notification instead. See
 * [com.noyume.systemmonitor.service.ScreenLauncher].
 */
object AppVisible {
    @Volatile
    var isVisible = false
}
