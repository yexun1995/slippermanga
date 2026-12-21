package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import okhttp3.Dns
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.net.URI
import java.nio.channels.SocketChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory

enum class LanRouteChoice {
    LAN_DIRECT,
    SYSTEM_DEFAULT
}

/**
 * Smart LAN/VPN network helper:
 * - Never force-binds public hosts, loopback, Tailscale/CGNAT (100.64.0.0/10, *.ts.net),
 *   or Fake-IP (198.18.0.0/15) addresses to the physical Wi-Fi interface.
 * - For private LAN hosts (RFC1918, .local, .lan, single-label names):
 *   - Uses Wi-Fi/Ethernet directly when reachable so LAN transfer speed stays maxed out
 *     and OEM dual-network switching cannot misroute local traffic to cellular.
 *   - When a VPN blocks LAN bypass (EPERM / unreachable) or routes a remote private subnet
 *     through WireGuard/Tailscale/ZeroTier, automatically falls back to the system default
 *     (VPN) route with a short initial probe timeout (2.2s) and caches the winning route
 *     per host:port so subsequent requests have zero extra latency.
 *   - Automatically clears the route cache whenever VPN/Wi-Fi network state changes.
 */
object LanNetworkHelper {
    const val UNCONFIRMED_LAN_PROBE_TIMEOUT_MS = 2_200

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var callbacksRegistered = false

    @Volatile
    private var lastNetworkSignature: String = ""

    private val networkGeneration = AtomicInteger(0)
    private val routeCache = ConcurrentHashMap<String, LanRouteChoice>()

    private val vpnCallback = createNetworkCallback()
    private val wifiCallback = createNetworkCallback()
    private val ethernetCallback = createNetworkCallback()

