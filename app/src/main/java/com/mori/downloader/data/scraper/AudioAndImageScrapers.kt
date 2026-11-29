package com.mori.downloader.data.scraper

import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder

class AudioAndImageScrapers(private val http: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    // 13. Spotify (Server 1: SpotiDown, Server 2: SoundLoaders/Spotimate)
    suspend fun scrapeSpotify(rawUrl: String, serverChoice: String = "1"): ScrapeResult {
        val url = if (rawUrl.contains("spotify.link") || rawUrl.contains("/s/")) {
            http.resolveRedirectUrl(rawUrl)
        } else rawUrl

        return if (serverChoice == "2") {
            runCatching { scrapeSoundLoaders(url) }.getOrElse { scrapeSpotiDown(url) }
        } else {
            runCatching { scrapeSpotiDown(url) }.getOrElse { scrapeSoundLoaders(url) }
        }
    }

    private suspend fun scrapeSpotiDown(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://spotidown.app/action",
            params = mapOf("url" to url, "g-recaptcha-response" to "dummy_token"),
            headers = mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Origin" to "https://spotidown.app",
                "Referer" to "https://spotidown.app/",
            )
        )
        val obj = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
        val html = obj?.get("data")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("html")?.jsonPrimitive?.contentOrNull
            ?: res.body
        val doc = Jsoup.parse(html)
        val title = doc.select("h3, .title, .hover-underline").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Spotify Track" }
        val thumb = doc.select("img").firstOrNull()?.attr("src")
        val options = mutableListOf<MediaOption>()

        doc.select("form[name=submitspurl], form").forEachIndexed { idx, form ->
            val dataVal = form.select("input[name=data]").attr("value")
            val tokenVal = form.select("input[name=token]").attr("value")
            val baseVal = form.select("input[name=base]").attr("value").ifBlank { url }
            if (dataVal.isNotBlank() && tokenVal.isNotBlank()) {
                val trackName = form.parent()?.select(".hover-underline, .title, h3, p")?.firstOrNull()?.text()?.trim()
                    ?: if (idx == 0) title else "Track ${idx + 1}"
                val encodedBase = URLEncoder.encode(baseVal, "UTF-8")
                options += MediaOption(
                    id = "sp_sd_$idx",
                    title = trackName,
                    quality = "MP3 320kbps",
                    type = "MP3",
                    url = "spotidown_resolve:$dataVal|||$tokenVal|||$encodedBase|||",
                    isAudio = true,
                    formatHint = "mp3",
                )
            }
        }
        if (options.isEmpty()) error("SpotiDown could not resolve Spotify link")
        return ScrapeResult(
            platform = "Spotify",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            isPlaylist = options.size > 1,
        )
    }

    private suspend fun scrapeSoundLoaders(url: String): ScrapeResult {
        val base = "https://spotimate.app"
        http.getString("$base/en1")
        http.postForm(
            url = "$base/api/userverify",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "$base/en1", "Origin" to base)
        )
        val res = http.postForm(
            url = "$base/action",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "$base/en1", "Origin" to base)
        )
        val obj = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
        val html = obj?.get("html")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("data")?.jsonPrimitive?.contentOrNull
            ?: res.body
        val doc = Jsoup.parse(html)
        val title = doc.select("h3, .title, .song-title").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Spotify Audio" }
        val thumb = doc.select("img").firstOrNull()?.attr("src")
        val options = mutableListOf<MediaOption>()

        doc.select("form").forEachIndexed { idx, form ->
            val dataVal = form.select("input[name=data]").attr("value")
            val tokenVal = form.select("input[name=token], input[name=track_token]").attr("value")
            val baseVal = form.select("input[name=base]").attr("value").ifBlank { url }
            if (dataVal.isNotBlank() && tokenVal.isNotBlank()) {
                val trackTitle = form.parent()?.select(".title, h3, p")?.firstOrNull()?.text()?.trim() ?: "Track ${idx + 1}"
                val encodedBase = URLEncoder.encode(baseVal, "UTF-8")
                options += MediaOption(
                    id = "sp_sl_$idx",
                    title = trackTitle,
                    quality = "MP3 320kbps",
                    type = "MP3",
                    url = "soundloaders_resolve:$dataVal|||$tokenVal|||$encodedBase|||",
                    isAudio = true,
                    formatHint = "mp3",
                )
            }
        }
        if (options.isEmpty()) error("SoundLoaders returned no tracks")
        return ScrapeResult(
            platform = "Spotify",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            isPlaylist = options.size > 1,
        )
    }

    // 14. Apple Music (AplMate)
    suspend fun scrapeAppleMusic(url: String): ScrapeResult {
        val base = "https://aplmate.com"
        http.getString(base)
        http.postForm(
            url = "$base/action/userverify",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "$base/", "Origin" to base, "X-Requested-With" to "XMLHttpRequest")
        )
        val res = http.postForm(
            url = "$base/action",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "$base/", "Origin" to base, "X-Requested-With" to "XMLHttpRequest")
        )
        val obj = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull()
        val html = obj?.get("html")?.jsonPrimitive?.contentOrNull
            ?: obj?.get("data")?.jsonPrimitive?.contentOrNull
            ?: res.body
        val doc = Jsoup.parse(html)
        val title = doc.select("h3, .title").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Apple Music Track" }
        val thumb = doc.select("img").firstOrNull()?.attr("src")
        val options = mutableListOf<MediaOption>()

        doc.select("form").forEachIndexed { idx, form ->
            val inputs = form.select("input[name]").mapNotNull { inp ->
                val name = inp.attr("name")
                val value = inp.attr("value")
                if (name.isNotBlank()) "${URLEncoder.encode(name, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}" else null
            }
            if (inputs.isNotEmpty()) {
                val trackName = form.parent()?.select(".title, h3, p")?.firstOrNull()?.text()?.trim() ?: title
                options += MediaOption(
                    id = "am_$idx",
                    title = trackName,
                    quality = "M4A / MP3",
                    type = "MP3",
                    url = "applemusic_resolve:${inputs.joinToString("&")}",
                    isAudio = true,
                    formatHint = "mp3",
                )
            }
        }
        if (options.isEmpty()) error("Apple Music track could not be parsed")
        return ScrapeResult("Apple Music", title, thumbnail = thumb, sourceUrl = url, options = options)
    }

    // 15. Bandcamp
    suspend fun scrapeBandcamp(url: String): ScrapeResult {
        val html = http.getString(url).body
        val doc = Jsoup.parse(html)
        val title = doc.select("meta[property=og:title]").attr("content").ifBlank { doc.title() }.ifBlank { "Bandcamp Track" }
        val thumb = doc.select("meta[property=og:image]").attr("content").takeIf { it.isNotBlank() }
        val options = mutableListOf<MediaOption>()

        Regex("""https?://t4\.bcbits\.com/stream/[^\s"'<>]+""").findAll(html).map {
            it.value.replace("\\u0026", "&").replace("&amp;", "&")
        }.distinct().forEachIndexed { idx, stream ->
            options += MediaOption("bc_$idx", "Stream Track ${idx + 1}", "MP3 128kbps", "MP3", stream, isAudio = true, formatHint = "mp3")
        }

        if (options.isEmpty()) {
            val res = http.postForm(
                url = "https://bandcampdownloader.app/action",
                params = mapOf("url" to url),
                headers = mapOf("Referer" to "https://bandcampdownloader.app/", "Origin" to "https://bandcampdownloader.app")
            )
            val d = Jsoup.parse(res.body)
            d.select("a[href]").forEachIndexed { idx, a ->
                val href = a.attr("href").trim()
                if (href.startsWith("http") && (href.contains("bcbits") || href.contains("download"))) {
                    options += MediaOption("bc_dl_$idx", a.text().ifBlank { "Bandcamp MP3" }, "MP3", "MP3", href, isAudio = true, formatHint = "mp3")
                }
            }
        }
        if (options.isEmpty()) error("No Bandcamp streams found")
        return ScrapeResult("Bandcamp", title, thumbnail = thumb, sourceUrl = url, options = options)
    }

    // 16. Pixiv
    suspend fun scrapePixiv(url: String): ScrapeResult {
        val idMatch = Regex("""artworks/(\d+)""").find(url) ?: Regex("""illust_id=(\d+)""").find(url)
            ?: error("Could not locate Pixiv artwork ID")
        val illustId = idMatch.groupValues[1]
        val pixivHeaders = mapOf(
            "Referer" to "https://www.pixiv.net/",
            "Accept" to "application/json",
        )
        val raw = http.getString("https://www.pixiv.net/ajax/illust/$illustId", headers = pixivHeaders).body
        val body = json.parseToJsonElement(raw).jsonObject["body"]?.jsonObject ?: error("Pixiv artwork not found")
        val title = body["illustTitle"]?.jsonPrimitive?.contentOrNull ?: "Pixiv #$illustId"
        val author = body["userName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val illustType = body["illustType"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        if (illustType == 2) {
            // Ugoira animation
            options += MediaOption("px_ugoira_gif", "Ugoira GIF", "GIF", "IMAGE", "https://pixiv.re/$illustId.gif", headers = pixivHeaders, formatHint = "gif")
            options += MediaOption("px_ugoira_mp4", "Ugoira MP4", "MP4", "VIDEO", "https://ugoira.com/api/mp4/$illustId", headers = pixivHeaders, formatHint = "mp4")
        }

        val pagesRaw = http.getString("https://www.pixiv.net/ajax/illust/$illustId/pages", headers = pixivHeaders).body
        val pagesArr = runCatching { json.parseToJsonElement(pagesRaw).jsonObject["body"]?.jsonArray }.getOrNull()
        pagesArr?.forEachIndexed { idx, item ->
            val orig = item.jsonObject["urls"]?.jsonObject?.get("original")?.jsonPrimitive?.contentOrNull
            if (!orig.isNullOrBlank()) {
                carousel.add(orig)
                options += MediaOption("px_img_$idx", "Page ${idx + 1}", "Original", "IMAGE", orig, headers = pixivHeaders, formatHint = orig.substringAfterLast('.', "jpg"))
            }
        }
        if (options.isEmpty()) error("Pixiv artwork is R-18 restricted or unavailable")
        return ScrapeResult(
            platform = "Pixiv",
            title = title,
            author = author,
            thumbnail = carousel.firstOrNull(),
            sourceUrl = url,
            options = options,
            carouselImages = carousel,
            isPhotoPost = illustType != 2,
        )
    }
}
