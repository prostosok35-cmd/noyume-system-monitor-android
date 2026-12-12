package com.noyume.systemmonitor.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Active network type, used by the overlay to pick the network icon. */
enum class NetworkType { WIFI, MOBILE, NONE }

object NetworkMonitor {

    fun type(context: Context): NetworkType {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return NetworkType.NONE
            val network = manager.activeNetwork ?: return NetworkType.NONE
            val caps = manager.getNetworkCapabilities(network) ?: return NetworkType.NONE
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.WIFI
                else -> NetworkType.NONE
            }
        } catch (_: Exception) {
            NetworkType.NONE
        }
    }
}
