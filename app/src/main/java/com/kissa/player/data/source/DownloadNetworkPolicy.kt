package com.kissa.player.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class NetworkPolicyDecision(
    val allowed: Boolean,
    val blockReason: String? = null
)

/**
 * Pure policy evaluation + ConnectivityManager wrapper for "Wi-Fi only for downloads" (ON by default).
 */
object DownloadNetworkPolicy {

    const val WIFI_ONLY_BLOCK_MESSAGE =
        "Wi-Fi-only downloads is ON — connect to Wi-Fi or turn it off in Settings -> Downloads"

    const val OFFLINE_BLOCK_MESSAGE =
        "No internet connection — connect to download for offline use"

    fun evaluate(
        wifiOnly: Boolean,
        isConnected: Boolean,
        isUnmetered: Boolean
    ): NetworkPolicyDecision = when {
        !isConnected -> NetworkPolicyDecision(allowed = false, blockReason = OFFLINE_BLOCK_MESSAGE)
        wifiOnly && !isUnmetered -> NetworkPolicyDecision(allowed = false, blockReason = WIFI_ONLY_BLOCK_MESSAGE)
        else -> NetworkPolicyDecision(allowed = true, blockReason = null)
    }

    fun checkContextAllowance(context: Context, wifiOnly: Boolean): NetworkPolicyDecision {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return evaluate(wifiOnly = wifiOnly, isConnected = true, isUnmetered = true)
        val network = cm.activeNetwork
            ?: return evaluate(wifiOnly = wifiOnly, isConnected = false, isUnmetered = false)
        val caps = cm.getNetworkCapabilities(network)
            ?: return evaluate(wifiOnly = wifiOnly, isConnected = false, isUnmetered = false)

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            !cm.isActiveNetworkMetered

        return evaluate(
            wifiOnly = wifiOnly,
            isConnected = hasInternet,
            isUnmetered = isUnmetered
        )
    }
}
