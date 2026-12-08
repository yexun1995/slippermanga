package com.example.data.remote

import android.annotation.SuppressLint
import android.util.Base64
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object NetworkHttpClient {
    private const val USER_AGENT = "SlipperManga/1.0 (Android)"

    val client: OkHttpClient by lazy {
        baseBuilder().build()
    }

    val trustAllLanClient: OkHttpClient by lazy {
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
        baseBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .build()
    }

    fun clientFor(url: String, trustSelfSigned: Boolean = true): OkHttpClient {
        val base = if (trustSelfSigned && (url.startsWith("https://", ignoreCase = true) || LanNetworkHelper.isLikelyLanUrl(url))) {
            trustAllLanClient
        } else {
            client
        }
        return base
    }

    fun clientWithBasicAuth(
        url: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean = true
    ): OkHttpClient {
        val base = clientFor(url, trustSelfSigned)
        if (username.isBlank() && password.isBlank()) return base
        val credential = Credentials.basic(username, password, Charsets.UTF_8)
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

    private fun responseCount(response: Response): Int {
        var res: Response? = response
        var count = 1
        while (res?.priorResponse != null) {
            count++
            res = res.priorResponse
        }
        return count
    }

    private fun baseBuilder(): OkHttpClient.Builder {
        return OkHttpClient.Builder()
            .socketFactory(LanNetworkHelper.lanAwareSocketFactory)
            .dns(LanNetworkHelper.lanAwareDns)
            .connectTimeout(12, TimeUnit.SECONDS)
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
