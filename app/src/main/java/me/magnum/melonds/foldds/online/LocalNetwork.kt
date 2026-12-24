package me.magnum.melonds.foldds.online

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject

class LocalNetwork @Inject constructor(@param:ApplicationContext private val context: Context) {

    data class Address(val address: Int, val netmask: Int)

    /** Returns the address that other devices around the phone know it by, or null if it's not connected to any */
    fun findAddress(): Address? {
        val connectivityManager = context.getSystemService<ConnectivityManager>()
        @Suppress("DEPRECATION")
        val networks = connectivityManager?.allNetworks.orEmpty().mapNotNull { network ->
            val properties = connectivityManager?.getLinkProperties(network) ?: return@mapNotNull null
            properties to connectivityManager.getNetworkCapabilities(network)
        }

        // Someone who turned on the hotspot did it for the other console. Android doesn't list it as a network
        val networkInterfaces = networks.flatMap { (properties, _) -> listOfNotNull(properties.interfaceName) }
        val hotspot = NetworkInterface.getNetworkInterfaces()?.asSequence().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && it.name !in networkInterfaces }
            .filter { network -> NOT_HOTSPOTS.none { network.name.startsWith(it) } }
            .flatMap { it.interfaceAddresses }
            .firstNotNullOfOrNull { toAddress(it.address as? Inet4Address, it.networkPrefixLength.toInt()) }
        if (hotspot != null) return hotspot

        return networks
            .filter { (_, capabilities) -> LOCAL_TRANSPORTS.any { capabilities?.hasTransport(it) == true } && capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == false }
            .flatMap { (properties, _) -> properties.linkAddresses }
            .firstNotNullOfOrNull { toAddress(it.address as? Inet4Address, it.prefixLength) }
    }

    private fun toAddress(address: Inet4Address?, prefixLength: Int): Address? {
        if (address == null || !address.isSiteLocalAddress || prefixLength !in 1..30) return null
        return Address(Ipv4.toInt(address), Ipv4.netmask(prefixLength))
    }

    /** Since Android 17, apps need the user's permission to reach other devices in the same network */
    fun isAccessAllowed(): Boolean {
        return Build.VERSION.SDK_INT < FIRST_VERSION_WITH_PERMISSION || ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val FIRST_VERSION_WITH_PERMISSION = 37

        @SuppressLint("InlinedApi")
        const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

        private val LOCAL_TRANSPORTS = listOf(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET)
        /** Mobile data, connections to a computer and direct connections to another phone or a television */
        private val NOT_HOTSPOTS = listOf("rmnet", "ccmni", "v4-", "clat", "tun", "ppp", "rndis", "usb", "ncm", "bt-pan", "p2p", "dummy")
    }
}
