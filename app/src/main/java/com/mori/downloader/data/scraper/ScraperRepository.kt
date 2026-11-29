package com.mori.downloader.data.scraper

import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.model.SupportedPlatform
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

class ScraperRepository(
    private val http: HttpClientProvider,
    private val settingsRepository: SettingsRepository,
    private val manifestUpdater: ScraperManifestUpdater? = null,
) {
    private val social = SocialVideoScrapers(http)
    private val audioImage = AudioAndImageScrapers(http)
    private val aixi = AixiScrapers(http)
    private val scrapr = ScraprLibEngine(http, aixi)
    private val linkResolver = LinkResolver(http)

    fun detectPlatform(url: String): SupportedPlatform? {
        val lower = url.lowercase()
        return when {
            lower.contains("tiktok.com") || lower.contains("tt.site") -> SupportedPlatform.TIKTOK
            lower.contains("instagram.com") || lower.contains("instagr.am") -> SupportedPlatform.INSTAGRAM
            lower.contains("youtube.com") || lower.contains("youtu.be") -> SupportedPlatform.YOUTUBE
            lower.contains("twitter.com") || lower.contains("x.com") || lower.contains("t.co/") -> SupportedPlatform.TWITTER
            lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.com") -> SupportedPlatform.FACEBOOK
            lower.contains("pinterest.") || lower.contains("pin.it") -> SupportedPlatform.PINTEREST
            lower.contains("spotify.com") || lower.contains("spotify.link") -> SupportedPlatform.SPOTIFY
            lower.contains("music.apple.com") -> SupportedPlatform.APPLE_MUSIC
            lower.contains("soundcloud.com") || lower.contains("on.soundcloud.com") -> SupportedPlatform.SOUNDCLOUD
            lower.contains("xiaohongshu.com") || lower.contains("xhslink.com") -> SupportedPlatform.REDNOTE
            lower.contains("douyin.com") || lower.contains("iesdouyin.com") -> SupportedPlatform.DOUYIN
            lower.contains("bilibili.com") || lower.contains("bilibili.tv") || lower.contains("b23.tv") -> SupportedPlatform.BILIBILI
            lower.contains("threads.net") || lower.contains("threads.com") -> SupportedPlatform.THREADS
            lower.contains("bandcamp.com") -> SupportedPlatform.BANDCAMP
            lower.contains("pixiv.net") -> SupportedPlatform.PIXIV
            lower.contains("reddit.com") || lower.contains("redd.it") -> SupportedPlatform.REDDIT
            lower.contains("terabox") || lower.contains("1024tera") || lower.contains("nephobox") -> SupportedPlatform.TERABOX
            else -> null
        }
    }

    suspend fun analyze(rawInput: String, serverOverride: String? = null): ScrapeResult {
        val cloudShare = ShareTextParser.parseShareText(rawInput)
        if (cloudShare != null) {
            val codeSuffix = if (cloudShare.password.isNotBlank()) " (kode ${cloudShare.password})" else ""
            error("Tautan ${cloudShare.platform}$codeSuffix tersimpan. Buka tautan ini di browser untuk penggerak cloud.")
        }

        val url = ShareTextParser.normalizeLooseUrl(rawInput).ifBlank { rawInput.trim() }
        val platform = detectPlatform(url) ?: error("Tautan atau platform tidak didukung oleh Alisa")
        val settings = settingsRepository.currentSettings()

        val activeRule = manifestUpdater?.getRuleForPlatform(platform.id)
        if (activeRule != null && !activeRule.enabled) {
            error("Scraper ${platform.displayName} dinonaktifkan oleh manifest: ${activeRule.note}")
        }

        val validYoutubeServers = setOf("1", "2", "3", "4", "ytmp3mobi", "ytmp3gg")
        val validGeneralServers = setOf("1", "2", "3", "4")
        val primaryServer = if (platform == SupportedPlatform.YOUTUBE) {
            serverOverride?.takeIf { it in validYoutubeServers }
                ?: settings.preferredServer.takeIf { it in validGeneralServers }
                ?: settings.lastConcreteServer.takeIf { it in validGeneralServers }
                ?: "4"
        } else {
            serverOverride?.takeIf { it in validGeneralServers }
                ?: settings.preferredServer.takeIf { it in validGeneralServers }
                ?: settings.lastConcreteServer.takeIf { it in validGeneralServers }
                ?: "4"
        }

        // Urutan server: Server pilihan pengguna terlebih dahulu -> fallback otomatis ke server lain jika gagal / 0 stream aktif
        val serverOrder = if (platform == SupportedPlatform.YOUTUBE) {
            listOf(primaryServer, "4", "3", "1", "2", "ytmp3mobi", "ytmp3gg").distinct()
        } else {
            listOf(primaryServer, "4", "3", "1", "2").distinct()
        }
        var lastError: Throwable? = null

        for (srv in serverOrder) {
            try {
                val rawResult = runOnServer(platform, url, srv)
                var verifiedOptions = verifyAndPrioritizeOriOptions(
                    rawOptions = rawResult.options,
                    platformId = platform.id,
                    enableSpoofing = settings.headerSpoofing,
                )
                if (verifiedOptions.isNotEmpty()) {
                    var providerName = rawResult.sourceProvider.ifBlank { defaultProviderLabel(platform, srv) }

                    // Untuk YouTube (non-playlist): jika hasil terverifikasi belum memiliki Video (MP4) atau Audio (MP3),
                    // lakukan fallback otomatis ke server video/audio lain & gabungkan aliran nyata yang lolos verifikasi!
                    if (platform == SupportedPlatform.YOUTUBE && !rawResult.isPlaylist) {
                        var hasVideo = verifiedOptions.any { it.type == "VIDEO" && !it.isAudio && it.url.startsWith("http") }
                        var hasAudio = verifiedOptions.any { (it.isAudio || it.type == "MP3") && it.url.startsWith("http") }

                        if (!hasVideo || !hasAudio) {
                            val combined = verifiedOptions.toMutableList()
                            for (fallbackSrv in serverOrder) {
                                if (fallbackSrv == srv) continue
                                if (hasVideo && hasAudio) break
                                val extraRaw = runCatching {
                                    withTimeoutOrNull(18_000L) { runOnServer(platform, url, fallbackSrv) }
                                }.getOrNull() ?: continue
                                val extraVerified = verifyAndPrioritizeOriOptions(
                                    rawOptions = extraRaw.options,
                                    platformId = platform.id,
                                    enableSpoofing = settings.headerSpoofing,
                                )
                                if (!hasVideo) {
                                    val extraVideos = extraVerified.filter { it.type == "VIDEO" && !it.isAudio && it.url.startsWith("http") }
                                    if (extraVideos.isNotEmpty()) {
                                        combined += extraVideos
                                        hasVideo = true
                                        if (!providerName.contains("+")) {
                                            providerName = "$providerName + ${defaultProviderLabel(platform, fallbackSrv)}"
                                        }
                                    }
                                }
                                if (!hasAudio) {
                                    val extraAudios = extraVerified.filter { (it.isAudio || it.type == "MP3") && it.url.startsWith("http") }
                                    if (extraAudios.isNotEmpty()) {
                                        combined += extraAudios
                                        hasAudio = true
                                    }
                                }
                            }
                            verifiedOptions = combined
                                .distinctBy { it.url }
                                .sortedByDescending { optionPriorityScore(it) }
                        }
                    }

                    return rawResult.copy(
                        options = verifiedOptions,
                        serverUsed = srv,
                        sourceProvider = providerName,
                    )
                }
            } catch (e: Throwable) {
                lastError = e
            }
        }

        error(lastError?.message ?: "Tidak ditemukan aliran media aktif yang siap diunduh di semua server untuk ${platform.displayName}")
    }

    private suspend fun runOnServer(platform: SupportedPlatform, url: String, server: String): ScrapeResult {
        return when (server) {
            "ytmp3mobi", "ytmp3gg" -> social.scrapeYouTube(url, server)
            "4" -> scrapr.scrape(platform, url)
            "3" -> runAixi(platform, url)
            else -> runStandard(platform, url, server)
        }
    }

    private suspend fun runAixi(platform: SupportedPlatform, url: String): ScrapeResult {
        return when (platform) {
            SupportedPlatform.TIKTOK -> aixi.scrapeTikTok(url)
            SupportedPlatform.INSTAGRAM -> aixi.scrapeInstagram(url)
            SupportedPlatform.YOUTUBE -> aixi.scrapeYouTube(url)
            SupportedPlatform.TWITTER -> aixi.scrapeTwitter(url)
            SupportedPlatform.FACEBOOK -> aixi.scrapeFacebook(url)
            SupportedPlatform.PINTEREST -> aixi.scrapePinterest(url)
            SupportedPlatform.SPOTIFY -> aixi.scrapeSpotify(url)
            SupportedPlatform.APPLE_MUSIC -> aixi.scrapeAppleMusic(url)
            SupportedPlatform.SOUNDCLOUD -> aixi.scrapeSoundCloud(url)
            SupportedPlatform.THREADS -> aixi.scrapeThreads(url)
            SupportedPlatform.BANDCAMP -> aixi.scrapeBandcamp(url)
            SupportedPlatform.REDDIT -> aixi.scrapeReddit(url)
            SupportedPlatform.TERABOX -> aixi.scrapeTeraBox(url)
            SupportedPlatform.REDNOTE -> social.scrapeRedNote(url)
            SupportedPlatform.DOUYIN -> social.scrapeDouyin(url)
            SupportedPlatform.BILIBILI -> social.scrapeBilibili(url)
            SupportedPlatform.PIXIV -> audioImage.scrapePixiv(url)
        }.copy(serverUsed = "3", sourceProvider = "Server Aixi • ${platform.server3Label}")
    }

    private suspend fun runStandard(platform: SupportedPlatform, url: String, chosenServer: String): ScrapeResult {
        return when (platform) {
            SupportedPlatform.TIKTOK -> social.scrapeTikTok(url, chosenServer)
            SupportedPlatform.INSTAGRAM -> social.scrapeInstagram(url, chosenServer)
            SupportedPlatform.YOUTUBE -> social.scrapeYouTube(url, chosenServer)
            SupportedPlatform.TWITTER -> social.scrapeTwitter(url, chosenServer)
            SupportedPlatform.FACEBOOK -> social.scrapeFacebook(url)
            SupportedPlatform.PINTEREST -> social.scrapePinterest(url)
            SupportedPlatform.REDNOTE -> social.scrapeRedNote(url)
            SupportedPlatform.DOUYIN -> social.scrapeDouyin(url)
            SupportedPlatform.BILIBILI -> social.scrapeBilibili(url)
            SupportedPlatform.THREADS -> social.scrapeThreads(url)
            SupportedPlatform.REDDIT -> social.scrapeReddit(url)
            SupportedPlatform.TERABOX -> social.scrapeTeraBox(url)
            SupportedPlatform.SPOTIFY -> audioImage.scrapeSpotify(url, chosenServer)
            SupportedPlatform.APPLE_MUSIC -> audioImage.scrapeAppleMusic(url)
            SupportedPlatform.BANDCAMP -> audioImage.scrapeBandcamp(url)
            SupportedPlatform.PIXIV -> audioImage.scrapePixiv(url)
            SupportedPlatform.SOUNDCLOUD -> aixi.scrapeSoundCloud(url)
        }.copy(serverUsed = chosenServer, sourceProvider = defaultProviderLabel(platform, chosenServer))
    }

    /**
     * Verifikasi paralel ringan agar TIDAK ADA opsi palsu / link mati yang tampil di UI,
     * dan urutkan kualitas ORI / Tanpa Watermark / Resolusi Tertinggi di posisi teratas.
     */
    private suspend fun verifyAndPrioritizeOriOptions(
        rawOptions: List<MediaOption>,
        platformId: String,
        enableSpoofing: Boolean,
    ): List<MediaOption> = coroutineScope {
        val ua = http.resolveUserAgent()
        val prepared = rawOptions
            .distinctBy { it.url }
            .take(16)
            .map { opt ->
                val anti403 = HeaderBuilder.getAnti403Headers(
                    mediaUrl = opt.url,
                    platform = platformId,
                    customUserAgent = ua,
                    enableSpoofing = enableSpoofing,
                )
                opt.copy(headers = anti403 + opt.headers)
            }

        val verified = prepared.map { opt ->
            async {
                val url = opt.url
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val probe = withTimeoutOrNull(7_000L) {
                        http.probeStream(url, opt.headers)
                    }
                    if (probe != null && probe.reachable) {
                        opt.copy(
                            url = probe.finalUrl.ifBlank { url },
                            fileSizeHint = opt.fileSizeHint ?: probe.contentLength,
                            isVerified = true,
                        )
                    } else {
                        null
                    }
                } else if (linkResolver.needsAsyncResolving(url) && !url.startsWith("youtube_resolve:") && !url.startsWith("ytmp3gg_resolve:")) {
                    // Token resolver non-YouTube (seperti Spotify / Apple Music) hanya lolos bila token non-kosong
                    opt.copy(isVerified = true)
                } else {
                    null
                }
            }
        }.awaitAll().filterNotNull()

        verified.sortedByDescending { optionPriorityScore(it) }
    }

    private fun optionPriorityScore(opt: MediaOption): Int {
        var score = 0
        when {
            opt.type == "VIDEO" && !opt.isAudio -> score += 10_000
            opt.isAudio || opt.type == "MP3" -> score += 5_000
            else -> score += 2_000
        }
        if (opt.formatHint.equals("mp4", ignoreCase = true)) {
            score += 300
        }
        val text = "${opt.title} ${opt.quality}".lowercase()
        if (text.contains("ori") || text.contains("hd") || text.contains("tanpa watermark") || text.contains("no watermark")) {
            score += 1_500
        }
        if (text.contains("dengan watermark") || text.contains("with watermark")) {
            score -= 800
        }
        val resMatch = Regex("""(\d{3,4})\s*p""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val kbpsMatch = Regex("""(\d{2,3})\s*kbps""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        score += resMatch + kbpsMatch
        return score
    }

    private fun defaultProviderLabel(platform: SupportedPlatform, server: String): String = when (server) {
        "ytmp3mobi" -> "ytmp3.mobi (Video MP4 + MP3)"
        "ytmp3gg" -> "ytmp3.gg (Video MP4 + MP3)"
        "4" -> "Server 4 • ${platform.server4Label}"
        "3" -> "Server 3 • ${platform.server3Label}"
        "2" -> "Server 2 • ${platform.server2Label}"
        else -> "Server 1 • ${platform.server1Label}"
    }
}
