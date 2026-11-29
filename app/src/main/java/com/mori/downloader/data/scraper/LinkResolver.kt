package com.mori.downloader.data.scraper

import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MultipartBody
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.net.URLEncoder

class LinkResolver(private val http: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    fun needsAsyncResolving(url: String): Boolean {
        val lower = url.lowercase()
        val hasDirectExt = Regex("""\.(mp4|mp3|m4a|zip|pdf|jpg|jpeg|png|webp)(\?|$)""").containsMatchIn(lower)
        if (hasDirectExt) return false
        return lower.startsWith("youtube_resolve:") ||
            lower.startsWith("ytmp3gg_resolve:") ||
            lower.startsWith("soundloaders_resolve:") ||
            lower.startsWith("spotidown_resolve:") ||
            lower.startsWith("applemusic_resolve:") ||
            (lower.contains("token=") && lower.contains("snapsave"))
    }

    suspend fun resolveDownloadUrl(
        url: String,
        onStatus: (String) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): String {
        return when {
            url.startsWith("applemusic_resolve:") -> resolveAppleMusic(url, onStatus, isCancelled)
            url.startsWith("spotidown_resolve:") -> resolveSpotiDown(url, onStatus, isCancelled)
            url.startsWith("soundloaders_resolve:") -> resolveSoundLoaders(url, onStatus, isCancelled)
            url.startsWith("youtube_resolve:") || url.startsWith("ytmp3gg_resolve:") ->
                resolveYouTube(url, onStatus, isCancelled)
            else -> url
        }
    }

    private suspend fun resolveAppleMusic(
        raw: String,
        onStatus: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String {
        val payload = raw.removePrefix("applemusic_resolve:")
        val params = payload.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) URLDecoder.decode(pair.substring(0, idx), "UTF-8") to URLDecoder.decode(pair.substring(idx + 1), "UTF-8") else null
        }.toMap()
        repeat(3) { attempt ->
            if (isCancelled()) error("Cancelled")
            if (attempt > 0) {
                onStatus("Resolving Apple Music (${attempt + 1}/3)…")
                delay(1500L * attempt)
            }
            val res = http.postForm(
                url = "https://aplmate.com/action/track",
                params = params,
                headers = mapOf("Referer" to "https://aplmate.com/", "Origin" to "https://aplmate.com", "X-Requested-With" to "XMLHttpRequest")
            )
            val dd = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
            val html = dd?.get("data")?.jsonPrimitive?.contentOrNull ?: res.body
            val doc = Jsoup.parse(html)
            for (a in doc.select("a[href]")) {
                val href = a.attr("href")
                val text = a.text().lowercase()
                if ((href.contains("/dl?token=") || a.hasClass("abutton")) &&
                    !href.contains("ko-fi") && !href.contains("premium.html") &&
                    !text.contains("another song") && !text.contains("cover")
                ) {
                    return if (href.startsWith("http")) href else "https://aplmate.com$href"
                }
            }
        }
        error("Could not resolve Apple Music download link")
    }

    private suspend fun resolveSpotiDown(
        raw: String,
        onStatus: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String {
        val parts = raw.removePrefix("spotidown_resolve:").split("|||")
        val dataVal = parts.getOrElse(0) { "" }
        val tokenVal = parts.getOrElse(1) { "" }
        val baseVal = parts.getOrElse(2) { "" }.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault("") }

        repeat(3) { attempt ->
            if (isCancelled()) error("Cancelled")
            if (attempt > 0) {
                onStatus("Resolving Spotify (${attempt + 1}/3)…")
                delay(1500L * attempt)
            }
            if (attempt > 0 || http.cookieJar.loadForRequest(okhttp3.HttpUrl.Builder().scheme("https").host("spotidown.app").build()).isEmpty()) {
                runCatching {
                    http.postForm(
                        url = "https://spotidown.app/action",
                        params = mapOf("url" to baseVal.ifBlank { "https://open.spotify.com" }, "g-recaptcha-response" to "dummy_token"),
                        headers = mapOf("Origin" to "https://spotidown.app", "Referer" to "https://spotidown.app/", "X-Requested-With" to "XMLHttpRequest")
                    )
                }
            }

            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("data", dataVal)
                .addFormDataPart("base", baseVal)
                .addFormDataPart("token", tokenVal)
                .build()
            val req = Request.Builder()
                .url("https://spotidown.app/action/track")
                .post(body)
                .header("User-Agent", http.resolveUserAgent())
                .header("Referer", "https://spotidown.app/")
                .header("Origin", "https://spotidown.app")
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
            val respBody = http.executeRaw(req).use { it.body?.string().orEmpty() }
            val dd = runCatching { json.parseToJsonElement(respBody).jsonObject }.getOrNull()
            val html = dd?.get("data")?.jsonPrimitive?.contentOrNull ?: dd?.get("html")?.jsonPrimitive?.contentOrNull ?: respBody
            val doc = Jsoup.parse(html)
            for (a in doc.select("a[href]")) {
                val href = a.attr("href")
                if (href.startsWith("http") && !href.contains("premium.html") && !href.contains("ko-fi.com") && a.text().trim() != "Download Another Song") {
                    return href
                }
            }
        }
        error("Could not resolve SpotiDown track")
    }

    private suspend fun resolveSoundLoaders(
        raw: String,
        onStatus: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String {
        val parts = raw.removePrefix("soundloaders_resolve:").split("|||")
        val dataVal = parts.getOrElse(0) { "" }
        val tokenVal = parts.getOrElse(1) { "" }
        val baseVal = parts.getOrElse(2) { "" }.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault("") }
        val base = "https://spotimate.app"

        repeat(3) { attempt ->
            if (isCancelled()) error("Cancelled")
            if (attempt > 0) {
                onStatus("Resolving SoundLoaders (${attempt + 1}/3)…")
                delay(1500L * attempt)
            }
            if (attempt == 0) {
                runCatching {
                    http.getString("$base/en1")
                    http.postForm("$base/api/userverify", mapOf("url" to baseVal.ifBlank { "https://open.spotify.com" }), mapOf("Referer" to "$base/en1", "Origin" to base))
                }
            }
            val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("data", dataVal)
                .addFormDataPart("token", tokenVal)
                .addFormDataPart("track_token", tokenVal)
            if (baseVal.isNotBlank()) mb.addFormDataPart("base", baseVal)

            val req = Request.Builder()
                .url("$base/action/track")
                .post(mb.build())
                .header("User-Agent", http.resolveUserAgent())
                .header("Referer", "$base/en1")
                .header("Origin", base)
                .build()
            val respBody = http.executeRaw(req).use { it.body?.string().orEmpty() }
            val dd = runCatching { json.parseToJsonElement(respBody).jsonObject }.getOrNull()
            val html = dd?.get("html")?.jsonPrimitive?.contentOrNull ?: dd?.get("data")?.jsonPrimitive?.contentOrNull ?: respBody
            val doc = Jsoup.parse(html)
            for (a in doc.select("a[href]")) {
                val href = a.attr("href").trim()
                val text = a.text().lowercase()
                if (href.startsWith("http") && !href.contains("tunecable") && !href.contains("premium") && !text.contains("cover") && !href.contains("scdn.co") && !text.contains("another song")) {
                    return href
                }
            }
        }
        error("Could not resolve SoundLoaders link")
    }

    private suspend fun resolveYouTube(
        raw: String,
        onStatus: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String {
        val clean = raw.removePrefix("youtube_resolve:").removePrefix("ytmp3gg_resolve:")
        val parts = clean.split("|||")
        val ytId = parts.getOrElse(0) { error("Missing YouTube ID") }
        val format = parts.getOrElse(1) { "mp3" }
        val quality = parts.getOrElse(2) { "128" }

        // Engine 1: ytmp3.mobi worker
        runCatching {
            onStatus("Converting via ytmp3.mobi…")
            val apiKey = "ytmp3_572dd96834f5c4a575b198d63e1df13e0caf73667c6fdfe39dc6160fb4246b55"
            val headers = mapOf("Origin" to "https://ytmp3.gl", "Referer" to "https://ytmp3.gl/", "Accept" to "application/json, text/plain, */*")
            val initRaw = http.getString("https://fancy-sea-5d3d.holy-breeze-fec5.workers.dev/?m=i&k=$apiKey&v=$ytId&f=$format&_=${System.currentTimeMillis()}", headers).body
            val initObj = json.parseToJsonElement(initRaw).jsonObject
            var dlUrl = initObj["downloadURL"]?.jsonPrimitive?.contentOrNull
            val progUrl = initObj["progressURL"]?.jsonPrimitive?.contentOrNull
            val status = initObj["status"]?.jsonPrimitive?.contentOrNull
            if (status == "progress" && !progUrl.isNullOrBlank()) {
                for (attempt in 1..25) {
                    if (isCancelled()) error("Cancelled")
                    delay(1500)
                    onStatus("Converting YouTube ($attempt/25)…")
                    val pRaw = http.getString("$progUrl&_=${System.currentTimeMillis()}", headers).body
                    val pObj = json.parseToJsonElement(pRaw).jsonObject
                    val pDl = pObj["downloadURL"]?.jsonPrimitive?.contentOrNull
                    if (!pDl.isNullOrBlank()) dlUrl = pDl
                    if (pObj["status"]?.jsonPrimitive?.contentOrNull == "download" && !dlUrl.isNullOrBlank()) break
                    if ((pObj["progress"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0) >= 3) break
                }
            }
            if (!dlUrl.isNullOrBlank()) {
                return when {
                    dlUrl.startsWith("//") -> "https:$dlUrl"
                    dlUrl.startsWith("/") -> "https://fancy-sea-5d3d.holy-breeze-fec5.workers.dev$dlUrl"
                    else -> dlUrl
                }
            }
        }

        // Engine 2: convert1s / ytmp3.gg
        onStatus("Converting via ytmp3.gg…")
        val ggHeaders = mapOf(
            "Origin" to "https://media.ytmp3.gg",
            "Referer" to "https://media.ytmp3.gg/",
            "Accept" to "application/json, text/plain, */*",
        )
        val payloadType = if (format == "mp4") "video" else "audio"
        val jsonPayload = """{"url":"https://www.youtube.com/watch?v=$ytId","os":"macos","output":{"type":"$payloadType","format":"$format","quality":"$quality"},"audio":{"bitrate":"128k"}}"""
        val convRaw = http.postJson("https://hub.convert1s.com/api/download", jsonPayload, ggHeaders).body
        val statusUrl = json.parseToJsonElement(convRaw).jsonObject["statusUrl"]?.jsonPrimitive?.contentOrNull
            ?: error("YouTube conversion server did not return a status URL")

        repeat(28) { poll ->
            if (isCancelled()) error("Cancelled")
            onStatus("Converting YouTube (${poll + 1}/28)…")
            delay(1500)
            val pRaw = http.getString(statusUrl, ggHeaders).body
            val pObj = json.parseToJsonElement(pRaw).jsonObject
            val st = pObj["status"]?.jsonPrimitive?.contentOrNull
            val dl = pObj["downloadUrl"]?.jsonPrimitive?.contentOrNull
            if (st == "completed" && !dl.isNullOrBlank()) return dl
            if (st == "error" || st == "failed") error("YouTube conversion failed on server")
        }
        error("YouTube conversion timed out")
    }
}
