package com.mori.downloader.data.scraper

import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder

class SocialVideoScrapers(private val http: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    // 1. TikTok (Server 1: TikTokIO, Server 2: TikDownloader)
    suspend fun scrapeTikTok(rawUrl: String, serverChoice: String = "1"): ScrapeResult {
        val url = if (rawUrl.contains("vt.tiktok.com") || rawUrl.contains("vm.tiktok.com") || rawUrl.contains("tt.site")) {
            http.resolveRedirectUrl(rawUrl)
        } else rawUrl

        val primary = if (serverChoice == "2") {
            runCatching { scrapeTikDownloader(url) }.getOrNull() ?: scrapeTikTokIO(url)
        } else {
            runCatching { scrapeTikTokIO(url) }.getOrNull() ?: scrapeTikDownloader(url)
        }
        return primary
    }

    private suspend fun scrapeTikTokIO(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://tiktokio.com/api/v1/tk/html",
            params = mapOf("prefix" to "dtGslxUc", "vid" to url),
            headers = mapOf(
                "Referer" to "https://tiktokio.com/",
                "Origin" to "https://tiktokio.com",
                "X-Requested-With" to "XMLHttpRequest",
            )
        )
        val doc = Jsoup.parse(res.body)
        val title = doc.select("h2, h3, .title, .desc").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "TikTok Video" }
        val thumb = doc.select("img").firstOrNull { !it.attr("src").contains("logo") }?.attr("src")
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            val text = a.text().trim()
            if (href.startsWith("http") && !href.contains("tiktokio.com")) {
                when {
                    text.contains("MP3", ignoreCase = true) || href.contains(".mp3") -> {
                        options += MediaOption("tt_mp3_$idx", "Audio MP3", "MP3", "MP3", href, isAudio = true, formatHint = "mp3")
                    }
                    href.contains("photo") || text.contains("Download Photo", ignoreCase = true) || text.contains("Image", ignoreCase = true) -> {
                        carousel += href
                        options += MediaOption("tt_img_$idx", "Photo ${carousel.size}", "Original", "IMAGE", href, formatHint = "jpg")
                    }
                    else -> {
                        val quality = when {
                            text.contains("HD", ignoreCase = true) -> "HD No Watermark"
                            text.contains("Watermark", ignoreCase = true) -> "With Watermark"
                            else -> "MP4 No Watermark"
                        }
                        options += MediaOption("tt_vid_$idx", quality, quality, "VIDEO", href, formatHint = "mp4")
                    }
                }
            }
        }
        if (options.isEmpty()) error("TikTokIO returned no downloadable links")
        return ScrapeResult(
            platform = "TikTok",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    private suspend fun scrapeTikDownloader(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://tikdownloader.io/api/ajaxSearch",
            params = mapOf("q" to url, "lang" to "en"),
            headers = mapOf(
                "Referer" to "https://tikdownloader.io/",
                "Origin" to "https://tikdownloader.io",
                "X-Requested-With" to "XMLHttpRequest",
            )
        )
        val root = json.parseToJsonElement(res.body).jsonObject
        val html = root["data"]?.jsonPrimitive?.contentOrNull ?: error("Empty TikDownloader payload")
        val doc = Jsoup.parse(html)
        val title = doc.select("h3").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "TikTok Media" }
        val thumb = doc.select("img").firstOrNull()?.attr("src")
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            val text = a.text().trim()
            if (href.startsWith("http")) {
                when {
                    text.contains("MP3", ignoreCase = true) -> {
                        options += MediaOption("td_mp3_$idx", "Audio MP3", "MP3", "MP3", href, isAudio = true, formatHint = "mp3")
                    }
                    a.attr("class").contains("photo", ignoreCase = true) || text.contains("Photo", ignoreCase = true) -> {
                        carousel += href
                        options += MediaOption("td_img_$idx", "Photo ${carousel.size}", "Original", "IMAGE", href, formatHint = "jpg")
                    }
                    else -> {
                        val q = if (text.contains("HD", ignoreCase = true)) "1080p HD" else text.ifBlank { "MP4 Video" }
                        options += MediaOption("td_vid_$idx", q, q, "VIDEO", href, formatHint = "mp4")
                    }
                }
            }
        }
        if (options.isEmpty()) error("TikDownloader returned no links")
        return ScrapeResult(
            platform = "TikTok",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    // 2. Instagram (Server 1: InDown, Server 2: FastDL/SaveVid + Embed fallback)
    suspend fun scrapeInstagram(url: String, serverChoice: String = "1"): ScrapeResult {
        return when (serverChoice) {
            "2" -> runCatching { scrapeFastDl(url) }
                .getOrElse { runCatching { scrapeInDown(url) }.getOrElse { scrapeInstagramEmbed(url) } }
            else -> runCatching { scrapeInDown(url) }
                .getOrElse { runCatching { scrapeFastDl(url) }.getOrElse { scrapeInstagramEmbed(url) } }
        }
    }

    private suspend fun scrapeInDown(url: String): ScrapeResult {
        val page = http.getString("https://indown.net/en1")
        val token = Jsoup.parse(page.body).select("input[name=_token]").attr("value")
        val res = http.postForm(
            url = "https://indown.net/download",
            params = buildMap {
                put("link", url)
                put("referer", "https://indown.net/en1")
                if (token.isNotBlank()) put("_token", token)
            },
            headers = mapOf("Referer" to "https://indown.net/en1", "Origin" to "https://indown.net")
        )
        val doc = Jsoup.parse(res.body)
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.startsWith("http") && (href.contains("cdninstagram") || href.contains("indown") || href.contains("dl") || href.contains(".mp4") || href.contains(".jpg"))) {
                val isVideo = a.text().contains("Video", ignoreCase = true) || href.contains(".mp4")
                if (isVideo) {
                    options += MediaOption("ig_v_$idx", "Instagram Video", "HD MP4", "VIDEO", href, formatHint = "mp4")
                } else {
                    carousel += href
                    options += MediaOption("ig_i_$idx", "Photo ${carousel.size}", "Original", "IMAGE", href, formatHint = "jpg")
                }
            }
        }
        if (options.isEmpty()) error("InDown found no media")
        return ScrapeResult(
            platform = "Instagram",
            title = "Instagram Media",
            thumbnail = carousel.firstOrNull(),
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    private suspend fun scrapeFastDl(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://fastdl.to/api/ajaxSearch",
            params = mapOf("q" to url, "t" to "media", "lang" to "en"),
            headers = mapOf("Referer" to "https://fastdl.to/", "Origin" to "https://fastdl.to", "X-Requested-With" to "XMLHttpRequest")
        )
        val obj = json.parseToJsonElement(res.body).jsonObject
        val rawData = obj["data"]?.jsonPrimitive?.contentOrNull ?: error("FastDL empty response")
        val decodedHtml = SnapSaveDecoder.decodeObfuscatedHtml(rawData)
        val doc = Jsoup.parse(decodedHtml)
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        val thumb = doc.select("img").firstOrNull()?.attr("src")

        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            val text = a.text().trim()
            if (href.startsWith("http") && !href.contains("fastdl.to")) {
                val isImg = text.contains("Photo", ignoreCase = true) || text.contains("Image", ignoreCase = true) || (!text.contains("Video", ignoreCase = true) && href.contains(".jpg"))
                if (isImg) {
                    carousel += href
                    options += MediaOption("fd_i_$idx", "Photo ${carousel.size}", "Original", "IMAGE", href, formatHint = "jpg")
                } else {
                    options += MediaOption("fd_v_$idx", text.ifBlank { "Video HD" }, "HD MP4", "VIDEO", href, formatHint = "mp4")
                }
            }
        }
        if (options.isEmpty()) error("FastDL returned no links")
        return ScrapeResult(
            platform = "Instagram",
            title = "Instagram Post",
            thumbnail = thumb ?: carousel.firstOrNull(),
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    private suspend fun scrapeInstagramEmbed(url: String): ScrapeResult {
        val codeMatch = Regex("""instagram\.com/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)""").find(url)
            ?: error("Could not extract Instagram shortcode")
        val embedUrl = "https://www.instagram.com/p/${codeMatch.groupValues[1]}/embed/captioned/"
        val html = http.getString(embedUrl).body
        val doc = Jsoup.parse(html)
        val caption = doc.select(".Caption").text().trim()
        val videoUrl = Regex(""""video_url"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)?.replace("\\u0026", "&")?.replace("\\/", "/")
        val displayUrls = Regex(""""display_url"\s*:\s*"([^"]+)"""").findAll(html).map {
            it.groupValues[1].replace("\\u0026", "&").replace("\\/", "/")
        }.distinct().toList()
        val options = mutableListOf<MediaOption>()
        if (!videoUrl.isNullOrBlank()) {
            options += MediaOption("ig_embed_v", "Instagram Video", "HD MP4", "VIDEO", videoUrl, formatHint = "mp4")
        }
        displayUrls.forEachIndexed { idx, img ->
            options += MediaOption("ig_embed_i_$idx", "Photo ${idx + 1}", "Original", "IMAGE", img, formatHint = "jpg")
        }
        if (options.isEmpty()) error("Instagram post is private or unavailable")
        return ScrapeResult(
            platform = "Instagram",
            title = caption.take(60).ifBlank { "Instagram Post" },
            caption = caption,
            thumbnail = displayUrls.firstOrNull(),
            sourceUrl = url,
            options = options,
            carouselImages = displayUrls,
            isPhotoPost = videoUrl == null && displayUrls.isNotEmpty(),
        )
    }

    // 3. YouTube (Server 1: Piped Multi-Node, Server 2: Invidious Direct — TANPA resolusi palsu)
    suspend fun scrapeYouTube(url: String, serverChoice: String = "1"): ScrapeResult {
        val listMatch = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)
        if (listMatch != null && !url.contains("watch?v=")) {
            return scrapeYouTubePlaylist(listMatch.groupValues[1], url)
        }

        val idMatch = Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?v=|shorts/|embed/|live/))([A-Za-z0-9_-]{11})""").find(url)
            ?: error("Tautan YouTube tidak valid")
        val ytId = idMatch.groupValues[1]

        return if (serverChoice == "2") {
            runCatching { scrapeYouTubeInvidious(ytId, url) }
                .getOrElse { scrapeYouTubePiped(ytId, url) }
        } else {
            runCatching { scrapeYouTubePiped(ytId, url) }
                .getOrElse { scrapeYouTubeInvidious(ytId, url) }
        }
    }

    private suspend fun scrapeYouTubePiped(ytId: String, sourceUrl: String): ScrapeResult {
        val nodes = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee",
            "https://pipedapi.drgns.space",
        )
        var lastErr = "Node Piped tidak merespons"
        for (node in nodes) {
            try {
                val res = http.getString("$node/streams/$ytId", mapOf("Accept" to "application/json"), timeoutSec = 9)
                if (!res.isSuccessful) {
                    lastErr = "HTTP ${res.code} dari $node"
                    continue
                }
                val root = json.parseToJsonElement(res.body).jsonObject
                root["error"]?.jsonPrimitive?.contentOrNull?.let {
                    lastErr = it
                    continue
                }
                val title = root["title"]?.jsonPrimitive?.contentOrNull ?: "Video YouTube"
                val author = root["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val thumb = root["thumbnailUrl"]?.jsonPrimitive?.contentOrNull ?: "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
                val options = mutableListOf<MediaOption>()

                root["videoStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val s = el.jsonObject
                    val videoOnly = s["videoOnly"]?.jsonPrimitive?.contentOrNull == "true"
                    val streamUrl = s["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (!videoOnly && streamUrl.startsWith("http")) {
                        val q = s["quality"]?.jsonPrimitive?.contentOrNull ?: "MP4"
                        val fmt = s["format"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "mp4"
                        val size = s["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                        options += MediaOption(
                            id = "yt_piped_v_$idx",
                            title = "Video $q (Dengan Audio)",
                            quality = q,
                            type = "VIDEO",
                            url = streamUrl,
                            formatHint = if (fmt.contains("webm")) "webm" else "mp4",
                            fileSizeHint = size,
                        )
                    }
                }

                root["audioStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val s = el.jsonObject
                    val streamUrl = s["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (streamUrl.startsWith("http")) {
                        val bitrate = s["bitrate"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                        val kbps = bitrate?.let { "${it / 1000}kbps" } ?: "Audio"
                        val fmt = s["format"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "m4a"
                        val ext = if (fmt.contains("webm") || fmt.contains("opus")) "webm" else "m4a"
                        val size = s["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                        options += MediaOption(
                            id = "yt_piped_a_$idx",
                            title = "Audio Asli ($kbps ${ext.uppercase()})",
                            quality = kbps,
                            type = "MP3",
                            url = streamUrl,
                            isAudio = true,
                            formatHint = ext,
                            fileSizeHint = size,
                        )
                    }
                }

                if (options.isNotEmpty()) {
                    return ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = "https://www.youtube.com/watch?v=$ytId",
                        options = options.distinctBy { it.url },
                        serverUsed = "1",
                        sourceProvider = "Server 1 • Piped",
                    )
                }
            } catch (e: Exception) {
                lastErr = e.message ?: "Galat node Piped"
            }
        }
        error("Server Piped YouTube gagal: $lastErr")
    }

    private suspend fun scrapeYouTubeInvidious(ytId: String, sourceUrl: String): ScrapeResult {
        val instances = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://yt.chocolatemoo53.com",
            "https://invidious.tiekoetter.com",
        )
        var lastErr = "Tidak ada node Invidious yang merespons"
        for (inst in instances) {
            try {
                val res = http.getString(
                    "$inst/api/v1/videos/${URLEncoder.encode(ytId, "UTF-8")}?hl=id&region=ID",
                    mapOf("Accept" to "application/json"),
                    timeoutSec = 9,
                )
                if (!res.isSuccessful) {
                    lastErr = "HTTP ${res.code} dari $inst"
                    continue
                }
                val data = json.parseToJsonElement(res.body).jsonObject
                data["error"]?.jsonPrimitive?.contentOrNull?.let {
                    lastErr = it
                    continue
                }
                val title = data["title"]?.jsonPrimitive?.contentOrNull ?: "Video YouTube"
                val author = data["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val thumb = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
                val options = mutableListOf<MediaOption>()

                data["formatStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val st = el.jsonObject
                    val streamUrl = st["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (streamUrl.startsWith("http")) {
                        val qLabel = st["qualityLabel"]?.jsonPrimitive?.contentOrNull ?: st["quality"]?.jsonPrimitive?.contentOrNull ?: "MP4"
                        val container = st["container"]?.jsonPrimitive?.contentOrNull ?: "mp4"
                        options += MediaOption("yt_inv_v_$idx", "Video $qLabel (Dengan Audio)", qLabel, "VIDEO", streamUrl, formatHint = container)
                    }
                }

                data["adaptiveFormats"]?.jsonArray?.forEachIndexed { idx, el ->
                    val af = el.jsonObject
                    val mime = af["type"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                    val streamUrl = af["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (mime.contains("audio/") && streamUrl.startsWith("http")) {
                        val br = af["bitrate"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val container = af["container"]?.jsonPrimitive?.contentOrNull ?: "m4a"
                        val kbps = br.toLongOrNull()?.let { "${it / 1000}kbps" } ?: "Audio"
                        val size = af["clen"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                        options += MediaOption("yt_inv_a_$idx", "Audio Asli ($kbps ${container.uppercase()})", kbps, "MP3", streamUrl, isAudio = true, formatHint = container, fileSizeHint = size)
                    }
                }

                if (options.isNotEmpty()) {
                    return ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = "https://www.youtube.com/watch?v=$ytId",
                        options = options.distinctBy { it.url },
                        serverUsed = "2",
                        sourceProvider = "Server 2 • Invidious",
                    )
                }
            } catch (e: Exception) {
                lastErr = e.message ?: "Galat Invidious"
            }
        }
        error("Server Invidious YouTube gagal: $lastErr")
    }

    private suspend fun scrapeYouTubePlaylist(listId: String, sourceUrl: String): ScrapeResult {
        val pipedNodes = listOf("https://pipedapi.kavin.rocks", "https://pipedapi.adminforge.de")
        for (node in pipedNodes) {
            runCatching {
                val res = http.getString("$node/playlists/$listId", mapOf("Accept" to "application/json"), timeoutSec = 10)
                if (res.isSuccessful) {
                    val root = json.parseToJsonElement(res.body).jsonObject
                    val title = root["name"]?.jsonPrimitive?.contentOrNull ?: "Playlist YouTube"
                    val thumb = root["thumbnailUrl"]?.jsonPrimitive?.contentOrNull
                    val related = root["relatedStreams"]?.jsonArray.orEmpty().take(8)
                    val options = mutableListOf<MediaOption>()
                    related.forEachIndexed { idx, item ->
                        val vidPath = item.jsonObject["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val vidTitle = item.jsonObject["title"]?.jsonPrimitive?.contentOrNull ?: "Video ${idx + 1}"
                        val vidId = Regex("v=([A-Za-z0-9_-]{11})").find(vidPath)?.groupValues?.getOrNull(1)
                        if (vidId != null) {
                            runCatching {
                                val stRes = http.getString("$node/streams/$vidId", mapOf("Accept" to "application/json"), timeoutSec = 7)
                                val stRoot = json.parseToJsonElement(stRes.body).jsonObject
                                val bestAudio = stRoot["audioStreams"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                                if (!bestAudio.isNullOrBlank()) {
                                    options += MediaOption("yt_pl_a_$idx", vidTitle, "Audio Asli", "MP3", bestAudio, isAudio = true, formatHint = "m4a")
                                }
                            }
                        }
                    }
                    if (options.isNotEmpty()) {
                        return ScrapeResult(
                            platform = "YouTube",
                            title = title,
                            thumbnail = thumb,
                            sourceUrl = sourceUrl,
                            options = options,
                            isPlaylist = true,
                            sourceProvider = "Server 1 • Piped Playlist",
                        )
                    }
                }
            }
        }
        error("Tidak ada trek aktif yang dapat diekstrak dari playlist YouTube")
    }

    // 4. Twitter / X (FxTwitter + TVD + SaveTWT)
    suspend fun scrapeTwitter(url: String, serverChoice: String = "1"): ScrapeResult {
        val normalizedUrl = url.replace("x.com", "twitter.com")
        val statusMatch = Regex("""(?:twitter|x)\.com/([^/]+)/status/(\d+)""").find(url)
        if (statusMatch != null) {
            val fxRes = runCatching { scrapeFxTwitter(statusMatch.groupValues[1], statusMatch.groupValues[2], url) }.getOrNull()
            if (fxRes != null) return fxRes
        }
        return if (serverChoice == "2") {
            runCatching { scrapeSaveTwt(normalizedUrl) }.getOrElse { scrapeTvd(normalizedUrl) }
        } else {
            runCatching { scrapeTvd(normalizedUrl) }.getOrElse { scrapeSaveTwt(normalizedUrl) }
        }
    }

    private suspend fun scrapeFxTwitter(user: String, statusId: String, rawUrl: String): ScrapeResult {
        val res = http.getString("https://api.fxtwitter.com/$user/status/$statusId").body
        val root = json.parseToJsonElement(res).jsonObject
        val tweet = root["tweet"]?.jsonObject ?: error("No tweet payload")
        val text = tweet["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val author = tweet["author"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val media = tweet["media"]?.jsonObject
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        var thumb: String? = null

        media?.get("videos")?.jsonArray?.forEachIndexed { idx, v ->
            val vObj = v.jsonObject
            val vUrl = vObj["url"]?.jsonPrimitive?.contentOrNull
            if (thumb == null) thumb = vObj["thumbnail_url"]?.jsonPrimitive?.contentOrNull
            if (!vUrl.isNullOrBlank()) {
                options += MediaOption("tw_v_$idx", "Video ${idx + 1}", "HD MP4", "VIDEO", vUrl, formatHint = "mp4")
            }
        }
        media?.get("photos")?.jsonArray?.forEachIndexed { idx, p ->
            val pUrl = p.jsonObject["url"]?.jsonPrimitive?.contentOrNull
            if (!pUrl.isNullOrBlank()) {
                carousel += pUrl
                if (thumb == null) thumb = pUrl
                options += MediaOption("tw_p_$idx", "Photo ${idx + 1}", "Original", "IMAGE", pUrl, formatHint = "jpg")
            }
        }
        if (options.isEmpty()) error("No media in tweet")
        return ScrapeResult(
            platform = "Twitter",
            title = text.take(65).ifBlank { "X Post by $author" },
            author = author,
            caption = text,
            thumbnail = thumb,
            sourceUrl = rawUrl,
            options = options,
            carouselImages = carousel,
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    private suspend fun scrapeTvd(url: String): ScrapeResult {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val html = http.getString("https://twittervideodownloader.com/download?tweet=$encoded").body
        val doc = Jsoup.parse(html)
        val options = mutableListOf<MediaOption>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.contains("twimg.com") && (href.contains(".mp4") || href.contains(".jpg"))) {
                val q = a.text().trim().ifBlank { "MP4 ${idx + 1}" }
                options += MediaOption("tvd_$idx", q, q, "VIDEO", href, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("TVD returned no video links")
        return ScrapeResult("Twitter", "X Video", sourceUrl = url, options = options.distinctBy { it.url })
    }

    private suspend fun scrapeSaveTwt(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://savetwt.com/download",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "https://savetwt.com/", "Origin" to "https://savetwt.com")
        )
        val doc = Jsoup.parse(res.body)
        val options = mutableListOf<MediaOption>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.startsWith("http") && (href.contains("twimg") || href.contains(".mp4"))) {
                options += MediaOption("stwt_$idx", a.text().ifBlank { "HD Video" }, "HD", "VIDEO", href, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("SaveTWT found no media")
        return ScrapeResult("Twitter", "X Media", sourceUrl = url, options = options.distinctBy { it.url })
    }

    // 5. Facebook (SnapSave)
    suspend fun scrapeFacebook(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://snapsave.app/action.php?lang=en",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "https://snapsave.app/", "Origin" to "https://snapsave.app")
        )
        val decoded = SnapSaveDecoder.decodeObfuscatedHtml(res.body)
        val doc = Jsoup.parse(decoded)
        val options = mutableListOf<MediaOption>()
        val thumb = doc.select("img").firstOrNull()?.attr("src")
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.startsWith("http") && !href.contains("snapsave.app")) {
                val quality = doc.select("tr").getOrNull(idx)?.select("td")?.firstOrNull()?.text()?.trim() ?: a.text().ifBlank { "HD MP4" }
                options += MediaOption("fb_$idx", "Facebook $quality", quality, "VIDEO", href, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("Facebook post is private or has no downloadable video")
        return ScrapeResult("Facebook", "Facebook Video", thumbnail = thumb, sourceUrl = url, options = options.distinctBy { it.url })
    }

    // 6. Pinterest (Direct HTML + pindown.io fallback)
    suspend fun scrapePinterest(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("pin.it")) http.resolveRedirectUrl(rawUrl) else rawUrl
        val html = http.getString(url).body
        val doc = Jsoup.parse(html)
        val title = doc.select("meta[property=og:title]").attr("content").ifBlank { doc.title() }.ifBlank { "Pinterest Pin" }
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        Regex("""https://v\d*\.pinimg\.com/videos/[^\s"'<>]+\.mp4""").findAll(html).map { it.value }.distinct().forEachIndexed { idx, v ->
            options += MediaOption("pin_v_$idx", "Pinterest Video", "HD MP4", "VIDEO", v, formatHint = "mp4")
        }
        Regex("""https://i\.pinimg\.com/originals/[^\s"'<>]+\.(?:jpg|jpeg|png|webp)""").findAll(html).map { it.value }.distinct().forEachIndexed { idx, img ->
            carousel += img
            options += MediaOption("pin_i_$idx", "Original Image", "Original", "IMAGE", img, formatHint = "jpg")
        }
        val ogImg = doc.select("meta[property=og:image]").attr("content")
        if (options.isEmpty() && ogImg.startsWith("http")) {
            val orig = ogImg.replace(Regex("""/\d+x/"""), "/originals/")
            carousel += orig
            options += MediaOption("pin_og", "Pin Image", "Original", "IMAGE", orig, fallbackUrl = ogImg, formatHint = "jpg")
        }
        if (options.isEmpty()) error("No downloadable media found in Pin")
        return ScrapeResult(
            platform = "Pinterest",
            title = title,
            thumbnail = carousel.firstOrNull() ?: ogImg.takeIf { it.isNotBlank() },
            sourceUrl = url,
            options = options,
            carouselImages = carousel.distinct(),
            isPhotoPost = options.none { it.type == "VIDEO" },
        )
    }

    // 7. RedNote (Xiaohongshu)
    suspend fun scrapeRedNote(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("xhslink.com")) http.resolveRedirectUrl(rawUrl) else rawUrl
        val html = http.getString(url).body
        val doc = Jsoup.parse(html)
        val title = doc.select("meta[name=description], meta[property=og:title]").firstOrNull()?.attr("content")?.trim().orEmpty().ifBlank { "RedNote Post" }
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        Regex("""https?://[^\s"'<>]*xhscdn\.com[^\s"'<>]*\.mp4[^\s"'<>]*""").findAll(html).map {
            it.value.replace("\\u002F", "/").replace("&amp;", "&")
        }.distinct().forEachIndexed { idx, v ->
            options += MediaOption("xhs_v_$idx", "RedNote Video", "HD MP4", "VIDEO", v, formatHint = "mp4")
        }
        doc.select("meta[property=og:image], meta[name=og:image]").forEachIndexed { idx, meta ->
            val img = meta.attr("content").trim()
            if (img.startsWith("http")) {
                carousel += img
                options += MediaOption("xhs_i_$idx", "Photo ${carousel.size}", "Original", "IMAGE", img, formatHint = "jpg")
            }
        }
        if (options.isEmpty()) error("Could not extract RedNote media (post may require login)")
        return ScrapeResult(
            platform = "RedNote",
            title = title.take(80),
            caption = title,
            thumbnail = carousel.firstOrNull(),
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = options.none { it.type == "VIDEO" },
        )
    }

    // 8. Douyin
    suspend fun scrapeDouyin(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("v.douyin.com")) http.resolveRedirectUrl(rawUrl) else rawUrl
        val idMatch = Regex("""(?:video|note|slides)/(\d+)""").find(url) ?: Regex("""(\d{15,21})""").find(url)
            ?: error("Could not locate Douyin item ID")
        val itemId = idMatch.groupValues[1]
        val mobileUa = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
        val res = http.getString(
            url = "https://www.iesdouyin.com/share/video/$itemId/",
            headers = mapOf("User-Agent" to mobileUa)
        )
        val html = res.body
        val videoId = Regex(""""uri"\s*:\s*"([a-zA-Z0-9_-]{20,})"""").find(html)?.groupValues?.getOrNull(1)
        val title = Regex(""""desc"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1).orEmpty().ifBlank { "Douyin Video $itemId" }
        val options = mutableListOf<MediaOption>()
        if (!videoId.isNullOrBlank()) {
            val noWm = "https://aweme.snssdk.com/aweme/v1/play/?video_id=$videoId&ratio=1080p&line=0"
            options += MediaOption("dy_nowm", "Douyin HD (No Watermark)", "1080p", "VIDEO", noWm, formatHint = "mp4")
        }
        Regex(""""url_list"\s*:\s*\[\s*"(https?://[^"]+)"""").findAll(html).take(4).forEachIndexed { idx, m ->
            val direct = m.groupValues[1].replace("\\u0026", "&").replace("playwm", "play")
            if (direct.contains("video") || direct.contains("aweme")) {
                options += MediaOption("dy_alt_$idx", "Stream ${idx + 1}", "HD", "VIDEO", direct, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("Douyin video could not be extracted")
        return ScrapeResult("Douyin", title, sourceUrl = url, options = options.distinctBy { it.url })
    }

    // 9. Bilibili
    suspend fun scrapeBilibili(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("b23.tv") || rawUrl.contains("bili.im")) http.resolveRedirectUrl(rawUrl) else rawUrl
        val bvMatch = Regex("""(BV[1-9A-HJ-NP-Za-km-z]{10})""").find(url)
        if (bvMatch != null) {
            val bvid = bvMatch.groupValues[1]
            val viewRaw = http.getString("https://api.bilibili.com/x/web-interface/view?bvid=$bvid").body
            val viewObj = json.parseToJsonElement(viewRaw).jsonObject
            val data = viewObj["data"]?.jsonObject ?: error("Bilibili API returned no video info")
            val title = data["title"]?.jsonPrimitive?.contentOrNull ?: "Bilibili Video"
            val pic = data["pic"]?.jsonPrimitive?.contentOrNull?.replace("http://", "https://")
            val cid = data["cid"]?.jsonPrimitive?.contentOrNull ?: error("Missing Bilibili CID")

            val playRaw = http.getString("https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=80&platform=html5&high_quality=1").body
            val durl = json.parseToJsonElement(playRaw).jsonObject["data"]?.jsonObject?.get("durl")?.jsonArray
            val options = durl?.mapIndexedNotNull { idx, elem ->
                val vUrl = elem.jsonObject["url"]?.jsonPrimitive?.contentOrNull
                vUrl?.let { MediaOption("bili_$idx", "Bilibili HD MP4", "1080p", "VIDEO", it, formatHint = "mp4") }
            }.orEmpty()
            if (options.isEmpty()) error("No Bilibili stream found")
            return ScrapeResult("Bilibili", title, thumbnail = pic, sourceUrl = url, options = options)
        }
        error("Unsupported Bilibili URL format (requires BV video ID)")
    }

    // 10. Threads
    suspend fun scrapeThreads(url: String): ScrapeResult {
        val res = http.postForm(
            url = "https://threadster.app/download",
            params = mapOf("url" to url),
            headers = mapOf("Referer" to "https://threadster.app/", "Origin" to "https://threadster.app")
        )
        val doc = Jsoup.parse(res.body)
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.startsWith("http") && (href.contains("cdninstagram") || href.contains("fbcdn") || href.contains("token="))) {
                val isImg = a.text().contains("Photo", ignoreCase = true) || a.text().contains("Image", ignoreCase = true)
                if (isImg) {
                    carousel += href
                    options += MediaOption("th_i_$idx", "Threads Photo ${carousel.size}", "Original", "IMAGE", href, formatHint = "jpg")
                } else {
                    options += MediaOption("th_v_$idx", "Threads Video", "HD MP4", "VIDEO", href, formatHint = "mp4")
                }
            }
        }
        if (options.isEmpty()) error("Threads media could not be extracted")
        return ScrapeResult(
            platform = "Threads",
            title = "Threads Post",
            thumbnail = carousel.firstOrNull(),
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
        )
    }

    // 11. Reddit
    suspend fun scrapeReddit(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("/s/")) http.resolveRedirectUrl(rawUrl) else rawUrl
        val html = http.getString(
            url = "https://rapidsave.com/info?url=${URLEncoder.encode(url, "UTF-8")}",
            headers = mapOf("Referer" to "https://rapidsave.com/")
        ).body
        val doc = Jsoup.parse(html)
        val title = doc.select("h2, .title").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Reddit Video" }
        val options = mutableListOf<MediaOption>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href").trim()
            if (href.startsWith("http") && (href.contains("rapidsave") || href.contains("redd.it") || href.contains(".mp4"))) {
                val q = a.text().trim().ifBlank { "Download ${idx + 1}" }
                if (!q.contains("Reddit", ignoreCase = true) || href.contains("download")) {
                    options += MediaOption("rd_$idx", q, q, "VIDEO", href, formatHint = "mp4")
                }
            }
        }
        if (options.isEmpty()) error("Reddit post has no downloadable video")
        return ScrapeResult("Reddit", title, sourceUrl = url, options = options.distinctBy { it.url })
    }

    // 12. TeraBox
    suspend fun scrapeTeraBox(url: String): ScrapeResult {
        val payload = """{"url":"${url.replace("\"", "")}"}"""
        val res = http.postJson(
            url = "https://sechno.com/api/terabox",
            jsonBody = payload,
            headers = mapOf("Referer" to "https://sechno.com/", "Origin" to "https://sechno.com")
        )
        val root = json.parseToJsonElement(res.body).jsonObject
        val options = mutableListOf<MediaOption>()
        var thumb: String? = null
        var title = "TeraBox File"

        fun collectFiles(elem: JsonElement?) {
            when (elem) {
                is JsonArray -> elem.forEach { collectFiles(it) }
                is JsonObject -> {
                    val dlink = elem["dlink"]?.jsonPrimitive?.contentOrNull
                        ?: elem["download_link"]?.jsonPrimitive?.contentOrNull
                        ?: elem["fast_dlink"]?.jsonPrimitive?.contentOrNull
                    val name = elem["server_filename"]?.jsonPrimitive?.contentOrNull
                        ?: elem["filename"]?.jsonPrimitive?.contentOrNull
                        ?: elem["title"]?.jsonPrimitive?.contentOrNull
                    if (thumb == null) {
                        thumb = elem["thumbs"]?.jsonObject?.get("url3")?.jsonPrimitive?.contentOrNull
                            ?: elem["thumb"]?.jsonPrimitive?.contentOrNull
                    }
                    if (!dlink.isNullOrBlank()) {
                        if (title == "TeraBox File" && !name.isNullOrBlank()) title = name
                        val ext = name?.substringAfterLast('.', "mp4")?.lowercase() ?: "mp4"
                        val type = if (ext in setOf("mp3", "m4a", "wav")) "MP3" else if (ext in setOf("jpg", "png", "webp")) "IMAGE" else "VIDEO"
                        options += MediaOption("tb_${options.size}", name ?: "Download", "Direct", type, dlink, formatHint = ext)
                    }
                    elem["list"]?.let { collectFiles(it) }
                    elem["data"]?.let { collectFiles(it) }
                }
                else -> Unit
            }
        }

        collectFiles(root)
        if (options.isEmpty()) error("TeraBox share returned no downloadable files")
        return ScrapeResult("TeraBox", title, thumbnail = thumb, sourceUrl = url, options = options)
    }
}
