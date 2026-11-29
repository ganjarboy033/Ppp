package com.mori.downloader.data.network

import com.mori.downloader.data.local.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val list = store.getOrPut(url.host) { mutableListOf() }
        synchronized(list) {
            cookies.forEach { newCookie ->
                list.removeAll { it.name == newCookie.name && it.domain == newCookie.domain && it.path == newCookie.path }
                if (newCookie.expiresAt > System.currentTimeMillis()) {
                    list.add(newCookie)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        store.forEach { (_, list) ->
            synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                list.filterTo(result) { it.matches(url) }
            }
        }
        return result
    }

    fun clearHost(host: String) {
        store.remove(host)
    }

    fun clearAll() {
        store.clear()
    }
}

class HttpClientProvider(private val settingsRepository: SettingsRepository) {
    val cookieJar = InMemoryCookieJar()

    private val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun getClient(
        followRedirects: Boolean = true,
        customTimeoutSec: Int? = null,
    ): OkHttpClient {
        val settings = settingsRepository.currentSettings()
        val timeout = (customTimeoutSec ?: settings.requestTimeoutSec).coerceIn(10, 180).toLong()
        val builder = baseClient.newBuilder()
            .followRedirects(followRedirects)
            .followSslRedirects(followRedirects)
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(timeout, TimeUnit.SECONDS)

        if (settings.forceIpv4) {
            builder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val all = Dns.SYSTEM.lookup(hostname)
                    val v4 = all.filterIsInstance<Inet4Address>()
                    return v4.ifEmpty { all }
                }
            })
        }
        return builder.build()
    }

    suspend fun resolveUserAgent(): String {
        return when (settingsRepository.currentSettings().userAgentPreset) {
            "chrome" -> "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            "desktop" -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            "safari" -> "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"
            else -> DEFAULT_USER_AGENT
        }
    }

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        followRedirects: Boolean = true,
    ): HttpResult = withContext(Dispatchers.IO) {
        val ua = resolveUserAgent()
        val client = getClient(followRedirects = followRedirects)
        val reqBuilder = Request.Builder().url(url).get()
        if (!headers.containsKey("User-Agent")) {
            reqBuilder.header("User-Agent", ua)
        }
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            HttpResult(
                code = resp.code,
                body = resp.body?.string().orEmpty(),
                finalUrl = resp.request.url.toString(),
                locationHeader = resp.header("Location"),
                headers = resp.headers,
            )
        }
    }

    suspend fun postForm(
        url: String,
        params: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): HttpResult = withContext(Dispatchers.IO) {
        val ua = resolveUserAgent()
        val client = getClient()
        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
        }.build()
        val reqBuilder = Request.Builder().url(url).post(form)
        if (!headers.containsKey("User-Agent")) {
            reqBuilder.header("User-Agent", ua)
        }
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            HttpResult(
                code = resp.code,
                body = resp.body?.string().orEmpty(),
                finalUrl = resp.request.url.toString(),
                locationHeader = resp.header("Location"),
                headers = resp.headers,
            )
        }
    }

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResult = withContext(Dispatchers.IO) {
        val ua = resolveUserAgent()
        val client = getClient()
        val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
        val reqBuilder = Request.Builder().url(url).post(body)
        if (!headers.containsKey("User-Agent")) {
            reqBuilder.header("User-Agent", ua)
        }
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            HttpResult(
                code = resp.code,
                body = resp.body?.string().orEmpty(),
                finalUrl = resp.request.url.toString(),
                locationHeader = resp.header("Location"),
                headers = resp.headers,
            )
        }
    }

    suspend fun resolveRedirectUrl(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val ua = resolveUserAgent()
                val client = getClient(followRedirects = true)
                val reqBuilder = Request.Builder().url(url).get()
                if (!headers.containsKey("User-Agent")) reqBuilder.header("User-Agent", ua)
                headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    resp.request.url.toString()
                }
            }.getOrDefault(url)
        }

    suspend fun executeRaw(request: Request, followRedirects: Boolean = true): Response =
        withContext(Dispatchers.IO) {
            getClient(followRedirects = followRedirects).newCall(request).execute()
        }

    suspend fun measureGithubLatencyMs(): Long = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val res = getString("https://api.github.com/zen", mapOf("User-Agent" to "Alisa-App"))
        if (res.code !in 200..399) error("HTTP ${res.code}")
        System.currentTimeMillis() - start
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

data class HttpResult(
    val code: Int,
    val body: String,
    val finalUrl: String,
    val locationHeader: String?,
    val headers: Headers,
) {
    val isSuccessful: Boolean get() = code in 200..299
}
