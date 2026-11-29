package com.mori.downloader.data.tools

import android.util.Base64
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder
import kotlin.random.Random

data class SniffedMediaItem(
    val url: String,
    val type: String, // "video", "audio", "image"
    val source: String,
)

data class TikTokProfileResult(
    val username: String,
    val nickname: String,
    val bio: String,
    val avatarUrl: String,
    val uid: String,
    val secUid: String,
    val followers: String,
    val following: String,
    val likes: String,
    val videos: String,
    val region: String,
    val language: String,
    val createdAt: String,
    val verified: Boolean,
    val isPrivate: Boolean,
)

data class AnimeMatchItem(
    val title: String,
    val nativeTitle: String,
    val episode: String,
    val timestamp: String,
    val similarityPercent: Int,
    val videoUrl: String,
    val imageUrl: String,
    val anilistUrl: String,
)

data class UsernamePlatformSpec(
    val id: String,
    val name: String,
    val category: String,
    val urlTemplate: String,
    val isDomain: Boolean = false,
    val tld: String = "",
)

enum class UsernameStatus { CHECKING, AVAILABLE, TAKEN, UNKNOWN }

data class UsernameCheckResult(
    val spec: UsernamePlatformSpec,
    val status: UsernameStatus,
    val profileUrl: String,
)

