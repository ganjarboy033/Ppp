package com.mori.downloader

import android.content.Context
import com.mori.downloader.data.downloader.MediaStorageHelper
import com.mori.downloader.data.downloader.SoundAndHapticHelper
import com.mori.downloader.data.local.HistoryRepository
import com.mori.downloader.data.local.MoriDatabase
import com.mori.downloader.data.local.PlaylistAndFolderRepository
import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.network.HttpClientProvider
import com.mori.downloader.data.scraper.LinkResolver
import com.mori.downloader.data.scraper.ScraperManifestUpdater
import com.mori.downloader.data.scraper.ScraperRepository
import com.mori.downloader.data.theme.SkinTemplateEngine
import com.mori.downloader.data.tools.MediaToolsEngine
import com.mori.downloader.data.tools.NetworkToolsEngine
import com.mori.downloader.service.AlisaPlayerController
import com.mori.downloader.service.DownloadManager

class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context)
    val database = MoriDatabase.getInstance(context)
    val historyRepository = HistoryRepository(database.historyDao(), settingsRepository)
    val playlistAndFolderRepository = PlaylistAndFolderRepository(database.playlistAndFolderDao())
    val httpClientProvider = HttpClientProvider(settingsRepository)
    val scraperManifestUpdater = ScraperManifestUpdater(httpClientProvider, settingsRepository)
    val scraperRepository = ScraperRepository(httpClientProvider, settingsRepository, scraperManifestUpdater)
    val linkResolver = LinkResolver(httpClientProvider)
    val mediaStorageHelper = MediaStorageHelper(context, settingsRepository, playlistAndFolderRepository)
    val soundAndHapticHelper = SoundAndHapticHelper(context)
    val skinTemplateEngine = SkinTemplateEngine(context, httpClientProvider, settingsRepository)
    val playerController = AlisaPlayerController(context)
    val downloadManager = DownloadManager(
        context = context,
        http = httpClientProvider,
        linkResolver = linkResolver,
        storageHelper = mediaStorageHelper,
        historyRepo = historyRepository,
        settingsRepo = settingsRepository,
        soundHaptic = soundAndHapticHelper,
    )
    val mediaToolsEngine = MediaToolsEngine(context, mediaStorageHelper)
    val networkToolsEngine = NetworkToolsEngine(httpClientProvider)
}