    private fun createNetworkCallback() = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkEnvironmentChanged()
        }

        override fun onLost(network: Network) {
            onNetworkEnvironmentChanged()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            onNetworkEnvironmentChanged()
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        registerNetworkCallbacksIfNeeded()
    }

    @Synchronized
    private fun registerNetworkCallbacksIfNeeded() {
        if (callbacksRegistered) return
        val ctx = appContext ?: return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        callbacksRegistered = true
        runCatching {
            val vpnRequest = NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .build()
            cm.registerNetworkCallback(vpnRequest, vpnCallback)
        }
        runCatching {
            val wifiRequest = NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(wifiRequest, wifiCallback)
        }
        runCatching {
            val ethRequest = NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            cm.registerNetworkCallback(ethRequest, ethernetCallback)
        }
    }

    private fun onNetworkEnvironmentChanged() {
        routeCache.clear()
        networkGeneration.incrementAndGet()
    }

    fun currentNetworkGeneration(): Int {
        syncNetworkSignature()
        return networkGeneration.get()
    }

    fun hasActiveVpn(): Boolean {
        val ctx = appContext ?: return false
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return runCatching {
            val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
                return@runCatching true
            }
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrDefault(false)
    }

    fun findLanNetwork(): Network? {
        val ctx = appContext ?: return null
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null

        return runCatching {
            @Suppress("DEPRECATION")
            val allNetworks = cm.allNetworks
            var wifiFallback: Network? = null
            for (network in allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val isWifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                if (isWifiOrEth) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        return@runCatching network
                    }
                    if (wifiFallback == null) wifiFallback = network
                }
            }
            wifiFallback
        }.getOrNull()
    }

    private fun syncNetworkSignature() {
        val ctx = appContext ?: return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val sig = runCatching {
            val lanId = findLanNetwork()?.toString().orEmpty()
            val vpn = if (hasActiveVpn()) "vpn1" else "vpn0"
            val activeId = cm.activeNetwork?.toString().orEmpty()
            "$lanId|$vpn|$activeId"
        }.getOrDefault("")
        if (sig.isNotEmpty() && sig != lastNetworkSignature) {
            lastNetworkSignature = sig
            routeCache.clear()
            networkGeneration.incrementAndGet()
        }
    }

    fun currentLanNetworkIdentity(): String {
        syncNetworkSignature()
        return findLanNetwork()?.toString().orEmpty()
    }

    internal fun cleanHost(rawHost: String): String =
        rawHost.trim().lowercase().removePrefix("[").removeSuffix("]")

    fun isLoopbackHost(rawHost: String): Boolean {
        val h = cleanHost(rawHost)
        if (h == "localhost" || h == "::1" || h == "0:0:0:0:0:0:0:1") return true
        val parts = h.split('.')
        return parts.size == 4 && parts[0] == "127" && parts.all { it.toIntOrNull() in 0..255 }
    }

    /**
     * Identifies VPN overlay / proxy virtual address ranges that MUST go through the system
     * default/VPN route rather than bypassing via the physical Wi-Fi socket.
     */
    fun isVpnOverlayHost(rawHost: String): Boolean {
        val h = cleanHost(rawHost)
        if (h.isBlank()) return false
        if (h.endsWith(".ts.net") || h.endsWith(".tailscale.net") || h.startsWith("fd7a:115c:a1e0:")) {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4) {
            val a = parts[0].toIntOrNull()
            val b = parts[1].toIntOrNull()
            val c = parts[2].toIntOrNull()
            val d = parts[3].toIntOrNull()
            if (a != null && b != null && c != null && d != null &&
                a in 0..255 && b in 0..255 && c in 0..255 && d in 0..255
            ) {
                // Tailscale / CGNAT (100.64.0.0/10) and benchmark/Fake-IP range (198.18.0.0/15)
                return (a == 100 && b in 64..127) || (a == 198 && (b == 18 || b == 19))
            }
        }
        return false
    }

    /**
     * True for addresses/names that belong to a physical local network and can benefit from
     * direct Wi-Fi/Ethernet binding (with automatic VPN fallback if unreachable).
     */
    fun isDirectLanBindCandidate(rawHost: String): Boolean {
        val h = cleanHost(rawHost)
        if (h.isBlank() || isLoopbackHost(h) || isVpnOverlayHost(h)) return false
        if (h.endsWith(".local") || h.endsWith(".lan")) return true
        if (h.startsWith("fe80:")) return true
        if (!h.contains('.') && !h.contains(':')) {
            // Single-label NetBIOS/router hostname like "nas", "synology", "miwifi"
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4) {
            val a = parts[0].toIntOrNull()
            val b = parts[1].toIntOrNull()
            val c = parts[2].toIntOrNull()
            val d = parts[3].toIntOrNull()
            if (a != null && b != null && c != null && d != null &&
                a in 0..255 && b in 0..255 && c in 0..255 && d in 0..255
            ) {
                return a == 10 ||
                    (a == 192 && b == 168) ||
                    (a == 172 && b in 16..31) ||
                    (a == 169 && b == 254)
            }
        }
        return false
    }

    /**
     * True for local, private, loopback, or VPN-overlay hosts (used for trusting self-signed
     * HTTPS certificates on home NAS / Tailscale servers).
     */
    fun isLikelyLanHost(host: String): Boolean =
        isDirectLanBindCandidate(host) || isLoopbackHost(host) || isVpnOverlayHost(host)

    fun isLikelyLanUrl(url: String): Boolean {
        val host = runCatching { URI(normalizeHttpUrl(url)).host }.getOrNull().orEmpty()
        return isLikelyLanHost(host)
    }

    fun isIpLiteral(rawHost: String): Boolean {
        val h = cleanHost(rawHost)
        if (h.isBlank()) return false
        if (h.contains(':')) return true // IPv6 literal
        val parts = h.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }

    fun endpointKey(host: String, port: Int): String = "${cleanHost(host)}:$port"

    fun getCachedRoute(host: String, port: Int): LanRouteChoice? {
        syncNetworkSignature()
        return routeCache[endpointKey(host, port)]
    }

    fun recordRouteSuccess(host: String, port: Int, choice: LanRouteChoice) {
        if (!isDirectLanBindCandidate(host)) return
        syncNetworkSignature()
        routeCache[endpointKey(host, port)] = choice
    }

    fun clearRouteCacheForTesting() {
        routeCache.clear()
    }

    /**
     * Pure route ordering policy (unit-tested on JVM).
     */
    internal fun computeRouteOrder(
        host: String,
        isVpnActive: Boolean,
        hasLanNetwork: Boolean,
        cachedChoice: LanRouteChoice?
    ): List<LanRouteChoice> {
        if (!hasLanNetwork || !isDirectLanBindCandidate(host)) {
            return listOf(LanRouteChoice.SYSTEM_DEFAULT)
        }
        if (!isVpnActive) {
            return listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT)
        }
        return when (cachedChoice) {
            LanRouteChoice.SYSTEM_DEFAULT -> listOf(LanRouteChoice.SYSTEM_DEFAULT, LanRouteChoice.LAN_DIRECT)
            LanRouteChoice.LAN_DIRECT -> listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT)
            null -> listOf(LanRouteChoice.LAN_DIRECT, LanRouteChoice.SYSTEM_DEFAULT)
        }
    }

    fun planRouteAttempts(host: String, port: Int): List<LanRouteChoice> {
        syncNetworkSignature()
        val hasLan = findLanNetwork() != null
        val vpnActive = hasActiveVpn()
        val cached = routeCache[endpointKey(host, port)]
        return computeRouteOrder(host, vpnActive, hasLan, cached)
    }

    fun shouldUseShortProbeTimeout(
        host: String,
        port: Int,
        attempt: LanRouteChoice,
        totalAttempts: Int
    ): Boolean {
        if (attempt != LanRouteChoice.LAN_DIRECT || totalAttempts <= 1) return false
        return hasActiveVpn() && getCachedRoute(host, port) == null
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

    /**
     * DNS strictly preferring the physical Wi-Fi/Ethernet resolver for direct LAN hostnames
     * (so Fake-IP VPN DNS cannot hijack .local / NetBIOS names), skipping DNS entirely for IP literals,
     * and preferring IPv4 over IPv6 ULA to avoid long IPv6 timeout stalls.
     */
    val lanOnlyDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val cleaned = cleanHost(hostname)
            if (isIpLiteral(cleaned)) {
                return listOf(InetAddress.getByName(cleaned))
            }
            val net = findLanNetwork()
            val resolved = if (net != null && isDirectLanBindCandidate(cleaned)) {
                runCatching { net.getAllByName(hostname).toList() }.getOrNull()?.takeIf { it.isNotEmpty() }
            } else {
                null
            } ?: Dns.SYSTEM.lookup(hostname)

            return if (isDirectLanBindCandidate(cleaned)) {
                resolved.sortedBy { if (it is Inet4Address) 0 else 1 }
            } else {
                resolved
            }
        }
    }

    val lanAwareDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val cleaned = cleanHost(hostname)
            if (isIpLiteral(cleaned)) {
                return listOf(InetAddress.getByName(cleaned))
            }
            return if (isDirectLanBindCandidate(cleaned)) {
                lanOnlyDns.lookup(hostname)
            } else {
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    val lanAwareSocketFactory: SocketFactory = FallbackLanSocketFactory()

    /**
     * Dedicated fallback-capable SocketFactory used by SMB (`smbj`) and FTP (`commons-net`).
     * Uses direct Wi-Fi/Ethernet binding when reachable for maximum LAN speed, and seamlessly
     * falls back to the system/VPN route whenever VPN blocks LAN bypass or hosts a remote subnet.
     */
    fun createSmbOrFtpSocketFactory(host: String): SocketFactory {
        if (!isDirectLanBindCandidate(host)) {
            return SocketFactory.getDefault()
        }
        return FallbackLanSocketFactory()
    }

    private fun resolveAddressForRoute(
        host: String,
        choice: LanRouteChoice,
        lanNet: Network?
    ): InetAddress? {
        val cleaned = cleanHost(host)
        if (isIpLiteral(cleaned)) {
            return runCatching { InetAddress.getByName(cleaned) }.getOrNull()
        }
        if (choice == LanRouteChoice.LAN_DIRECT && lanNet != null) {
            runCatching { lanNet.getAllByName(host) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.sortedBy { if (it is Inet4Address) 0 else 1 }
                ?.firstOrNull()
                ?.let { return it }
        }
        return runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?.sortedBy { if (isDirectLanBindCandidate(cleaned) && it is Inet4Address) 0 else 1 }
            ?.firstOrNull()
    }

    private class FallbackLanSocketFactory : SocketFactory() {
        private val defaultFactory = getDefault()

        private fun createRawSocketFor(choice: LanRouteChoice, lanNet: Network?): Socket {
            return if (choice == LanRouteChoice.LAN_DIRECT && lanNet != null) {
                runCatching { lanNet.socketFactory.createSocket() }
                    .getOrElse { defaultFactory.createSocket() }
            } else {
                defaultFactory.createSocket()
            }
        }

        private fun connectWithFallback(
            host: String,
            port: Int,
            localBind: InetSocketAddress?,
            requestedTimeoutMs: Int
        ): Socket {
            val lanNet = findLanNetwork()
            val attempts = planRouteAttempts(host, port)
            var lastError: IOException? = null
            val baseTimeout = if (requestedTimeoutMs > 0) requestedTimeoutMs else 12_000

            for ((idx, choice) in attempts.withIndex()) {
                val timeoutMs = if (idx == 0 && shouldUseShortProbeTimeout(host, port, choice, attempts.size)) {
                    minOf(baseTimeout, UNCONFIRMED_LAN_PROBE_TIMEOUT_MS)
                } else {
                    baseTimeout
                }
                val socket = createRawSocketFor(choice, lanNet)
                try {
                    if (localBind != null) {
                        socket.bind(localBind)
                    }
                    val addr = resolveAddressForRoute(host, choice, lanNet)
                    if (addr != null) {
                        socket.connect(InetSocketAddress(addr, port), timeoutMs)
                    } else {
                        socket.connect(InetSocketAddress(host, port), timeoutMs)
                    }
                    recordRouteSuccess(host, port, choice)
                    return socket
                } catch (e: IOException) {
                    lastError = e
                    runCatching { socket.close() }
                }
            }
            throw lastError ?: IOException("无法连接 $host:$port")
        }

        override fun createSocket(): Socket = DeferredRouteSocket(defaultFactory)

        override fun createSocket(host: String, port: Int): Socket =
            connectWithFallback(host, port, localBind = null, requestedTimeoutMs = 12_000)

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            connectWithFallback(host, port, InetSocketAddress(localHost, localPort), requestedTimeoutMs = 12_000)

        override fun createSocket(host: InetAddress, port: Int): Socket =
            connectWithFallback(host.hostAddress.orEmpty(), port, localBind = null, requestedTimeoutMs = 12_000)

        override fun createSocket(
            address: InetAddress,
            port: Int,
            localAddress: InetAddress,
            localPort: Int
        ): Socket = connectWithFallback(
            address.hostAddress.orEmpty(),
            port,
            InetSocketAddress(localAddress, localPort),
            requestedTimeoutMs = 12_000
        )
    }

    /**
     * Lightweight deferred-binding Socket used by plain-TCP clients (smbj / FTPClient) that call
     * no-arg `socketFactory.createSocket()` before `.connect(endpoint, timeout)`. Once connected,
     * all I/O delegates directly to the real underlying Socket with zero buffering overhead.
     */
    private class DeferredRouteSocket(
        private val defaultFactory: SocketFactory
    ) : Socket() {
        @Volatile
        private var delegate: Socket? = null
        private var pendingBind: SocketAddress? = null
        private var closedFlag = false
        private var pendingSoTimeout: Int? = null
        private var pendingTcpNoDelay: Boolean? = null
        private var pendingKeepAlive: Boolean? = null
        private var pendingReuseAddress: Boolean? = null
        private var pendingReceiveBufferSize: Int? = null
        private var pendingSendBufferSize: Int? = null
        private var pendingOobInline: Boolean? = null
        private var pendingTrafficClass: Int? = null
        private var pendingSoLinger: Pair<Boolean, Int>? = null

        private fun requireConnectedDelegate(): Socket =
            delegate ?: throw SocketException("Socket is not connected")

        private fun applyPendingOptions(s: Socket) {
            pendingSoTimeout?.let { runCatching { s.soTimeout = it } }
            pendingTcpNoDelay?.let { runCatching { s.tcpNoDelay = it } }
            pendingKeepAlive?.let { runCatching { s.keepAlive = it } }
            pendingReuseAddress?.let { runCatching { s.reuseAddress = it } }
            pendingReceiveBufferSize?.let { runCatching { s.receiveBufferSize = it } }
            pendingSendBufferSize?.let { runCatching { s.sendBufferSize = it } }
            pendingOobInline?.let { runCatching { s.oobInline = it } }
            pendingTrafficClass?.let { runCatching { s.trafficClass = it } }
            pendingSoLinger?.let { (on, linger) -> runCatching { s.setSoLinger(on, linger) } }
        }

        override fun bind(bindpoint: SocketAddress?) {
            val active = delegate
            if (active != null) {
                active.bind(bindpoint)
            } else {
                pendingBind = bindpoint
            }
        }

        override fun connect(endpoint: SocketAddress) {
            connect(endpoint, 0)
        }

        override fun connect(endpoint: SocketAddress, timeout: Int) {
            if (closedFlag) throw SocketException("Socket is closed")
            val inetEndpoint = endpoint as? InetSocketAddress
                ?: throw IOException("Unsupported socket endpoint: $endpoint")
            val hostKey = inetEndpoint.hostString?.takeIf { it.isNotBlank() }
                ?: inetEndpoint.address?.hostAddress.orEmpty()
            val port = inetEndpoint.port
            val lanNet = findLanNetwork()
            val attempts = planRouteAttempts(hostKey, port)
            val baseTimeout = if (timeout > 0) timeout else 12_000
            var lastError: IOException? = null

            for ((idx, choice) in attempts.withIndex()) {
                if (closedFlag) throw SocketException("Socket is closed")
                val attemptTimeout = if (idx == 0 && shouldUseShortProbeTimeout(hostKey, port, choice, attempts.size)) {
                    minOf(baseTimeout, UNCONFIRMED_LAN_PROBE_TIMEOUT_MS)
                } else {
                    baseTimeout
                }
                val candidate = if (choice == LanRouteChoice.LAN_DIRECT && lanNet != null) {
                    runCatching { lanNet.socketFactory.createSocket() }
                        .getOrElse { defaultFactory.createSocket() }
                } else {
                    defaultFactory.createSocket()
                }
                try {
                    applyPendingOptions(candidate)
                    pendingBind?.let { candidate.bind(it) }
                    val targetEndpoint = if (inetEndpoint.isUnresolved) {
                        val addr = resolveAddressForRoute(hostKey, choice, lanNet)
                        if (addr != null) InetSocketAddress(addr, port) else inetEndpoint
                    } else if (choice == LanRouteChoice.LAN_DIRECT && lanNet != null && !isIpLiteral(hostKey)) {
                        val addr = resolveAddressForRoute(hostKey, choice, lanNet)
                        if (addr != null) InetSocketAddress(addr, port) else inetEndpoint
                    } else {
                        inetEndpoint
                    }
                    candidate.connect(targetEndpoint, attemptTimeout)
                    recordRouteSuccess(hostKey, port, choice)
                    delegate = candidate
                    return
                } catch (e: IOException) {
                    lastError = e
                    runCatching { candidate.close() }
                }
            }
            throw lastError ?: IOException("无法连接 $hostKey:$port")
        }

        override fun getInputStream(): InputStream = requireConnectedDelegate().getInputStream()
        override fun getOutputStream(): OutputStream = requireConnectedDelegate().getOutputStream()
        override fun getChannel(): SocketChannel? = delegate?.channel
        override fun getInetAddress(): InetAddress? = delegate?.inetAddress
        override fun getLocalAddress(): InetAddress = delegate?.localAddress ?: InetAddress.getLoopbackAddress()
        override fun getPort(): Int = delegate?.port ?: 0
        override fun getLocalPort(): Int = delegate?.localPort ?: -1
        override fun getRemoteSocketAddress(): SocketAddress? = delegate?.remoteSocketAddress
        override fun getLocalSocketAddress(): SocketAddress? = delegate?.localSocketAddress ?: pendingBind
        override fun isConnected(): Boolean = delegate?.isConnected == true
        override fun isBound(): Boolean = delegate?.isBound == true || pendingBind != null
        override fun isClosed(): Boolean = closedFlag || delegate?.isClosed == true
        override fun isInputShutdown(): Boolean = delegate?.isInputShutdown == true
        override fun isOutputShutdown(): Boolean = delegate?.isOutputShutdown == true
        override fun shutdownInput() = requireConnectedDelegate().shutdownInput()
        override fun shutdownOutput() = requireConnectedDelegate().shutdownOutput()
        override fun sendUrgentData(data: Int) = requireConnectedDelegate().sendUrgentData(data)

        override fun setSoTimeout(timeout: Int) {
            pendingSoTimeout = timeout
            delegate?.soTimeout = timeout
        }

        override fun getSoTimeout(): Int = delegate?.soTimeout ?: (pendingSoTimeout ?: 0)

        override fun setTcpNoDelay(on: Boolean) {
            pendingTcpNoDelay = on
            delegate?.tcpNoDelay = on
        }

        override fun getTcpNoDelay(): Boolean = delegate?.tcpNoDelay ?: (pendingTcpNoDelay ?: false)

        override fun setKeepAlive(on: Boolean) {
            pendingKeepAlive = on
            delegate?.keepAlive = on
        }

        override fun getKeepAlive(): Boolean = delegate?.keepAlive ?: (pendingKeepAlive ?: false)

        override fun setReuseAddress(on: Boolean) {
            pendingReuseAddress = on
            delegate?.reuseAddress = on
        }

        override fun getReuseAddress(): Boolean = delegate?.reuseAddress ?: (pendingReuseAddress ?: false)

        override fun setReceiveBufferSize(size: Int) {
            pendingReceiveBufferSize = size
            delegate?.receiveBufferSize = size
        }

        override fun getReceiveBufferSize(): Int = delegate?.receiveBufferSize ?: (pendingReceiveBufferSize ?: 0)

        override fun setSendBufferSize(size: Int) {
            pendingSendBufferSize = size
            delegate?.sendBufferSize = size
        }

        override fun getSendBufferSize(): Int = delegate?.sendBufferSize ?: (pendingSendBufferSize ?: 0)

        override fun setOOBInline(on: Boolean) {
            pendingOobInline = on
            delegate?.oobInline = on
        }

        override fun getOOBInline(): Boolean = delegate?.oobInline ?: (pendingOobInline ?: false)

        override fun setTrafficClass(tc: Int) {
            pendingTrafficClass = tc
            delegate?.trafficClass = tc
        }

        override fun getTrafficClass(): Int = delegate?.trafficClass ?: (pendingTrafficClass ?: 0)

        override fun setSoLinger(on: Boolean, linger: Int) {
            pendingSoLinger = on to linger
            delegate?.setSoLinger(on, linger)
        }

        override fun getSoLinger(): Int = delegate?.soLinger ?: (pendingSoLinger?.let { if (it.first) it.second else -1 } ?: -1)

        override fun close() {
            closedFlag = true
            runCatching { delegate?.close() }
        }
    }
}
