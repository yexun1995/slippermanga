package com.example.data.remote

import android.annotation.SuppressLint
import android.util.Base64
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object NetworkHttpClient {
    private const val USER_AGENT = "SlipperManga/1.0 (Android)"

    private val sharedConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)
    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 12
    }

    private data class TrustAllBundle(
        val sslContext: SSLContext,
        val trustManager: X509TrustManager
    )

    private val trustAllBundle: TrustAllBundle by lazy {
        val trustManager = @SuppressLint("CustomX509TrustManager")
        object : X509TrustManager {
            @SuppressLint("TrustAllX509TrustManager")
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            @SuppressLint("TrustAllX509TrustManager")
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        TrustAllBundle(sslContext, trustManager)
    }

    private val defaultSystemClient: OkHttpClient by lazy {
        buildTransportClient(
            trustAll = false,
            socketFactory = SocketFactory.getDefault(),
            dns = Dns.SYSTEM,
            connectTimeoutMs = 12_000L
        )
    }

    private val defaultTrustAllClient: OkHttpClient by lazy {
        buildTransportClient(
            trustAll = true,
            socketFactory = SocketFactory.getDefault(),
            dns = Dns.SYSTEM,
            connectTimeoutMs = 12_000L
        )
    }

    @Volatile
    private var cachedLanIdentity: String = ""

    @Volatile
    private var cachedLanSystemClient: OkHttpClient? = null

    @Volatile
    private var cachedLanTrustAllClient: OkHttpClient? = null

    @Volatile
    private var cachedLanProbeSystemClient: OkHttpClient? = null

    @Volatile
    private var cachedLanProbeTrustAllClient: OkHttpClient? = null

    private fun getOrCreateLanClient(trustAll: Boolean, probeTimeout: Boolean): OkHttpClient? {
        val net = LanNetworkHelper.findLanNetwork() ?: return null
        val identity = net.toString()
        if (identity != cachedLanIdentity) {
            synchronized(this) {
                if (identity != cachedLanIdentity) {
                    cachedLanIdentity = identity
                    val sf = runCatching { net.socketFactory }.getOrNull() ?: return null
                    val lanStd = buildTransportClient(
                        trustAll = false,
                        socketFactory = sf,
                        dns = LanNetworkHelper.lanOnlyDns,
                        connectTimeoutMs = 12_000L
                    )
                    val lanTrust = buildTransportClient(
                        trustAll = true,
                        socketFactory = sf,
                        dns = LanNetworkHelper.lanOnlyDns,
                        connectTimeoutMs = 12_000L
                    )
                    cachedLanSystemClient = lanStd
                    cachedLanTrustAllClient = lanTrust
                    cachedLanProbeSystemClient = lanStd.newBuilder()
                        .connectTimeout(LanNetworkHelper.UNCONFIRMED_LAN_PROBE_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                        .build()
                    cachedLanProbeTrustAllClient = lanTrust.newBuilder()
                        .connectTimeout(LanNetworkHelper.UNCONFIRMED_LAN_PROBE_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                        .build()
                }
            }
        }
        return when {
            trustAll && probeTimeout -> cachedLanProbeTrustAllClient
            trustAll -> cachedLanTrustAllClient
            probeTimeout -> cachedLanProbeSystemClient
            else -> cachedLanSystemClient
        }
    }

    val client: OkHttpClient by lazy {
        buildRoutingFacade(trustAll = false, basicCredential = null)
    }

    val trustAllLanClient: OkHttpClient by lazy {
        buildRoutingFacade(trustAll = true, basicCredential = null)
    }

    fun clientFor(url: String, trustSelfSigned: Boolean = true): OkHttpClient {
        return if (trustSelfSigned && (url.startsWith("https://", ignoreCase = true) || LanNetworkHelper.isLikelyLanUrl(url))) {
            trustAllLanClient
        } else {
            client
        }
    }

    fun clientWithBasicAuth(
        url: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean = true
    ): OkHttpClient {
        val trustAll = trustSelfSigned && (url.startsWith("https://", ignoreCase = true) || LanNetworkHelper.isLikelyLanUrl(url))
        if (username.isBlank() && password.isBlank()) {
            return if (trustAll) trustAllLanClient else client
        }
        val credential = Credentials.basic(username, password, Charsets.UTF_8)
        return buildRoutingFacade(trustAll = trustAll, basicCredential = credential)
    }

    private fun buildRoutingFacade(trustAll: Boolean, basicCredential: String?): OkHttpClient {
        return OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(LanRouteFallbackInterceptor(trustAll = trustAll, basicCredential = basicCredential))
            .build()
    }

    private fun buildTransportClient(
        trustAll: Boolean,
        socketFactory: SocketFactory,
        dns: Dns,
        connectTimeoutMs: Long
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .socketFactory(socketFactory)
            .dns(dns)
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(req)
            }
        if (trustAll) {
            builder
                .sslSocketFactory(trustAllBundle.sslContext.socketFactory, trustAllBundle.trustManager)
                .hostnameVerifier(HostnameVerifier { _, _ -> true })
        }
        return builder.build()
    }

    private fun attachBasicAuthIfNeeded(base: OkHttpClient, credential: String?): OkHttpClient {
        if (credential.isNullOrBlank()) return base
        return base.newBuilder()
            .authenticator(object : Authenticator {
                override fun authenticate(route: Route?, response: Response): Request? {
                    if (responseCount(response) >= 2) return null
                    if (response.request.header("Authorization") == credential) return null
                    return response.request.newBuilder()
                        .header("Authorization", credential)
                        .build()
                }
            })
            .build()
    }

    /**
     * Dispatches each HTTP call over native unwrapped SocketFactories (preserving full Conscrypt
     * TLS/HTTP2/ALPN compatibility). Private LAN hosts use direct Wi-Fi/Ethernet binding when fast
     * and reachable, and fall back to the system/VPN route automatically when VPN blocks bypass
     * or hosts a remote private subnet. Public, loopback, and Tailscale/Fake-IP hosts always go
     * directly over the system/VPN route.
     */
    private class LanRouteFallbackInterceptor(
        private val trustAll: Boolean,
        private val basicCredential: String?
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val host = request.url.host
            val port = request.url.port
            val defaultBase = if (trustAll) defaultTrustAllClient else defaultSystemClient

            if (!LanNetworkHelper.isDirectLanBindCandidate(host)) {
                val targetClient = attachBasicAuthIfNeeded(defaultBase, basicCredential)
                return targetClient.newCall(request).execute()
            }

            val attempts = LanNetworkHelper.planRouteAttempts(host, port)
            val canRetryBody = request.body == null || !request.body!!.isOneShot()
            var lastError: IOException? = null

            for ((idx, choice) in attempts.withIndex()) {
                if (chain.call().isCanceled()) {
                    throw lastError ?: IOException("Canceled")
                }
                val useProbeTimeout = idx == 0 &&
                    LanNetworkHelper.shouldUseShortProbeTimeout(host, port, choice, attempts.size)
                val baseTransport = when (choice) {
                    LanRouteChoice.LAN_DIRECT -> getOrCreateLanClient(trustAll, useProbeTimeout) ?: defaultBase
                    LanRouteChoice.SYSTEM_DEFAULT -> defaultBase
                }
                val targetClient = attachBasicAuthIfNeeded(baseTransport, basicCredential)
                try {
                    val response = targetClient.newCall(request).execute()
                    LanNetworkHelper.recordRouteSuccess(host, port, choice)
                    return response
                } catch (e: IOException) {
                    lastError = e
                    if (!canRetryBody || chain.call().isCanceled() || idx == attempts.lastIndex) {
                        throw e
                    }
                }
            }
            throw lastError ?: IOException("无法连接 $host:$port")
        }
    }

    private fun responseCount(response: Response): Int {
        var res: Response? = response
        var count = 1
        while (res?.priorResponse != null) {
            count++
            res = res.priorResponse
        }
        return count
    }

    fun basicAuthHeader(username: String, password: String): String? {
        if (username.isBlank() && password.isBlank()) return null
        return Credentials.basic(username, password, Charsets.UTF_8)
    }

    fun lanraragiBearerHeader(apiKey: String): String? {
        if (apiKey.isBlank()) return null
        val encoded = Base64.encodeToString(apiKey.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "Bearer $encoded"
    }

    fun Request.Builder.withOptionalBasicAuth(username: String, password: String): Request.Builder {
        basicAuthHeader(username, password)?.let { header("Authorization", it) }
        return this
    }

    fun Request.Builder.withOptionalLanraragiAuth(apiKey: String): Request.Builder {
        lanraragiBearerHeader(apiKey)?.let { header("Authorization", it) }
        return this
    }

    fun buildDigestAuthHeader(
        method: String,
        fullUrl: String,
        username: String,
        password: String,
        challengeHeader: String
    ): String {
        fun param(key: String): String {
            val regex = Regex("""$key=(?:"([^"]*)"|([^,\s]+))""", RegexOption.IGNORE_CASE)
            val m = regex.find(challengeHeader) ?: return ""
            return m.groupValues[1].ifEmpty { m.groupValues[2] }
        }
        fun md5(input: String): String = java.security.MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val realm = param("realm")
        val nonce = param("nonce")
        val qop = param("qop")
        val opaque = param("opaque")
        val uriPath = runCatching {
            val u = java.net.URI(fullUrl)
            (u.rawPath ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
        }.getOrDefault("/")
        val ha1 = md5("$username:$realm:$password")
        val ha2 = md5("$method:$uriPath")
        val nc = "00000001"
        val cnonce = md5(System.nanoTime().toString()).take(16)
        val responseDigest = if (qop.contains("auth", ignoreCase = true)) {
            md5("$ha1:$nonce:$nc:$cnonce:auth:$ha2")
        } else {
            md5("$ha1:$nonce:$ha2")
        }
        return buildString {
            append("""Digest username="$username", realm="$realm", nonce="$nonce", uri="$uriPath", response="$responseDigest"""")
            if (qop.contains("auth", ignoreCase = true)) {
                append(""", qop=auth, nc=$nc, cnonce="$cnonce"""")
            }
            if (opaque.isNotBlank()) {
                append(""", opaque="$opaque"""")
            }
        }
    }
}
