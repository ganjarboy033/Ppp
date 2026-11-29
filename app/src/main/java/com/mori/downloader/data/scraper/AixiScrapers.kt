package com.mori.downloader.data.scraper

import android.util.Base64
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AixiScrapers(private val http: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    // 1. TikTok (Aixi: SnapTik AES Challenge -> SSSTik fallback)
    suspend fun scrapeTikTok(rawUrl: String): ScrapeResult {
        val url = if (rawUrl.contains("vt.tiktok.com") || rawUrl.contains("vm.tiktok.com") || rawUrl.contains("tt.site")) {
            http.resolveRedirectUrl(rawUrl)
        } else rawUrl
        return runCatching { scrapeSnapTik(url) }
            .recoverCatching { scrapeSssTik(url) }
            .getOrThrow()
    }

    private suspend fun scrapeSnapTik(url: String): ScrapeResult {
        val headers = mapOf(
            "Referer" to "https://snaptik.app/",
            "Origin" to "https://snaptik.app",
            "X-Requested-With" to "XMLHttpRequest",
        )
        val tokenRes = http.postJson("https://snaptik.app/api/token", "{}", headers)
        val tokenObj = json.parseToJsonElement(tokenRes.body).jsonObject
        val id = tokenObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val p = tokenObj["p"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (id.isBlank() || p.isBlank()) error("Gagal mengambil token SnapTik")

        val keySource = "sn4pt1k_v3r1fy2026:$id"
        val key = MessageDigest.getInstance("SHA-256").digest(keySource.toByteArray(Charsets.UTF_8))
        val rawBytes = Base64.decode(p, Base64.DEFAULT)
        val iv = rawBytes.copyOfRange(0, 16)
        val cipherBytes = rawBytes.copyOfRange(16, rawBytes.size)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val chJson = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        val ch = json.parseToJsonElement(chJson).jsonObject

        val t = ch["t"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val answer: Long = when (t) {
            "b" -> (((ch["a"]?.jsonPrimitive?.intOrNull ?: 0) xor (ch["b"]?.jsonPrimitive?.intOrNull ?: 0)) shr (ch["s"]?.jsonPrimitive?.intOrNull ?: 0) and 255).toLong()
            "r" -> (ch["n"]?.jsonArray?.sumOf { it.jsonPrimitive.intOrNull ?: 0 } ?: 0) * 2L + 1L
            "c" -> {
                val w = ch["w"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val idx = (ch["i"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, (w.length - 1).coerceAtLeast(0))
                val m = ch["m"]?.jsonPrimitive?.intOrNull ?: 1
                (w.getOrNull(idx)?.code ?: 0).toLong() * m.toLong()
            }
            "m" -> (((ch["a"]?.jsonPrimitive?.intOrNull ?: 0) + (ch["b"]?.jsonPrimitive?.intOrNull ?: 0)) % 100).toLong() * (ch["c"]?.jsonPrimitive?.intOrNull ?: 1).toLong()
            "n" -> {
                val a = (ch["a"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                val b = (ch["b"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                val c = (ch["c"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                a * b + b * c + c * a - a
            }
            else -> error("Tipe tantangan SnapTik tidak dikenal: $t")
        }
        val eVal = ch["_e"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val hVal = ch["_h"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val xVerify = "$id:$answer:$eVal:$hVal"

        val extRes = http.getString(
            "https://snaptik.app/api/extract?url=${URLEncoder.encode(url, "UTF-8")}",
            headers + ("X-Verify" to xVerify),
        )
        val extObj = json.parseToJsonElement(extRes.body).jsonObject
        val data = extObj["data"]?.jsonObject ?: error("SnapTik tidak mengembalikan data video")
        val title = data["title"]?.jsonPrimitive?.contentOrNull ?: "Video TikTok"
        val thumb = data["thumbnail"]?.jsonPrimitive?.contentOrNull
        val options = mutableListOf<MediaOption>()
        data["hdDownloadUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { hd ->
            val abs = if (hd.startsWith("http")) hd else "https://snaptik.app$hd"
            options += MediaOption("aixi_tt_hd", "MP4 HD (Tanpa Watermark)", "HD", "VIDEO", abs, formatHint = "mp4")
        }
        data["downloadUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { dl ->
            options += MediaOption("aixi_tt_sd", "MP4 Normal", "Normal", "VIDEO", dl, formatHint = "mp4")
        }
        if (options.isEmpty()) error("Link video SnapTik kosong")
        return ScrapeResult(
            platform = "TikTok",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            serverUsed = "3",
        )
    }

    private suspend fun scrapeSssTik(url: String): ScrapeResult {
        val home = http.getString("https://ssstik.io/en", mapOf("Referer" to "https://ssstik.io/"))
        val tokenMatch = Regex("s_tt\\s*=\\s*['\"]([a-zA-Z0-9_-]+)['\"]").find(home.body)
        val tt = tokenMatch?.groupValues?.getOrNull(1) ?: "aHR0cHM6"
        val postRes = http.postForm(
            "https://ssstik.io/abc?url=dl",
            mapOf("id" to url, "locale" to "en", "tt" to tt),
            mapOf(
                "Referer" to "https://ssstik.io/en",
                "Origin" to "https://ssstik.io",
                "HX-Request" to "true",
                "HX-Target" to "target",
            ),
        )
        val doc = Jsoup.parse(postRes.body)
        val title = doc.select("p.maintext, h2").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Konten TikTok" }
        val author = doc.select("h2").firstOrNull()?.text()?.trim().orEmpty()
        val thumb = doc.select("img.result_author").attr("src").ifBlank { null }
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()

        doc.select("a.slide, a.download_slide").forEachIndexed { idx, el ->
            val href = el.attr("href")
            if (href.startsWith("http")) {
                carousel += href
                options += MediaOption("aixi_sss_img_$idx", "Foto ${idx + 1}", "Asli", "IMAGE", href, formatHint = "jpg")
            }
        }
        doc.select("a").forEachIndexed { idx, el ->
            val href = el.attr("href")
            val text = el.text().lowercase()
            if (href.startsWith("http") && !href.contains("ssstik.io") && !href.contains("snaptik")) {
                when {
                    el.hasClass("music") || text.contains("mp3") || text.contains("music") ->
                        options += MediaOption("aixi_sss_mp3_$idx", "Audio MP3", "MP3", "MP3", href, isAudio = true, formatHint = "mp3")
                    el.hasClass("without_watermark") || text.contains("without watermark") || el.hasClass("pure-button") ->
                        options += MediaOption("aixi_sss_vid_$idx", "MP4 Tanpa Watermark", "HD", "VIDEO", href, formatHint = "mp4")
                }
            }
        }
        if (options.isEmpty()) error("SSSTik tidak menemukan media")
        return ScrapeResult(
            platform = "TikTok",
            title = title,
            author = author,
            thumbnail = thumb,
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
            serverUsed = "3",
        )
    }

    // 2. Instagram (Aixi: DownReels api.zoraahub.com)
    suspend fun scrapeInstagram(url: String): ScrapeResult {
        val payload = "{\"url\":\"${url.replace("\"", "\\\"")}\"}"
        val res = http.postJson(
            "https://api.zoraahub.com/fetch.php",
            payload,
            mapOf("Origin" to "https://downreels.com", "Referer" to "https://downreels.com/"),
        )
        val obj = json.parseToJsonElement(res.body).jsonObject
        if (obj["status"]?.jsonPrimitive?.contentOrNull != "ok") {
            error(obj["message"]?.jsonPrimitive?.contentOrNull ?: "DownReels gagal memuat media Instagram")
        }
        val thumb = obj["thumbnail"]?.jsonPrimitive?.contentOrNull
        val items = (obj["videos"] ?: obj["images"])?.jsonArray.orEmpty()
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        items.forEachIndexed { idx, el ->
            val item = el.jsonObject
            val dl = item["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
            val isVid = item["isVideo"]?.jsonPrimitive?.contentOrNull == "true"
            val q = item["quality"]?.jsonPrimitive?.contentOrNull ?: "HD"
            if (isVid) {
                options += MediaOption("aixi_ig_v_$idx", "Video Instagram ($q)", q, "VIDEO", dl, formatHint = "mp4")
            } else {
                carousel += dl
                options += MediaOption("aixi_ig_i_$idx", "Foto ${idx + 1}", q, "IMAGE", dl, formatHint = "jpg")
            }
        }
        if (options.isEmpty()) error("Tidak ada media dari DownReels")
        return ScrapeResult(
            platform = "Instagram",
            title = "Media Instagram",
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
            serverUsed = "3",
        )
    }

    // 3. YouTube (Aixi: Multi-node Invidious API — Wajib prioritaskan Video + Audio nyata)
    suspend fun scrapeYouTube(url: String): ScrapeResult {
        val videoId = extractYouTubeId(url) ?: error("Tautan YouTube tidak valid")
        val instances = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://yt.chocolatemoo53.com",
            "https://invidious.tiekoetter.com",
        )
        var lastErr = "Tidak ada node Invidious yang merespons"
        var audioOnlyBackup: ScrapeResult? = null
        for (inst in instances) {
            try {
                val res = http.getString(
                    "$inst/api/v1/videos/${URLEncoder.encode(videoId, "UTF-8")}?hl=id&region=ID",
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
                val thumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                val options = mutableListOf<MediaOption>()

                data["formatStreams"]?.jsonArray?.forEachIndexed { idx, el ->
                    val st = el.jsonObject
                    val rawUrl = st["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    val streamUrl = if (rawUrl.startsWith("/")) "$inst$rawUrl" else rawUrl
                    if (streamUrl.startsWith("http")) {
                        val qLabel = st["qualityLabel"]?.jsonPrimitive?.contentOrNull ?: st["quality"]?.jsonPrimitive?.contentOrNull ?: "MP4"
                        val container = st["container"]?.jsonPrimitive?.contentOrNull ?: "mp4"
                        options += MediaOption("aixi_yt_v_$idx", "Video $qLabel (${container.uppercase()})", qLabel, "VIDEO", streamUrl, formatHint = container)
                    }
                }

                data["adaptiveFormats"]?.jsonArray?.forEachIndexed { idx, el ->
                    val af = el.jsonObject
                    val mime = af["type"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                    val rawUrl = af["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    val streamUrl = if (rawUrl.startsWith("/")) "$inst$rawUrl" else rawUrl
                    if (mime.contains("audio/") && streamUrl.startsWith("http")) {
                        val br = af["bitrate"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val container = af["container"]?.jsonPrimitive?.contentOrNull ?: "m4a"
                        val kbps = br.toLongOrNull()?.let { "${it / 1000}kbps" } ?: "Audio"
                        options += MediaOption("aixi_yt_a_$idx", "Audio ($kbps ${container.uppercase()})", kbps, "MP3", streamUrl, isAudio = true, formatHint = container)
                    }
                }

                if (options.any { it.type == "VIDEO" }) {
                    return ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = url,
                        options = options.distinctBy { it.url },
                        serverUsed = "3",
                    )
                } else if (options.isNotEmpty() && audioOnlyBackup == null) {
                    audioOnlyBackup = ScrapeResult(
                        platform = "YouTube",
                        title = title,
                        author = author,
                        thumbnail = thumb,
                        sourceUrl = url,
                        options = options.distinctBy { it.url },
                        serverUsed = "3",
                    )
                }
            } catch (e: Exception) {
                lastErr = e.message ?: "Error node Invidious"
            }
        }
        return audioOnlyBackup ?: error("Server Aixi YouTube gagal: $lastErr")
    }

    private fun extractYouTubeId(url: String): String? {
        val m = Regex("(?:youtube\\.com/(?:watch\\?v=|shorts/|embed/|live/)|youtu\\.be/)([a-zA-Z0-9_-]{11})").find(url)
        return m?.groupValues?.getOrNull(1)
    }

    // 4. Twitter / X (Aixi: Tweeload)
    suspend fun scrapeTwitter(url: String): ScrapeResult {
        val cleanUrl = url.replace(Regex("https://(fixupx|fxtwitter|vxtwitter|nitter|twitter)\\.com"), "https://x.com")
        http.getString("https://tweeload.com/en", mapOf("Referer" to "https://tweeload.com/"))
        val res = http.postForm(
            "https://tweeload.com/en/download",
            mapOf("url" to cleanUrl),
            mapOf("Referer" to "https://tweeload.com/en", "Origin" to "https://tweeload.com"),
        )
        val doc = Jsoup.parse(res.body)
        val name = doc.select(".download__item__info__user__name").firstOrNull()?.text()?.trim().orEmpty()
        val handle = doc.select(".download__item__info__user__handle").firstOrNull()?.text()?.trim().orEmpty()
        val options = mutableListOf<MediaOption>()
        doc.select(".download__item__info__actions tbody tr").forEachIndexed { idx, row ->
            val q = row.select("td").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "HD" }
            val href = row.select("a.download__item__info__actions__button").attr("href")
            if (href.startsWith("http")) {
                val isImg = href.contains("/image?")
                options += MediaOption(
                    "aixi_tw_$idx",
                    if (isImg) "Foto ($q)" else "Video ($q)",
                    q,
                    if (isImg) "IMAGE" else "VIDEO",
                    href,
                    formatHint = if (isImg) "jpg" else "mp4",
                )
            }
        }
        if (options.isEmpty()) error("Tweeload tidak menemukan media")
        return ScrapeResult(
            platform = "X / Twitter",
            title = if (name.isNotBlank()) "$name di X" else "Media X / Twitter",
            author = handle,
            sourceUrl = url,
            options = options.distinctBy { it.url },
            serverUsed = "3",
        )
    }

    // 5. Facebook (Aixi: SnapSave Decode)
    suspend fun scrapeFacebook(url: String): ScrapeResult {
        http.getString("https://snapsave.app/id", mapOf("Referer" to "https://snapsave.app/"))
        val res = http.postForm(
            "https://snapsave.app/action.php?lang=en",
            mapOf("url" to url),
            mapOf("Referer" to "https://snapsave.app/", "Origin" to "https://snapsave.app"),
        )
        val decodedHtml = SnapSaveDecoder.decodeObfuscatedHtml(res.body)
        val doc = Jsoup.parse(decodedHtml)
        val options = mutableListOf<MediaOption>()
        doc.select("table tbody tr").forEachIndexed { idx, row ->
            val q = row.select("td").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "HD" }
            val a = row.select("a[href]").firstOrNull()
            val href = a?.attr("href").orEmpty()
            if (href.startsWith("http")) {
                options += MediaOption("aixi_fb_$idx", "Facebook $q", q, "VIDEO", href, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("SnapSave Facebook tidak mengembalikan tautan")
        return ScrapeResult(
            platform = "Facebook",
            title = "Video Facebook",
            sourceUrl = url,
            options = options.distinctBy { it.url },
            serverUsed = "3",
        )
    }

    // 6. Pinterest (Aixi: PinDown Crypto Challenge)
    suspend fun scrapePinterest(url: String): ScrapeResult {
        val resolved = if (url.contains("pin.it")) http.resolveRedirectUrl(url) else url
        val home = http.getString("https://pindown.io/", mapOf("Referer" to "https://pindown.io/"))
        val seedMatch = Regex("seedParts\\s*[:=]\\s*\\[(.*?)]").find(home.body)
        val seedJoined = seedMatch?.groupValues?.getOrNull(1)
            ?.let { Regex("['\"]([^'\"]+)['\"]").findAll(it).joinToString("") { m -> m.groupValues[1] } }
            ?: ""

        val tokRes = http.postJson(
            "https://pindown.io/api/token",
            "{}",
            mapOf("Referer" to "https://pindown.io/", "Origin" to "https://pindown.io", "X-Requested-With" to "XMLHttpRequest"),
        )
        val tokObj = json.parseToJsonElement(tokRes.body).jsonObject
        val id = tokObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val p = tokObj["p"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (id.isBlank() || p.isBlank()) error("Token PinDown gagal diambil")

        val key = MessageDigest.getInstance("SHA-256").digest("$seedJoined:$id".toByteArray(Charsets.UTF_8))
        val rawBytes = Base64.decode(p, Base64.DEFAULT)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(rawBytes.copyOfRange(0, 16)))
        val ch = json.parseToJsonElement(String(cipher.doFinal(rawBytes.copyOfRange(16, rawBytes.size)), Charsets.UTF_8)).jsonObject
        val ans: Long = when (ch["t"]?.jsonPrimitive?.contentOrNull) {
            "r" -> (ch["n"]?.jsonArray?.sumOf { it.jsonPrimitive.intOrNull ?: 0 } ?: 0) * 2L + 1L
            "b" -> (((ch["a"]?.jsonPrimitive?.intOrNull ?: 0) xor (ch["b"]?.jsonPrimitive?.intOrNull ?: 0)) shr (ch["shift"]?.jsonPrimitive?.intOrNull ?: 0) and 255).toLong()
            "c" -> {
                val word = ch["word"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val idx = (ch["index"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, (word.length - 1).coerceAtLeast(0))
                (word.getOrNull(idx)?.code ?: 0).toLong() * (ch["multiplier"]?.jsonPrimitive?.intOrNull ?: 1).toLong()
            }
            "m" -> (((ch["a"]?.jsonPrimitive?.intOrNull ?: 0) + (ch["b"]?.jsonPrimitive?.intOrNull ?: 0)) % 100).toLong() * (ch["multiplier"]?.jsonPrimitive?.intOrNull ?: 1).toLong()
            "n" -> {
                val a = (ch["a"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                val b = (ch["b"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                val c = (ch["c"]?.jsonPrimitive?.intOrNull ?: 0).toLong()
                a * b + b * c + c * a - a
            }
            else -> error("Tantangan PinDown tidak dikenal")
        }
        val verify = "$id:$ans:${ch["_e"]?.jsonPrimitive?.contentOrNull.orEmpty()}:${ch["_h"]?.jsonPrimitive?.contentOrNull.orEmpty()}"
        val actRes = http.postForm(
            "https://pindown.io/action",
            mapOf("url" to resolved, "lang" to "en"),
            mapOf("X-Verify" to verify, "X-Requested-With" to "XMLHttpRequest", "Referer" to "https://pindown.io/"),
        )
        val actObj = json.parseToJsonElement(actRes.body).jsonObject
        val html = actObj["html"]?.jsonPrimitive?.contentOrNull ?: error("PinDown HTML kosong")
        val doc = Jsoup.parse(html)
        val options = mutableListOf<MediaOption>()
        doc.select("a[href^='http']").forEachIndexed { idx, a ->
            val href = a.attr("href")
            if (!href.contains("pindown.io")) {
                val isVid = href.contains(".mp4") || a.text().contains("video", ignoreCase = true)
                options += MediaOption(
                    "aixi_pin_$idx",
                    if (isVid) "Video Pinterest" else "Gambar Pinterest",
                    if (isVid) "HD Video" else "Asli",
                    if (isVid) "VIDEO" else "IMAGE",
                    href,
                    formatHint = if (isVid) "mp4" else "jpg",
                )
            }
        }
        if (options.isEmpty()) error("Tidak ada media Pinterest")
        return ScrapeResult(
            platform = "Pinterest",
            title = doc.select("h2, .title, p").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Media Pinterest" },
            sourceUrl = resolved,
            options = options.distinctBy { it.url },
            serverUsed = "3",
        )
    }

    // 7. Spotify (Aixi: Spotmate CSRF -> API)
    suspend fun scrapeSpotify(url: String): ScrapeResult {
        val home = http.getString("https://spotmate.online/en1", mapOf("Referer" to "https://spotmate.online/"))
        val doc = Jsoup.parse(home.body)
        val csrf = doc.select("meta[name=csrf-token]").attr("content")
        if (csrf.isBlank()) error("Token CSRF Spotmate tidak ditemukan")
        val headers = mapOf(
            "X-CSRF-TOKEN" to csrf,
            "Referer" to "https://spotmate.online/en1",
            "Origin" to "https://spotmate.online",
            "X-Requested-With" to "XMLHttpRequest",
        )
        val metaRes = http.postJson("https://spotmate.online/getTrackData", "{\"spotify_url\":\"$url\"}", headers)
        val metaObj = json.parseToJsonElement(metaRes.body).jsonObject
        val name = metaObj["name"]?.jsonPrimitive?.contentOrNull ?: "Lagu Spotify"
        val artist = metaObj["artists"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }?.joinToString(", ").orEmpty()
        val thumb = metaObj["album"]?.jsonObject?.get("images")?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull

        val convRes = http.postJson("https://spotmate.online/convert", "{\"urls\":\"$url\"}", headers)
        val convObj = json.parseToJsonElement(convRes.body).jsonObject
        val dlUrl = convObj["url"]?.jsonPrimitive?.contentOrNull ?: error("Gagal mengonversi lagu Spotify")

        val options = mutableListOf(MediaOption("aixi_sp_mp3", "Audio MP3", "320kbps", "MP3", dlUrl, isAudio = true, formatHint = "mp3"))
        if (!thumb.isNullOrBlank()) {
            options += MediaOption("aixi_sp_cov", "Sampul Album HD", "Cover", "IMAGE", thumb, formatHint = "jpg")
        }
        return ScrapeResult(
            platform = "Spotify",
            title = if (artist.isNotBlank()) "$artist - $name" else name,
            author = artist,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            serverUsed = "3",
        )
    }

    // 8. SoundCloud (Aixi: Klickaud CSRF + Direct / Worker SSE)
    suspend fun scrapeSoundCloud(url: String): ScrapeResult {
        val tokenRes = http.getString(
            "https://www.klickaud.org/csrf-token-endpoint.php",
            mapOf("Referer" to "https://www.klickaud.org/en17/", "Accept" to "application/json"),
        )
        val tokenObj = json.parseToJsonElement(tokenRes.body).jsonObject
        val csrf = tokenObj["csrf_token"]?.jsonPrimitive?.contentOrNull ?: error("Token CSRF Klickaud gagal")
        val postRes = http.postForm(
            "https://www.klickaud.org/download.php",
            mapOf("value" to url, "csrf_token" to csrf),
            mapOf("Referer" to "https://www.klickaud.org/en17/", "Origin" to "https://www.klickaud.org"),
        )
        val html = postRes.body
        val dlMode = Regex("downloadMode\\s*=\\s*[\"']([^\"']+)[\"']").find(html)?.groupValues?.getOrNull(1).orEmpty()
        val directUrl = Regex("directDownloadUrl\\s*=\\s*[\"']([^\"']*)[\"']").find(html)?.groupValues?.getOrNull(1).orEmpty()
        val defName = Regex("defaultFileName\\s*=\\s*[\"']([^\"']+)[\"']").find(html)?.groupValues?.getOrNull(1) ?: "SoundCloud Track"
        val sseGrant = Regex("sseGrant\\s*=\\s*[\"']([^\"']+)[\"']").find(html)?.groupValues?.getOrNull(1).orEmpty()

        val cleanTitle = defName.replace(Regex("(_KLICKAUD|_forhub_soundcloud_to_mp3)?\\.mp3$", RegexOption.IGNORE_CASE), "").replace('_', ' ').trim()

        if (dlMode == "direct" && directUrl.startsWith("http")) {
            return ScrapeResult(
                platform = "SoundCloud",
                title = cleanTitle.ifBlank { "Lagu SoundCloud" },
                sourceUrl = url,
                options = listOf(MediaOption("aixi_sc_dl", "MP3 (128kbps)", "128kbps", "MP3", directUrl, isAudio = true, formatHint = "mp3")),
                serverUsed = "3",
            )
        }
        if (sseGrant.isBlank()) error("Klickaud tidak mengembalikan tautan SoundCloud")
        val capRes = http.postJson(
            "https://www.klickaud.org/sse_capability.php",
            "{\"grant\":\"$sseGrant\",\"url\":\"$url\"}",
            mapOf("Referer" to "https://www.klickaud.org/download.php", "Origin" to "https://www.klickaud.org"),
        )
        val cap = json.parseToJsonElement(capRes.body).jsonObject["capability"]?.jsonPrimitive?.contentOrNull
            ?: error("Otorisasi Klickaud SSE gagal")

        val sseUrl = "https://www.klickaud.org/worker_sse.php?url=${URLEncoder.encode(url, "UTF-8")}&cap=${URLEncoder.encode(cap, "UTF-8")}"
        val req = Request.Builder().url(sseUrl)
            .header("Referer", "https://www.klickaud.org/download.php")
            .header("Accept", "text/event-stream")
            .build()
        var resolvedUrl = ""
        var resolvedTitle = cleanTitle
        http.executeRaw(req).use { resp ->
            val reader = resp.body?.charStream()?.buffered() ?: error("Stream Klickaud kosong")
            var isReadyLine = false
            while (true) {
                val line = reader.readLine() ?: break
                if (line.trim() == "event: ready") {
                    isReadyLine = true
                } else if (isReadyLine && line.startsWith("data:")) {
                    val dataStr = line.removePrefix("data:").trim()
                    val obj = json.parseToJsonElement(dataStr).jsonObject
                    resolvedUrl = obj["download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    obj["file_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { resolvedTitle = it }
                    break
                } else if (line.trim() == "event: failed") {
                    error("Worker Klickaud gagal memproses lagu")
                }
            }
        }
        if (resolvedUrl.isBlank()) error("Tautan MP3 SoundCloud tidak ditemukan")
        return ScrapeResult(
            platform = "SoundCloud",
            title = resolvedTitle.ifBlank { "Lagu SoundCloud" },
            sourceUrl = url,
            options = listOf(MediaOption("aixi_sc_sse", "MP3 (128kbps)", "128kbps", "MP3", resolvedUrl, isAudio = true, formatHint = "mp3")),
            serverUsed = "3",
        )
    }

    // 9. Threads (Aixi: Threadster + Base64 token decode)
    suspend fun scrapeThreads(url: String): ScrapeResult {
        val headers = mapOf("Origin" to "https://threadster.app", "Referer" to "https://threadster.app/")
        http.getString("https://threadster.app/", headers)
        val res = http.postForm("https://threadster.app/download", mapOf("url" to url), headers)
        val doc = Jsoup.parse(res.body)
        val options = mutableListOf<MediaOption>()
        val carousel = mutableListOf<String>()
        doc.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href")
            if (href.contains("token=") || href.contains("acxcdn.com")) {
                var finalUrl = href
                runCatching {
                    val token = URI(href).query?.split("&")?.firstOrNull { it.startsWith("token=") }?.removePrefix("token=")
                    val payloadPart = token?.split('.')?.getOrNull(1)
                    if (!payloadPart.isNullOrBlank()) {
                        val decoded = String(Base64.decode(payloadPart, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
                        val obj = json.parseToJsonElement(decoded).jsonObject
                        obj["url"]?.jsonPrimitive?.contentOrNull?.let { finalUrl = it }
                    }
                }
                val isImg = finalUrl.lowercase().let { it.contains(".jpg") || it.contains(".jpeg") || it.contains(".png") || it.contains(".webp") }
                if (isImg) {
                    carousel += finalUrl
                    options += MediaOption("aixi_th_$idx", "Foto ${idx + 1}", "HD", "IMAGE", finalUrl, formatHint = "jpg")
                } else {
                    options += MediaOption("aixi_th_$idx", "Video Threads", "HD", "VIDEO", finalUrl, formatHint = "mp4")
                }
            }
        }
        if (options.isEmpty()) error("Threadster tidak menemukan media")
        return ScrapeResult(
            platform = "Threads",
            title = "Media Threads",
            sourceUrl = url,
            options = options.distinctBy { it.url },
            carouselImages = carousel.distinct(),
            isPhotoPost = carousel.isNotEmpty() && options.none { it.type == "VIDEO" },
            serverUsed = "3",
        )
    }

    // 10. Reddit (Aixi: RapidSave)
    suspend fun scrapeReddit(url: String): ScrapeResult {
        val targetUrl = if (url.contains("/s/")) http.resolveRedirectUrl(url) else url
        val res = http.getString(
            "https://rapidsave.com/info?url=${URLEncoder.encode(targetUrl, "UTF-8")}",
            mapOf("Referer" to "https://rapidsave.com/"),
        )
        val doc = Jsoup.parse(res.body)
        val dlBtn = doc.select("a.downloadbutton, a[href*='rapidsave.com/download.php']").firstOrNull()?.attr("href")
            ?.replace("&amp;", "&")
            ?: error("RapidSave tidak menemukan tautan video Reddit")
        val title = doc.select("p.text-center, h2, strong").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Video Reddit" }
        val thumb = doc.select("img[src*='thumbs.rapidsave.com']").firstOrNull()?.attr("src")
        val options = mutableListOf(MediaOption("aixi_rd_v", "Video HD + Audio", "HD", "VIDEO", dlBtn, formatHint = "mp4"))
        val audioParam = Regex("audio_url=([^&]+)").find(dlBtn)?.groupValues?.getOrNull(1)
        if (!audioParam.isNullOrBlank()) {
            val decodedAudio = URLDecoder.decode(audioParam, "UTF-8")
            if (decodedAudio.startsWith("http")) {
                options += MediaOption("aixi_rd_a", "Trek Audio Terpisah", "Audio", "MP3", decodedAudio, isAudio = true, formatHint = "mp4")
            }
        }
        return ScrapeResult(
            platform = "Reddit",
            title = title,
            thumbnail = thumb,
            sourceUrl = targetUrl,
            options = options,
            serverUsed = "3",
        )
    }

    // 11. TeraBox (Aixi: Sechno API)
    suspend fun scrapeTeraBox(url: String): ScrapeResult {
        val res = http.postJson(
            "https://sechno.com/api/terabox",
            "{\"url\":\"${url.replace("\"", "\\\"")}\"}",
            mapOf("Referer" to "https://sechno.com/tools/terabox-downloader"),
        )
        val data = json.parseToJsonElement(res.body).jsonObject
        if (data["success"]?.jsonPrimitive?.contentOrNull != "true") {
            error(data["error"]?.jsonPrimitive?.contentOrNull ?: "Sechno gagal memproses TeraBox")
        }
        val title = data["title"]?.jsonPrimitive?.contentOrNull ?: "Berkas TeraBox"
        val files = data["files"]?.jsonArray.orEmpty()
        val options = mutableListOf<MediaOption>()
        var thumb: String? = null
        files.forEachIndexed { idx, el ->
            val f = el.jsonObject
            if (f["isDir"]?.jsonPrimitive?.contentOrNull == "true") return@forEachIndexed
            val fname = f["filename"]?.jsonPrimitive?.contentOrNull ?: "Berkas ${idx + 1}"
            val sizeFmt = f["sizeFormatted"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (thumb == null) thumb = f["thumbUrl"]?.jsonPrimitive?.contentOrNull
            f["downloadUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { dl ->
                options += MediaOption("aixi_tb_d_$idx", "$fname ($sizeFmt)", "Unduh Langsung", "VIDEO", dl, formatHint = "mp4")
            }
            f["streamUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { st ->
                options += MediaOption("aixi_tb_s_$idx", "$fname (Stream)", "Stream Cepat", "VIDEO", st, formatHint = "mp4")
            }
        }
        if (options.isEmpty()) error("Tidak ada berkas di tautan TeraBox")
        return ScrapeResult(
            platform = "TeraBox",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            serverUsed = "3",
        )
    }

    // 12. Apple Music (Aixi: AplMate)
    suspend fun scrapeAppleMusic(url: String): ScrapeResult {
        val headers = mapOf("Referer" to "https://aplmate.com/", "Origin" to "https://aplmate.com", "X-Requested-With" to "XMLHttpRequest")
        http.getString("https://aplmate.com/", mapOf("Referer" to "https://aplmate.com/"))
        val ver = http.postForm("https://aplmate.com/action/userverify", mapOf("url" to url), headers)
        val verObj = json.parseToJsonElement(ver.body).jsonObject
        val token = verObj["token"]?.jsonPrimitive?.contentOrNull ?: error("Token verifikasi AplMate gagal")
        val act = http.postForm("https://aplmate.com/action", mapOf("url" to url, "cf-turnstile-response" to token), headers)
        val actObj = json.parseToJsonElement(act.body).jsonObject
        var finalHtml = actObj["html"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val doc1 = Jsoup.parse(finalHtml)
        val form2 = doc1.select("form[name=submitapurl]").firstOrNull()
        if (form2 != null) {
            val formParams = mutableMapOf<String, String>()
            form2.select("input[name]").forEach { inp -> formParams[inp.attr("name")] = inp.attr("value") }
            val r4 = runCatching { http.postForm("https://aplmate.com/action/track", formParams, headers) }.getOrNull()
            if (r4 != null && r4.isSuccessful) {
                runCatching {
                    val j4 = json.parseToJsonElement(r4.body).jsonObject
                    j4["data"]?.jsonPrimitive?.contentOrNull?.let { finalHtml = it }
                }
            }
        }
        val doc2 = Jsoup.parse(finalHtml)
        val title = doc2.select(".hover-underline, h3").firstOrNull()?.text()?.trim().orEmpty().ifBlank { "Lagu Apple Music" }
        val thumb = doc2.select("img").firstOrNull()?.attr("src")?.takeIf { it.startsWith("http") }
        val options = mutableListOf<MediaOption>()
        doc2.select("a[href]").forEachIndexed { idx, a ->
            val href = a.attr("href")
            if (href.contains("/dl?token=") || a.hasClass("abutton")) {
                if (href.contains("ko-fi.com") || href.contains("premium")) return@forEachIndexed
                val abs = if (href.startsWith("http")) href else "https://aplmate.com$href"
                options += MediaOption("aixi_am_$idx", a.text().ifBlank { "Audio MP3" }, "MP3", "MP3", abs, isAudio = true, formatHint = "mp3")
            }
        }
        if (options.isEmpty() && !thumb.isNullOrBlank()) {
            options += MediaOption("aixi_am_cov", "Sampul HD", "Cover", "IMAGE", thumb, formatHint = "jpg")
        }
        if (options.isEmpty()) error("AplMate tidak menemukan media Apple Music")
        return ScrapeResult(
            platform = "Apple Music",
            title = title,
            thumbnail = thumb,
            sourceUrl = url,
            options = options,
            serverUsed = "3",
        )
    }

    // 13. Bandcamp (Aixi: BandcampDownloader)
    suspend fun scrapeBandcamp(url: String): ScrapeResult {
        val headers = mapOf("Referer" to "https://bandcampdownloader.app/", "Origin" to "https://bandcampdownloader.app")
        val home = http.getString("https://bandcampdownloader.app/", headers)
        val doc = Jsoup.parse(home.body)
        val hidden = doc.select("form[name=submitbcurl] input[type=hidden]").firstOrNull()
        val csrfName = hidden?.attr("name").orEmpty()
        val csrfVal = hidden?.attr("value").orEmpty()
        if (csrfName.isBlank()) error("Token CSRF BandcampDownloader tidak ditemukan")
        val actRes = http.postForm("https://bandcampdownloader.app/action", mapOf("url" to url, csrfName to csrfVal), headers)
        val actObj = json.parseToJsonElement(actRes.body).jsonObject
        val html = actObj["html"]?.jsonPrimitive?.contentOrNull ?: error("BandcampDownloader gagal")
        val doc2 = Jsoup.parse(html)
        val forms = doc2.select("form[name=submitapurl]")
        if (forms.isEmpty()) error("Tidak ada trek Bandcamp ditemukan")

        val options = mutableListOf<MediaOption>()
        var mainTitle = "Lagu Bandcamp"
        var cover: String? = null
        forms.take(5).forEachIndexed { idx, f ->
            val dataVal = f.select("input[name=data]").attr("value")
            val baseVal = f.select("input[name=base]").attr("value")
            val tokVal = f.select("input[name=token]").attr("value")
            val meta = runCatching {
                val decoded = String(Base64.decode(dataVal, Base64.DEFAULT), Charsets.UTF_8)
                json.parseToJsonElement(decoded).jsonObject
            }.getOrNull()
            val trackName = meta?.get("name")?.jsonPrimitive?.contentOrNull ?: "Trek ${idx + 1}"
            if (idx == 0) {
                mainTitle = meta?.get("album")?.jsonPrimitive?.contentOrNull ?: trackName
                cover = meta?.get("cover")?.jsonPrimitive?.contentOrNull
            }
            val r3 = runCatching {
                http.postForm(
                    "https://bandcampdownloader.app/action/track",
                    mapOf("data" to dataVal, "base" to baseVal, "token" to tokVal, "type" to "320"),
                    headers,
                )
            }.getOrNull()
            if (r3 != null && r3.isSuccessful) {
                val j3 = runCatching { json.parseToJsonElement(r3.body).jsonObject }.getOrNull()
                val dlHtml = j3?.get("data")?.jsonPrimitive?.contentOrNull.orEmpty()
                Jsoup.parse(dlHtml).select("a.abutton").forEachIndexed { jIdx, a ->
                    val href = a.attr("href")
                    if (href.contains("/dl?token=")) {
                        options += MediaOption(
                            "aixi_bc_${idx}_$jIdx",
                            "$trackName (${a.text().trim()})",
                            "320kbps",
                            "MP3",
                            "https://bandcampdownloader.app$href",
                            isAudio = true,
                            formatHint = "mp3",
                        )
                    }
                }
            }
        }
        if (options.isEmpty()) error("Tidak ada tautan MP3 Bandcamp yang tersedia")
        return ScrapeResult(
            platform = "Bandcamp",
            title = mainTitle,
            thumbnail = cover,
            sourceUrl = url,
            options = options,
            serverUsed = "3",
        )
    }
}
