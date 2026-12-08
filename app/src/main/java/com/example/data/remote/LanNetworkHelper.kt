package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import okhttp3.Dns
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import javax.net.SocketFactory

/**
 * Resolves and binds LAN / private-network sockets explicitly to the active Wi-Fi or Ethernet
 * network so OEM multi-network features (e.g., Xiaomi WLAN Assistant / Samsung Smart Network Switch)
 * do not misroute LAN NAS/WebDAV/SMB traffic over cellular 4G/5G interfaces.
 */
object LanNetworkHelper {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun findLanNetwork(): Network? {
        val ctx = appContext ?: return null
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null

        @Suppress("DEPRECATION")
        val allNetworks = cm.allNetworks
        var wifiFallback: Network? = null
        for (network in allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            val isWifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (isWifiOrEth) {
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    return network
                }
                if (wifiFallback == null) wifiFallback = network
            }
        }
        return wifiFallback
    }

    fun isLikelyLanHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h.isBlank()) return false
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h.endsWith(".local") || h.endsWith(".lan")) {
            return true
        }
        if (!h.contains('.')) {
            // Single-label NetBIOS/router hostname like "nas", "synology", "miwifi"
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4) {
            val a = parts[0].toIntOrNull()
            val b = parts[1].toIntOrNull()
            if (a != null && b != null) {
                return a == 10 ||
                    (a == 192 && b == 168) ||
                    (a == 172 && b in 16..31) ||
                    (a == 100 && b in 64..127) || // Tailscale / CGNAT
                    (a == 169 && b == 254)
            }
        }
        return false
    }

    fun isLikelyLanUrl(url: String): Boolean {
        val host = runCatching { URI(normalizeHttpUrl(url)).host }.getOrNull().orEmpty()
        return isLikelyLanHost(host)
    }

    fun normalizeHttpUrl(rawUrl: String, defaultScheme: String = "http"): String {
        var trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        when {
            trimmed.startsWith("dav://", ignoreCase = true) ->
                trimmed = "http://" + trimmed.substring(6)
            trimmed.startsWith("davs://", ignoreCase = true) ->
                trimmed = "https://" + trimmed.substring(7)
            trimmed.startsWith("webdav://", ignoreCase = true) ->
                trimmed = "http://" + trimmed.substring(9)
            trimmed.startsWith("webdavs://", ignoreCase = true) ->
                trimmed = "https://" + trimmed.substring(10)
            !trimmed.contains("://") ->
                trimmed = "$defaultScheme://$trimmed"
        }
        return trimmed
    }

    val lanAwareDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val isLan = isLikelyLanHost(hostname)
            val net = if (isLan) findLanNetwork() else null
            val resolved = if (net != null) {
                runCatching { net.getAllByName(hostname).toList() }.getOrNull()
            } else {
                null
            } ?: Dns.SYSTEM.lookup(hostname)

            return if (isLan) {
                // Prefer IPv4 addresses first on LAN to avoid 15s IPv6 ULA timeout hangs
                resolved.sortedBy { if (it is Inet4Address) 0 else 1 }
            } else {
                resolved
            }
        }
    }

    val lanAwareSocketFactory: SocketFactory = object : SocketFactory() {
        private val defaultFactory = getDefault()

        private fun createBoundOrDefault(): Socket {
            val net = findLanNetwork()
            if (net != null) {
                runCatching {
                    val s = net.socketFactory.createSocket()
                    return s
                }
            }
            return defaultFactory.createSocket()
        }

        override fun createSocket(): Socket = createBoundOrDefault()

        override fun createSocket(host: String, port: Int): Socket {
            val s = if (isLikelyLanHost(host)) createBoundOrDefault() else defaultFactory.createSocket()
            val net = if (isLikelyLanHost(host)) findLanNetwork() else null
            val addr = if (net != null) {
                runCatching { net.getAllByName(host).firstOrNull() }.getOrNull()
            } else null
            if (addr != null) {
                s.connect(java.net.InetSocketAddress(addr, port), 12_000)
            } else {
                s.connect(java.net.InetSocketAddress(host, port), 12_000)
            }
            return s
        }

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket {
            val s = if (isLikelyLanHost(host)) createBoundOrDefault() else defaultFactory.createSocket()
            s.bind(java.net.InetSocketAddress(localHost, localPort))
            s.connect(java.net.InetSocketAddress(host, port), 12_000)
            return s
        }

        override fun createSocket(host: InetAddress, port: Int): Socket {
            val isLan = isLikelyLanHost(host.hostAddress.orEmpty())
            val s = if (isLan) createBoundOrDefault() else defaultFactory.createSocket()
            s.connect(java.net.InetSocketAddress(host, port), 12_000)
            return s
        }

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket {
            val isLan = isLikelyLanHost(address.hostAddress.orEmpty())
            val s = if (isLan) createBoundOrDefault() else defaultFactory.createSocket()
            s.bind(java.net.InetSocketAddress(localAddress, localPort))
            s.connect(java.net.InetSocketAddress(address, port), 12_000)
            return s
        }
    }

    /**
     * Dedicated SocketFactory strictly bound to Wi-Fi/Ethernet when available, used by SMB/FTP.
     */
    fun createSmbOrFtpSocketFactory(host: String): SocketFactory {
        if (!isLikelyLanHost(host)) return SocketFactory.getDefault()
        return findLanNetwork()?.socketFactory ?: SocketFactory.getDefault()
    }
}
