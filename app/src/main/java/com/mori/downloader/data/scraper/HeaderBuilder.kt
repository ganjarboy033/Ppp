package com.mori.downloader.data.scraper

import com.mori.downloader.data.network.HttpClientProvider

object HeaderBuilder {
    fun getAnti403Headers(
        mediaUrl: String,
        platform: String = "",
        customUserAgent: String = HttpClientProvider.DEFAULT_USER_AGENT,
        enableSpoofing: Boolean = true,
    ): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["User-Agent"] = customUserAgent
        if (!enableSpoofing) return headers

        val lowerUrl = mediaUrl.lowercase()
        val lowerPlat = platform.lowercase()

        when {
            lowerUrl.contains("tiktok") || lowerUrl.contains("byteoversea") || lowerUrl.contains("tiktokcdn") || lowerPlat == "tiktok" -> {
                headers["Referer"] = "https://www.tiktok.com/"
                headers["Origin"] = "https://www.tiktok.com"
            }
            lowerUrl.contains("douyin") || lowerUrl.contains("snssdk") || lowerPlat == "douyin" -> {
                headers["Referer"] = "https://www.douyin.com/"
                headers["User-Agent"] = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
            }
            lowerUrl.contains("bilibili") || lowerUrl.contains("bilivideo") || lowerUrl.contains("akamaized") || lowerPlat == "bilibili" -> {
                headers["Referer"] = "https://www.bilibili.com/"
                headers["Origin"] = "https://www.bilibili.com"
            }
            lowerUrl.contains("pximg.net") || lowerUrl.contains("pixiv") || lowerPlat == "pixiv" -> {
                headers["Referer"] = "https://www.pixiv.net/"
                headers["Origin"] = "https://www.pixiv.net"
            }
            lowerUrl.contains("pinimg.com") || lowerPlat == "pinterest" -> {
                headers["Referer"] = "https://www.pinterest.com/"
            }
            lowerUrl.contains("xhscdn") || lowerUrl.contains("xiaohongshu") || lowerPlat == "rednote" -> {
                headers["Referer"] = "https://www.xiaohongshu.com/"
            }
            lowerUrl.contains("instagram") || lowerUrl.contains("cdninstagram") || lowerPlat == "instagram" -> {
                headers["Referer"] = "https://www.instagram.com/"
            }
            lowerUrl.contains("fbcdn") || lowerPlat == "facebook" -> {
                headers["Referer"] = "https://www.facebook.com/"
            }
            lowerUrl.contains("twimg") || lowerPlat == "twitter" -> {
                headers["Referer"] = "https://x.com/"
            }
        }
        return headers
    }
}