class NetworkToolsEngine(private val http: HttpClientProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    private val adTrackerKeywords = listOf(
        "doubleclick", "googlesyndication", "googleadservices", "google-analytics",
        "googletagmanager", "facebook.com/tr", "pixel.", "adnxs", "outbrain",
        "taboola", "scorecardresearch", "criteo", "pubmatic", "rubiconproject"
    )

    fun isAdOrTracker(url: String): Boolean {
        val lower = url.lowercase()
        return adTrackerKeywords.any { lower.contains(it) }
    }

    // 1. Static Webpage Media Sniffer
    suspend fun sniffPageMedia(rawUrl: String): List<SniffedMediaItem> = withContext(Dispatchers.IO) {
        val url = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
        val res = http.getString(url)
        val html = res.body
        val baseUri = URI(res.finalUrl.ifBlank { url })
        val doc = Jsoup.parse(html, baseUri.toString())
        val items = linkedMapOf<String, SniffedMediaItem>()

        fun addItem(rawSrc: String, type: String, source: String) {
            val abs = runCatching {
                val trimmed = rawSrc.trim().replace("\\/", "/")
                if (trimmed.startsWith("http")) trimmed else baseUri.resolve(trimmed).toString()
            }.getOrNull() ?: return
            if (!abs.startsWith("http") || isAdOrTracker(abs) || abs.startsWith("data:")) return
            items.putIfAbsent(abs, SniffedMediaItem(abs, type, source))
        }

        doc.select("video, video source").forEach {
            val s = it.absUrl("src").ifBlank { it.attr("src") }
            if (s.isNotBlank()) addItem(s, "video", "HTML5 Video")
        }
        doc.select("audio, audio source").forEach {
            val s = it.absUrl("src").ifBlank { it.attr("src") }
            if (s.isNotBlank()) addItem(s, "audio", "HTML5 Audio")
        }
        doc.select("meta[property=og:video], meta[property=og:video:url], meta[property=og:video:secure_url]").forEach {
            addItem(it.attr("content"), "video", "OpenGraph")
        }
        doc.select("meta[property=og:audio]").forEach {
            addItem(it.attr("content"), "audio", "OpenGraph")
        }
        doc.select("meta[property=og:image], img[src], img[data-src]").forEach {
            val s = it.attr("content").ifBlank { it.absUrl("src") }.ifBlank { it.attr("data-src") }
            if (s.isNotBlank() && !s.contains("favicon") && !s.endsWith(".svg", true)) {
                addItem(s, "image", "Image")
            }
        }

        Regex("""https?:\\?/\\?/[^\s"'<>\\)]+\.(?:mp4|webm|m3u8|mp3|m4a|wav|ogg|jpg|jpeg|png|webp)(?:\?[^\s"'<>\\)]*)?""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .take(80)
            .forEach { m ->
                val clean = m.value.replace("\\/", "/")
                val lower = clean.lowercase()
                val type = when {
                    lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".m3u8") -> "video"
                    lower.contains(".mp3") || lower.contains(".m4a") || lower.contains(".wav") || lower.contains(".ogg") -> "audio"
                    else -> "image"
                }
                addItem(clean, type, "Script Scan")
            }

        items.values.toList()
    }

    // 2. Safelinku / sfl.gl Resolver
    suspend fun resolveSafelinku(rawUrl: String): String = withContext(Dispatchers.IO) {
        val url = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
        val res = http.getString(url)
        val finalUrl = res.finalUrl

        // Check Base64 query param (?url= or ?go= or ?data=)
        Regex("""[?&](?:url|go|target|link|data)=([A-Za-z0-9+/=_-]{12,})""").find(finalUrl)?.let { m ->
            val decoded = runCatching {
                String(Base64.decode(m.groupValues[1], Base64.DEFAULT), Charsets.UTF_8)
            }.getOrNull()
            if (!decoded.isNullOrBlank() && decoded.startsWith("http")) return@withContext decoded
        }

        val html = res.body
        val doc = Jsoup.parse(html, finalUrl)

        // Check meta refresh or JS redirect
        doc.select("meta[http-equiv=refresh]").attr("content").let { content ->
            Regex("""url=(https?://[^\s"']+)""", RegexOption.IGNORE_CASE).find(content)?.groupValues?.getOrNull(1)?.let {
                return@withContext it
            }
        }
        Regex("""(?:window\.location(?:\.href)?|location\.replace)\s*[=(]\s*["'](https?://[^"']+)["']""")
            .find(html)?.groupValues?.getOrNull(1)?.takeIf { !it.contains("sfl.gl") && !it.contains("safelinku") }?.let {
                return@withContext it
            }

        // Try API step (/api/session -> /api/verify -> /api/go)
        val hostBase = runCatching {
            val u = URI(finalUrl)
            "${u.scheme}://${u.host}"
        }.getOrDefault("https://sfl.gl")

        val slug = finalUrl.substringAfterLast('/').substringBefore('?')
        val csrf = doc.select("meta[name=csrf-token]").attr("content")
        val headers = buildMap {
            put("Referer", finalUrl)
            put("Origin", hostBase)
            put("X-Requested-With", "XMLHttpRequest")
            if (csrf.isNotBlank()) put("X-CSRF-TOKEN", csrf)
        }

        runCatching {
            val goRes = http.postJson("$hostBase/api/go", """{"slug":"$slug"}""", headers)
            val goObj = json.parseToJsonElement(goRes.body).jsonObject
            val dest = goObj["url"]?.jsonPrimitive?.contentOrNull
                ?: goObj["destination"]?.jsonPrimitive?.contentOrNull
                ?: goObj["link"]?.jsonPrimitive?.contentOrNull
            if (!dest.isNullOrBlank() && dest.startsWith("http")) return@withContext dest
        }

        // Fallback link scan inside destination container
        doc.select("a.btn-success, a#getlink, a[rel*=nofollow], a[href^=http]").forEach { a ->
            val href = a.attr("href")
            if (href.startsWith("http") && !href.contains("sfl.gl") && !href.contains("safelinku") && !href.contains("google") && !href.contains("facebook")) {
                return@withContext href
            }
        }

        if (finalUrl != url) return@withContext finalUrl
        error("Could not extract final destination from link")
    }

    // 3. TikTok User Finder
    suspend fun lookupTikTokUser(rawHandle: String): TikTokProfileResult = withContext(Dispatchers.IO) {
        val cleanHandle = rawHandle.trim()
            .substringAfter("tiktok.com/@")
            .substringBefore("?")
            .substringBefore("/")
            .trimStart('@')
        if (cleanHandle.isBlank()) error("Enter a valid TikTok username")

        val fakeIp = "${Random.nextInt(11, 200)}.${Random.nextInt(1, 250)}.${Random.nextInt(1, 250)}.${Random.nextInt(1, 250)}"
        val headers = mapOf(
            "Referer" to "https://tikuserfinder.com/",
            "Origin" to "https://tikuserfinder.com",
            "X-Forwarded-For" to fakeIp,
            "X-Real-IP" to fakeIp,
        )
        val res = http.postJson(
            url = "https://tikuserfinder.com/api/finder/resolve",
            jsonBody = """{"username":"$cleanHandle"}""",
            headers = headers,
        )
        val root = json.parseToJsonElement(res.body).jsonObject
        val data = root["data"]?.jsonObject ?: root["user"]?.jsonObject ?: root
        val user = data["user"]?.jsonObject ?: data
        val stats = data["stats"]?.jsonObject ?: data

        val uniqueId = user["uniqueId"]?.jsonPrimitive?.contentOrNull
            ?: user["username"]?.jsonPrimitive?.contentOrNull
            ?: cleanHandle
        val nickname = user["nickname"]?.jsonPrimitive?.contentOrNull ?: uniqueId
        val uid = user["id"]?.jsonPrimitive?.contentOrNull ?: user["uid"]?.jsonPrimitive?.contentOrNull ?: "Unavailable"
        if (uid == "Unavailable" && nickname == cleanHandle && stats.isEmpty()) {
            error("Account not found")
        }

        TikTokProfileResult(
            username = uniqueId,
            nickname = nickname,
            bio = user["signature"]?.jsonPrimitive?.contentOrNull ?: user["bio"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            avatarUrl = user["avatarLarger"]?.jsonPrimitive?.contentOrNull ?: user["avatar"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            uid = uid,
            secUid = user["secUid"]?.jsonPrimitive?.contentOrNull ?: "Unavailable",
            followers = stats["followerCount"]?.jsonPrimitive?.contentOrNull ?: "0",
            following = stats["followingCount"]?.jsonPrimitive?.contentOrNull ?: "0",
            likes = stats["heartCount"]?.jsonPrimitive?.contentOrNull ?: stats["heart"]?.jsonPrimitive?.contentOrNull ?: "0",
            videos = stats["videoCount"]?.jsonPrimitive?.contentOrNull ?: "0",
            region = user["region"]?.jsonPrimitive?.contentOrNull ?: "Hidden",
            language = user["language"]?.jsonPrimitive?.contentOrNull ?: "Unknown",
            createdAt = user["createTimeFormatted"]?.jsonPrimitive?.contentOrNull ?: user["createTime"]?.jsonPrimitive?.contentOrNull ?: "Unknown",
            verified = user["verified"]?.jsonPrimitive?.contentOrNull == "true",
            isPrivate = user["privateAccount"]?.jsonPrimitive?.contentOrNull == "true",
        )
    }

    // 4. Anime Scene Search (trace.moe)
    suspend fun searchAnimeByUrl(imageUrl: String): List<AnimeMatchItem> = withContext(Dispatchers.IO) {
        val raw = http.getString("https://api.trace.moe/search?anilistInfo&url=${URLEncoder.encode(imageUrl.trim(), "UTF-8")}").body
        parseTraceMoeResponse(raw)
    }

    suspend fun searchAnimeByBytes(bytes: ByteArray, mimeType: String): List<AnimeMatchItem> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.trace.moe/search?anilistInfo")
            .post(bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        val raw = http.executeRaw(req).use { it.body?.string().orEmpty() }
        parseTraceMoeResponse(raw)
    }

    private fun parseTraceMoeResponse(raw: String): List<AnimeMatchItem> {
        val root = json.parseToJsonElement(raw).jsonObject
        val arr = root["result"]?.jsonArray ?: return emptyList()
        return arr.take(10).mapNotNull { item ->
            val obj = item.jsonObject
            val anilist = obj["anilist"]?.jsonObject
            val titleObj = anilist?.get("title")?.jsonObject
            val romaji = titleObj?.get("english")?.jsonPrimitive?.contentOrNull
                ?: titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull
                ?: obj["filename"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val nativeTitle = titleObj?.get("native")?.jsonPrimitive?.contentOrNull.orEmpty()
            val ep = obj["episode"]?.jsonPrimitive?.contentOrNull ?: "?"
            val fromSec = obj["from"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0
            val mins = fromSec / 60
            val secs = fromSec % 60
            val sim = ((obj["similarity"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0) * 100).toInt()
            val anilistId = anilist?.get("id")?.jsonPrimitive?.intOrNull
            AnimeMatchItem(
                title = romaji,
                nativeTitle = nativeTitle,
                episode = ep,
                timestamp = "%02d:%02d".format(mins, secs),
                similarityPercent = sim,
                videoUrl = obj["video"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                imageUrl = obj["image"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                anilistUrl = anilistId?.let { "https://anilist.co/anime/$it" }.orEmpty(),
            )
        }
    }

    // 5. Username Availability Checker (20 platforms + 9 TLDs)
    val checkerSpecs = listOf(
        UsernamePlatformSpec("github", "GitHub", "Developer", "https://github.com/{u}"),
        UsernamePlatformSpec("instagram", "Instagram", "Social", "https://www.instagram.com/{u}/"),
        UsernamePlatformSpec("tiktok", "TikTok", "Social Video", "https://www.tiktok.com/@{u}"),
        UsernamePlatformSpec("youtube", "YouTube", "Video", "https://www.youtube.com/@{u}"),
        UsernamePlatformSpec("reddit", "Reddit", "Social", "https://www.reddit.com/user/{u}"),
        UsernamePlatformSpec("twitch", "Twitch", "Livestream", "https://www.twitch.tv/{u}"),
        UsernamePlatformSpec("pinterest", "Pinterest", "Design", "https://www.pinterest.com/{u}/"),
        UsernamePlatformSpec("soundcloud", "SoundCloud", "Music", "https://soundcloud.com/{u}"),
        UsernamePlatformSpec("medium", "Medium", "Writing", "https://medium.com/@{u}"),
        UsernamePlatformSpec("behance", "Behance", "Design", "https://www.behance.net/{u}"),
        UsernamePlatformSpec("dribbble", "Dribbble", "Design", "https://dribbble.com/{u}"),
        UsernamePlatformSpec("devto", "Dev.to", "Developer", "https://dev.to/{u}"),
        UsernamePlatformSpec("gitlab", "GitLab", "Developer", "https://gitlab.com/{u}"),
        UsernamePlatformSpec("telegram", "Telegram", "Messaging", "https://t.me/{u}"),
        UsernamePlatformSpec("steamcommunity", "Steam", "Gaming", "https://steamcommunity.com/id/{u}"),
        UsernamePlatformSpec("roblox", "Roblox", "Gaming", "https://www.roblox.com/user.aspx?username={u}"),
        UsernamePlatformSpec("duolingo", "Duolingo", "Education", "https://www.duolingo.com/profile/{u}"),
        UsernamePlatformSpec("replit", "Replit", "Developer", "https://replit.com/@{u}"),
        UsernamePlatformSpec("buymeacoffee", "BuyMeACoffee", "Blog", "https://www.buymeacoffee.com/{u}"),
        UsernamePlatformSpec("patreon", "Patreon", "Blog", "https://www.patreon.com/{u}"),
        UsernamePlatformSpec("dom_com", ".com", "Domain", "https://{u}.com", isDomain = true, tld = "com"),
        UsernamePlatformSpec("dom_net", ".net", "Domain", "https://{u}.net", isDomain = true, tld = "net"),
        UsernamePlatformSpec("dom_org", ".org", "Domain", "https://{u}.org", isDomain = true, tld = "org"),
        UsernamePlatformSpec("dom_io", ".io", "Domain", "https://{u}.io", isDomain = true, tld = "io"),
        UsernamePlatformSpec("dom_dev", ".dev", "Domain", "https://{u}.dev", isDomain = true, tld = "dev"),
        UsernamePlatformSpec("dom_app", ".app", "Domain", "https://{u}.app", isDomain = true, tld = "app"),
        UsernamePlatformSpec("dom_ai", ".ai", "Domain", "https://{u}.ai", isDomain = true, tld = "ai"),
        UsernamePlatformSpec("dom_xyz", ".xyz", "Domain", "https://{u}.xyz", isDomain = true, tld = "xyz"),
        UsernamePlatformSpec("dom_me", ".me", "Domain", "https://{u}.me", isDomain = true, tld = "me"),
    )

    fun checkAllUsernames(rawUsername: String): Flow<UsernameCheckResult> = channelFlow {
        val clean = rawUsername.trim().trimStart('@', '/').replace(Regex("""\s+"""), "")
        val domainSafe = clean.lowercase().replace(Regex("""[^a-z0-9-]"""), "")
        val sem = Semaphore(6)

        for (spec in checkerSpecs) {
            launch(Dispatchers.IO) {
                sem.withPermit {
                    val targetUrl = spec.urlTemplate.replace("{u}", if (spec.isDomain) domainSafe else clean)
                    val status = if (spec.isDomain) {
                        checkDomainDns("$domainSafe.${spec.tld}")
                    } else {
                        checkProfileUrl(spec.id, targetUrl)
                    }
                    send(UsernameCheckResult(spec, status, targetUrl))
                }
            }
        }
    }

    private suspend fun checkDomainDns(domain: String): UsernameStatus {
        return runCatching {
            val res = http.getString(
                "https://cloudflare-dns.com/dns-query?name=$domain&type=NS",
                headers = mapOf("Accept" to "application/dns-json")
            )
            val obj = json.parseToJsonElement(res.body).jsonObject
            val dnsStatus = obj["Status"]?.jsonPrimitive?.intOrNull ?: -1
            when (dnsStatus) {
                3 -> UsernameStatus.AVAILABLE // NXDOMAIN
                0 -> UsernameStatus.TAKEN
                else -> UsernameStatus.UNKNOWN
            }
        }.getOrDefault(UsernameStatus.UNKNOWN)
    }

    private suspend fun checkProfileUrl(id: String, url: String): UsernameStatus {
        return runCatching {
            val res = http.getString(url, followRedirects = true)
            when {
                res.code == 404 -> UsernameStatus.AVAILABLE
                res.code in 200..299 -> {
                    val bodyLower = res.body.lowercase()
                    if (id == "steamcommunity" && bodyLower.contains("the specified profile could not be found")) {
                        UsernameStatus.AVAILABLE
                    } else if (id == "telegram" && !bodyLower.contains("tgme_page_title")) {
                        UsernameStatus.AVAILABLE
                    } else {
                        UsernameStatus.TAKEN
                    }
                }
                else -> UsernameStatus.UNKNOWN
            }
        }.getOrDefault(UsernameStatus.UNKNOWN)
    }
}
