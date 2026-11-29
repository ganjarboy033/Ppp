package com.mori.downloader.data.scraper

import java.net.URI
import java.net.URLEncoder

data class CloudShareInfo(
    val platform: String,
    val shareId: String,
    val password: String,
    val url: String,
)

object ShareTextParser {
    private val URL_REGEX = Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)
    private val INVISIBLE_CHARS = Regex("""[\u200B-\u200D\uFEFF]""")
    private val TRAILING_PUNCT = Regex("""[。，,；;）】、！？…」』)\]\}"']+$""")
    private val TEXT_PASSWORD = Regex("""(?:提取码|访问码|密码|pwd)\s*[：:]\s*([A-Za-z0-9]{3,8})""", RegexOption.IGNORE_CASE)
    private val PASSWORD_PARAM = Regex("""^(?:pwd|pass|passcode|password)$""", RegexOption.IGNORE_CASE)

    fun firstHttpUrl(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val match = URL_REGEX.find(text) ?: return ""
        var url = match.value.replace(INVISIBLE_CHARS, "")
        var prev = ""
        while (url.isNotEmpty() && url != prev) {
            prev = url
            url = url.replace(TRAILING_PUNCT, "")
        }
        return url
    }

    fun extractAllHttpUrls(text: String): List<String> {
        return URL_REGEX.findAll(text).mapNotNull { match ->
            var url = match.value.replace(INVISIBLE_CHARS, "")
            var prev = ""
            while (url.isNotEmpty() && url != prev) {
                prev = url
                url = url.replace(TRAILING_PUNCT, "")
            }
            url.takeIf { it.startsWith("http", ignoreCase = true) }
        }.distinct().toList()
    }

    fun normalizeLooseUrl(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val share = parseShareText(text)
        if (share != null) return share.url
        return firstHttpUrl(text)
    }

    fun parseShareText(text: String?): CloudShareInfo? {
        if (text.isNullOrBlank()) return null
        val rawUrl = firstHttpUrl(text)
        if (rawUrl.isBlank()) return null

        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val host = (uri.host ?: return null).lowercase()
        val identified = identifyShare(host, rawUrl, uri.path ?: "") ?: return null

        val captionCode = extractCaptionPassword(text, rawUrl)
        var password = identified.pathPassword
        var finalUrl = rawUrl
        if (password.isBlank()) {
            password = existingQueryPassword(uri)
            if (password.isBlank() && captionCode.isNotBlank() && identified.passwordParam != null) {
                password = captionCode
                val sep = if (rawUrl.contains("?")) "&" else "?"
                finalUrl = "$rawUrl$sep${identified.passwordParam}=${URLEncoder.encode(captionCode, "UTF-8")}"
            }
        }

        return CloudShareInfo(
            platform = identified.platform,
            shareId = identified.shareId,
            password = password,
            url = finalUrl.trimEnd('/'),
        )
    }

    private fun extractCaptionPassword(text: String, url: String): String {
        val at = text.indexOf(url)
        if (at < 0) return TEXT_PASSWORD.find(text)?.groupValues?.getOrNull(1).orEmpty()
        val afterRaw = text.substring(at + url.length)
        val nextUrlIdx = URL_REGEX.find(afterRaw)?.range?.first ?: -1
        val after = if (nextUrlIdx >= 0) afterRaw.substring(0, minOf(nextUrlIdx, 80)) else afterRaw.take(80)
        val before = text.substring(maxOf(0, at - 40), at)
        return TEXT_PASSWORD.find(after)?.groupValues?.getOrNull(1)
            ?: TEXT_PASSWORD.find(before)?.groupValues?.getOrNull(1)
            ?: ""
    }

    private fun existingQueryPassword(uri: URI): String {
        val query = uri.rawQuery ?: return ""
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val k = pair.substring(0, idx)
            val v = pair.substring(idx + 1)
            if (PASSWORD_PARAM.matches(k)) {
                return v.replace(TRAILING_PUNCT, "")
            }
        }
        return ""
    }

    private data class ShareMatch(
        val platform: String,
        val shareId: String,
        val pathPassword: String = "",
        val passwordParam: String? = "pwd",
    )

    private fun identifyShare(host: String, rawUrl: String, pathname: String): ShareMatch? {
        Regex("""115(?:cdn|rc)?\.com/(sw[A-Za-z0-9]{8,})-([A-Za-z0-9]{4,8})""", RegexOption.IGNORE_CASE)
            .find(rawUrl)?.let {
                return ShareMatch("115", it.groupValues[1], it.groupValues[2], null)
            }

        Regex("""115(?:cdn|rc)?\.com/s/(sw[A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
            .find(rawUrl)?.let {
                return ShareMatch("115", it.groupValues[1], "", "password")
            }

        data class Rule(val platform: String, val hostRegex: Regex, val idRegex: Regex)
        val rules = listOf(
            Rule("Quark", Regex("""(^|\.)pan\.quark\.cn$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)),
            Rule("UC Drive", Regex("""(^|\.)drive\.uc\.cn$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)),
            Rule("Xunlei", Regex("""(^|\.)pan\.xunlei\.com$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)),
            Rule("Baidu Netdisk", Regex("""(^|\.)pan\.baidu\.com$""", RegexOption.IGNORE_CASE), Regex("""/s/(1[A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)),
            Rule("139 Cloud", Regex("""(^|\.)yun\.139\.com$""", RegexOption.IGNORE_CASE), Regex("""/w/i/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)),
            Rule("Guangya", Regex("""(^|\.)guangyapan\.com$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)),
            Rule("Aliyun Drive", Regex("""(^|\.)(?:alipan|aliyundrive)\.com$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)),
            Rule("iLanzou", Regex("""(^|\.)ilanzou\.(?:com|net|org|cn)$""", RegexOption.IGNORE_CASE), Regex("""/s/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)),
        )

        for (rule in rules) {
            if (!rule.hostRegex.containsMatchIn(host)) continue
            val m = rule.idRegex.find(rawUrl) ?: return null
            return ShareMatch(rule.platform, m.groupValues[1])
        }

        if (Regex("""(^|\.)(?:lanzou[a-z0-9-]*|lan[zs]o[ux])\.(?:com|net|org|cn)$""", RegexOption.IGNORE_CASE).containsMatchIn(host)) {
            val m = Regex("""/([A-Za-z0-9]+)/?$""", RegexOption.IGNORE_CASE).find(pathname) ?: return null
            return ShareMatch("Lanzou", m.groupValues[1])
        }

        if (Regex("""(^|\.)123(?:865|pan|684|912)\.(?:com|cn)$""", RegexOption.IGNORE_CASE).containsMatchIn(host)) {
            Regex("""/s/([A-Za-z0-9]+-[A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(rawUrl)?.let {
                return ShareMatch("123 Pan", it.groupValues[1])
            }
        }
        if (Regex("""(^|\.)share\.123pan\.cn$""", RegexOption.IGNORE_CASE).containsMatchIn(host)) {
            Regex("""/123pan/([A-Za-z0-9-]+)""", RegexOption.IGNORE_CASE).find(rawUrl)?.let {
                return ShareMatch("123 Pan", it.groupValues[1])
            }
        }
        if (host.contains("123pan", ignoreCase = true)) {
            Regex("""[?&]sk=([A-Za-z0-9-]+)""", RegexOption.IGNORE_CASE).find(rawUrl)?.let {
                return ShareMatch("123 Pan", it.groupValues[1])
            }
        }
        return null
    }
}
