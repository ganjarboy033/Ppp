package com.mori.downloader.data.scraper

import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.model.SupportedPlatform
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Mesin Server 4 (Scrapr) yang mengadaptasi arsitektur modular github.com/coflyn/scrapr/tree/main/lib:
 * - Unshortener tautan pendek universal
 * - Ekstraktor langsung per platform tanpa opsi resolusi palsu
 */
class ScraprLibEngine(
    private val http: HttpClientProvider,
    private val aixiFallback: AixiScrapers,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun unshorten(rawUrl: String): String {
        val lower = rawUrl.lowercase()
        val needsResolve = lower.contains("vt.tiktok") ||
            lower.contains("vm.tiktok") ||
            lower.contains("tt.site") ||
            lower.contains("pin.it") ||
            lower.contains("t.co/") ||
            lower.contains("b23.tv") ||
            lower.contains("spotify.link") ||
            lower.contains("xhslink.com") ||
            lower.contains("on.soundcloud.com") ||
            lower.contains("redd.it/s/")
        return if (needsResolve) http.resolveRedirectUrl(rawUrl) else rawUrl
    }

    suspend fun scrape(platform: SupportedPlatform, rawUrl: String): ScrapeResult {
        val url = unshorten(rawUrl)
        return when (platform) {
            SupportedPlatform.TIKTOK -> scrapeTikTok(url)
            SupportedPlatform.YOUTUBE -> scrapeYouTube(url)
            SupportedPlatform.INSTAGRAM -> scrapeInstagram(url)
            SupportedPlatform.TWITTER -> scrapeTwitter(url)
            SupportedPlatform.FACEBOOK -> scrapeFacebook(url)
            SupportedPlatform.PINTEREST -> scrapePinterest(url)
            SupportedPlatform.REDDIT -> scrapeReddit(url)
            SupportedPlatform.SOUNDCLOUD -> scrapeSoundCloud(url)
            SupportedPlatform.SPOTIFY -> aixiFallback.scrapeSpotify(url).copy(serverUsed = "4", sourceProvider = "Scrapr • SpotMate")
            SupportedPlatform.APPLE_MUSIC -> aixiFallback.scrapeAppleMusic(url).copy(serverUsed = "4", sourceProvider = "Scrapr • AplMate")
            SupportedPlatform.THREADS -> aixiFallback.scrapeThreads(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Threadster")
            SupportedPlatform.BANDCAMP -> scrapeBandcamp(url)
            SupportedPlatform.TERABOX -> aixiFallback.scrapeTeraBox(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Sechno")
            SupportedPlatform.BILIBILI -> scrapeBilibili(url)
            SupportedPlatform.DOUYIN -> SocialVideoScrapers(http).scrapeDouyin(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Douyin Direct")
            SupportedPlatform.REDNOTE -> SocialVideoScrapers(http).scrapeRedNote(url).copy(serverUsed = "4", sourceProvider = "Scrapr • RedNote Direct")
            SupportedPlatform.PIXIV -> AudioAndImageScrapers(http).scrapePixiv(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Pixiv Direct")
        }
    }

    // lib/tiktok/tikwm -> fallback musicaldown
    private suspend fun scrapeTikTok(url: String): ScrapeResult {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val res = http.getString(
            "https://www.tikwm.com/api/?url=$encoded&hd=1",
            mapOf("Accept" to "application/json", "Referer" to "https://www.tikwm.com/"),
            timeoutSec = 12,
        )
        val root = json.parseToJsonElement(res.body).jsonObject
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0) error(root["msg"]?.jsonPrimitive?.contentOrNull ?: "TikWM gagal mengekstrak TikTok")
        val data = root["data"]?.jsonObject ?: error("Data TikWM kosong")

        val title = data["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Video TikTok" }
        val author = data["author"]?.jsonObject?.get("unique_id")?.jsonPrimitive?.contentOrNull.orEmpty()
        val thumb = data["cover"]?.jsonPrimitive?.contentOrNull ?: data["origin_cover"]?.jsonPrimitive?.contentOrNull

        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        // Foto carousel jika postingan foto
        data["images"]?.jsonArray?.forEachIndexed { idx, el ->
            val imgUrl = el.jsonPrimitive.contentOrNull
            if (!imgUrl.isNullOrBlank()) {
                carousel += imgUrl
                options += MediaOption("scrapr_tt_img_$idx", "Foto Ori ${idx + 1}", "Ori", "IMAGE", imgUrl, formatHint = "jpg")
            }
        }

        // Video Ori HD Tanpa Watermark -> Normal Tanpa Watermark -> Watermark
        data["hdplay"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { hdUrl ->
            val hdSize = data["hd_size"]?.jsonPrimitive?.longOrNull
            options += MediaOption("scrapr_tt_hd", "MP4 Ori HD (Tanpa Watermark)", "Ori HD", "VIDEO", hdUrl, formatHint = "mp4", fileSizeHint = hdSize)
        }
        data["play"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { sdUrl ->
            val sdSize = data["size"]?.jsonPrimitive?.longOrNull
            options += MediaOption("scrapr_tt_sd", "MP4 Tanpa Watermark", "MP4", "VIDEO", sdUrl, formatHint = "mp4", fileSizeHint = sdSize)
        }
        data["wmplay"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { wmUrl ->
            val wmSize = data["wm_size"]?.jsonPrimitive?.longOrNull
            options += MediaOption("scrapr_tt_wm", "MP4 Dengan Watermark", "Watermark", "VIDEO", wmUrl, formatHint = "mp4", fileSizeHint = wmSize)
        }
        data["music"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { musicUrl ->
            options += MediaOption("scrapr_tt_mp3", "Audio Musik Asli", "MP3 Ori", "MP3", musicUrl, isAudio = true, formatHint = "mp3")
        }

        if (options.isEmpty()) error("TikWM tidak menemukan tautan media aktif")
        return ScrapeResult(
            platform = "TikTok",
            title = title,
            author = author,
            thumbnail = thumb,
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
            serverUsed = "4",
            sourceProvider = "Scrapr • TikWM",
        )
    }

    // lib/youtube/piped + invidious direct real formats ONLY (wajib Video MP4 + Audio)
    private suspend fun scrapeYouTube(url: String): ScrapeResult {
        val listMatch = Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)
        if (listMatch != null && !url.contains("watch?v=")) {
            return SocialVideoScrapers(http).scrapeYouTube(url, "1").copy(serverUsed = "4", sourceProvider = "Scrapr • Piped Playlist")
        }
        val ytId = extractYouTubeId(url) ?: error("Tautan YouTube tidak valid")

        val pipedNodes = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee",
            "https://pipedapi.drgns.space",
        )
        var audioOnlyBackup: ScrapeResult? = null
        for (node in pipedNodes) {
            runCatching {
                val res = http.getString("$node/streams/$ytId", mapOf("Accept" to "application/json"), timeoutSec = 9)
                if (!res.isSuccessful) return@runCatching
                val root = json.parseToJsonElement(res.body).jsonObject
                if (root["error"] != null) return@runCatching
                val title = root["title"]?.jsonPrimitive?.contentOrNull ?: "Video YouTube"
                val author = root["uploader"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val thumb = root["thumbnailUrl"]?.jsonPrimitive?.contentOrNull ?: "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"

                val options = mutableListOf<MediaOption>()
                // Hanya stream video+audio terpadu (videoOnly == false) agar langsung bisa diputar & diunduh dengan suara!
                root["videoStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val s = el.jsonObject
                    val videoOnly = s["videoOnly"]?.jsonPrimitive?.booleanOrNull ?: true
                    val streamUrl = s["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (!videoOnly && streamUrl.startsWith("http")) {
                        val q = s["quality"]?.jsonPrimitive?.contentOrNull ?: "MP4"
                        val fmt = s["format"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "mp4"
                        val ext = if (fmt.contains("webm")) "webm" else "mp4"
                        val size = s["contentLength"]?.jsonPrimitive?.longOrNull
                        options += MediaOption("scrapr_yt_v_$idx", "Video $q (${ext.uppercase()})", q, "VIDEO", streamUrl, formatHint = ext, fileSizeHint = size)
                    }
                }
                root["audioStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val s = el.jsonObject
                    val streamUrl = s["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    if (streamUrl.startsWith("http")) {
                        val bitrate = s["bitrate"]?.jsonPrimitive?.longOrNull
                        val kbps = bitrate?.let { "${it / 1000}kbps" } ?: "Audio"
                        val fmt = s["format"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "m4a"
                        val ext = if (fmt.contains("webm") || fmt.contains("opus")) "webm" else "m4a"
                        val size = s["contentLength"]?.jsonPrimitive?.longOrNull
                        options += MediaOption("scrapr_yt_a_$idx", "Audio Asli ($kbps ${ext.uppercase()})", kbps, "MP3", streamUrl, isAudio = true, formatHint = ext, fileSizeHint = size)
                    }
                }
                if (options.any { it.type == "VIDEO" }) {
                    return ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = "https://www.youtube.com/watch?v=$ytId",
                        options = options.distinctBy { it.url },
                        serverUsed = "4",
                        sourceProvider = "Scrapr • Piped",
                    )
                } else if (options.isNotEmpty() && audioOnlyBackup == null) {
                    audioOnlyBackup = ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = "https://www.youtube.com/watch?v=$ytId",
                        options = options.distinctBy { it.url },
                        serverUsed = "4",
                        sourceProvider = "Scrapr • Piped",
                    )
                }
            }
        }
        // Fallback Invidious multi-node jika Piped penuh atau belum menghasilkan Video
        val invResult = runCatching {
            aixiFallback.scrapeYouTube(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Invidious")
        }.getOrNull()
        if (invResult != null && invResult.options.any { it.type == "VIDEO" }) {
            val merged = (invResult.options + (audioOnlyBackup?.options ?: emptyList())).distinctBy { it.url }
            return invResult.copy(options = merged)
        }
        return invResult ?: audioOnlyBackup ?: SocialVideoScrapers(http).scrapeYouTube(url, "ytmp3mobi")
            .copy(serverUsed = "4", sourceProvider = "Scrapr • ytmp3.mobi")
    }

    // lib/instagram/embed + fastdl
    private suspend fun scrapeInstagram(url: String): ScrapeResult {
        return runCatching {
            SocialVideoScrapers(http).scrapeInstagram(url, "2").copy(serverUsed = "4", sourceProvider = "Scrapr • FastDL/Embed")
        }.getOrElse {
            aixiFallback.scrapeInstagram(url).copy(serverUsed = "4", sourceProvider = "Scrapr • DownReels")
        }
    }

    // lib/twitter/vxtwitter -> fxtwitter
    private suspend fun scrapeTwitter(url: String): ScrapeResult {
        val statusMatch = Regex("""(?:twitter|x)\.com/([^/]+)/status/(\d+)""").find(url)
        if (statusMatch != null) {
            val user = statusMatch.groupValues[1]
            val id = statusMatch.groupValues[2]
            runCatching {
                val res = http.getString("https://api.vxtwitter.com/$user/status/$id", mapOf("Accept" to "application/json"), timeoutSec = 10)
                if (res.isSuccessful) {
                    val root = json.parseToJsonElement(res.body).jsonObject
                    val text = root["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val author = root["user_name"]?.jsonPrimitive?.contentOrNull ?: user
                    val options = mutableListOf<MediaOption>()
                    val carousel = mutableListOf<String>()
                    var thumb: String? = null

                    root["media_extended"]?.jsonArray?.forEachIndexed { idx, el ->
                        val m = el.jsonObject
                        val mUrl = m["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                        val mType = m["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val mThumb = m["thumbnail_url"]?.jsonPrimitive?.contentOrNull
                        if (thumb == null) thumb = mThumb ?: mUrl
                        if (mType == "video" || mType == "gif" || mUrl.contains(".mp4")) {
                            options += MediaOption("scrapr_tw_v_$idx", "Video X Ori ${idx + 1}", "Ori MP4", "VIDEO", mUrl, formatHint = "mp4")
                        } else {
                            carousel += mUrl
                            options += MediaOption("scrapr_tw_i_$idx", "Foto Ori ${idx + 1}", "Ori", "IMAGE", mUrl, formatHint = "jpg")
                        }
                    }
                    if (options.isNotEmpty()) {
                        return ScrapeResult(
                            platform = "X / Twitter",
                            title = text.take(65).ifBlank { "Postingan X oleh $author" },
                            author = author,
                            caption = text,
                            thumbnail = thumb,
                            sourceUrl = url,
                            options = options.distinctBy { it.url },
                            carouselImages = carousel.distinct(),
                            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
                            serverUsed = "4",
                            sourceProvider = "Scrapr • VXTwitter",
                        )
                    }
                }
            }
        }
        return SocialVideoScrapers(http).scrapeTwitter(url, "1").copy(serverUsed = "4", sourceProvider = "Scrapr • FxTwitter")
    }

    // lib/facebook/snapsave
    private suspend fun scrapeFacebook(url: String): ScrapeResult {
        return SocialVideoScrapers(http).scrapeFacebook(url).copy(serverUsed = "4", sourceProvider = "Scrapr • SnapSave")
    }

    // lib/pinterest/direct
    private suspend fun scrapePinterest(url: String): ScrapeResult {
        return SocialVideoScrapers(http).scrapePinterest(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Pin Ori")
    }

    // lib/reddit/json (resmi Reddit .json tanpa perantara HTML rapuh)
    private suspend fun scrapeReddit(url: String): ScrapeResult {
        val clean = url.substringBefore('?').trimEnd('/')
        val jsonUrl = "$clean.json?raw_json=1"
        runCatching {
            val res = http.getString(jsonUrl, mapOf("Accept" to "application/json", "User-Agent" to "Alisa-Android/5.0"), timeoutSec = 10)
            if (res.isSuccessful) {
                val arr = json.parseToJsonElement(res.body).jsonArray
                val post = arr.firstOrNull()?.jsonObject?.get("data")?.jsonObject
                    ?.get("children")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("data")?.jsonObject
                if (post != null) {
                    val title = post["title"]?.jsonPrimitive?.contentOrNull ?: "Media Reddit"
                    val author = post["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val thumb = post["thumbnail"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                    val options = mutableListOf<MediaOption>()
                    val carousel = mutableListOf<String>()

                    val redditVid = post["secure_media"]?.jsonObject?.get("reddit_video")?.jsonObject
                        ?: post["media"]?.jsonObject?.get("reddit_video")?.jsonObject
                    redditVid?.get("fallback_url")?.jsonPrimitive?.contentOrNull?.let { vUrl ->
                        val h = redditVid["height"]?.jsonPrimitive?.intOrNull
                        val q = if (h != null) "${h}p" else "Ori MP4"
                        options += MediaOption("scrapr_rd_v", "Video Reddit ($q)", q, "VIDEO", vUrl, formatHint = "mp4")
                    }

                    post["media_metadata"]?.jsonObject?.entries?.forEachIndexed { idx, (_, v) ->
                        val imgUrl = v.jsonObject["s"]?.jsonObject?.get("u")?.jsonPrimitive?.contentOrNull
                            ?.replace("&amp;", "&")
                        if (!imgUrl.isNullOrBlank()) {
                            carousel += imgUrl
                            options += MediaOption("scrapr_rd_g_$idx", "Foto Galeri ${idx + 1}", "Ori", "IMAGE", imgUrl, formatHint = "jpg")
                        }
                    }

                    val directUrl = post["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull
                    if (options.isEmpty() && directUrl != null && Regex("""\.(jpg|jpeg|png|webp|gif|mp4)(\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(directUrl)) {
                        val isVid = directUrl.contains(".mp4", ignoreCase = true)
                        if (!isVid) carousel += directUrl
                        options += MediaOption(
                            "scrapr_rd_d",
                            if (isVid) "Video Reddit Ori" else "Gambar Reddit Ori",
                            "Ori",
                            if (isVid) "VIDEO" else "IMAGE",
                            directUrl,
                            formatHint = if (isVid) "mp4" else "jpg",
                        )
                    }

                    if (options.isNotEmpty()) {
                        return ScrapeResult(
                            platform = "Reddit",
                            title = title,
                            author = author,
                            thumbnail = thumb ?: carousel.firstOrNull(),
                            sourceUrl = url,
                            options = options.distinctBy { it.url },
                            carouselImages = carousel.distinct(),
                            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
                            serverUsed = "4",
                            sourceProvider = "Scrapr • Reddit JSON",
                        )
                    }
                }
            }
        }
        return aixiFallback.scrapeReddit(url).copy(serverUsed = "4", sourceProvider = "Scrapr • RapidSave")
    }

    private suspend fun scrapeSoundCloud(url: String): ScrapeResult {
        return aixiFallback.scrapeSoundCloud(url).copy(serverUsed = "4", sourceProvider = "Scrapr • Klickaud")
    }

    private suspend fun scrapeBandcamp(url: String): ScrapeResult {
        return AudioAndImageScrapers(http).scrapeBandcamp(url).copy(serverUsed = "4", sourceProvider = "Scrapr • BCBits")
    }

    private suspend fun scrapeBilibili(url: String): ScrapeResult {
        return SocialVideoScrapers(http).scrapeBilibili(url).copy(serverUsed = "4", sourceProvider = "Scrapr • BiliAPI")
    }

    private fun extractYouTubeId(url: String): String? =
        Regex("""(?:youtube\.com/(?:watch\?v=|shorts/|embed/|live/)|youtu\.be/)([a-zA-Z0-9_-]{11})""").find(url)?.groupValues?.getOrNull(1)
}
