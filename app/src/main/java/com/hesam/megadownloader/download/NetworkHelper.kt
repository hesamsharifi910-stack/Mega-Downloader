package com.hesam.megadownloader.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.hesam.megadownloader.data.model.NetworkPolicy

enum class NetworkCheckResult {
    OK,
    NO_INTERNET,
    WIFI_REQUIRED
}

object NetworkHelper {
    fun checkDownloadNetwork(context: Context, policy: NetworkPolicy): NetworkCheckResult {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: return NetworkCheckResult.NO_INTERNET
        val network = cm.activeNetwork ?: return NetworkCheckResult.NO_INTERNET
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkCheckResult.NO_INTERNET

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!hasInternet) return NetworkCheckResult.NO_INTERNET

        if (policy == NetworkPolicy.WIFI_ONLY) {
            val isWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (!isWifiOrEthernet) return NetworkCheckResult.WIFI_REQUIRED
        }
        return NetworkCheckResult.OK
    }
}
