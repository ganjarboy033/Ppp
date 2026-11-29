package com.mori.downloader.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.model.SupportedPlatform
import com.mori.downloader.data.scraper.ShareTextParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BatchItemState(
    val url: String,
    val status: String = "Menunggu", // Menunggu, Menganalisis…, Siap, Mengunduh, Gagal, Selesai
    val result: ScrapeResult? = null,
    val error: String? = null,
)

data class HomeUiState(
    val urlInput: String = "",
    val isBatchMode: Boolean = false,
    val isAnalyzing: Boolean = false,
    val analyzeError: String? = null,
    val scrapeResult: ScrapeResult? = null,
    val activeServerOverride: String? = null,
    val serverPromptPlatform: SupportedPlatform? = null,
    val pendingUrlForServer: String? = null,
    val showQuickServerSwitcher: Boolean = false,
    val batchItems: List<BatchItemState> = emptyList(),
    val isBatchRunning: Boolean = false,
    val showBatchModal: Boolean = false,
    val isExportingPdf: Boolean = false,
    val pdfProgressText: String = "",
    val pendingCellularOption: MediaOption? = null,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MoriApplication).container
    private val scraperRepo = container.scraperRepository
    private val historyRepo = container.historyRepository
    private val settingsRepo = container.settingsRepository
    private val downloadManager = container.downloadManager
    private val storageHelper = container.mediaStorageHelper
    private val soundHaptic = container.soundAndHapticHelper

    val playerController = container.playerController

    val livePreviewEnabled: StateFlow<Boolean> = settingsRepo.settingsFlow
        .map { it.livePreviewEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val preferredServerSetting: StateFlow<String> = settingsRepo.settingsFlow
        .map { it.preferredServer }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "ask")

    val askServerFirst: StateFlow<Boolean> = settingsRepo.settingsFlow
        .map { it.preferredServer == "ask" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private var batchJob: Job? = null
    private var lastAutoPastedText: String = ""

    fun onUrlInputChange(value: String) {
        _uiState.update { it.copy(urlInput = value, analyzeError = null) }
    }

    fun toggleBatchMode() {
        _uiState.update { it.copy(isBatchMode = !it.isBatchMode, analyzeError = null) }
    }

    fun clearInput() {
        _uiState.update { it.copy(urlInput = "", analyzeError = null, scrapeResult = null) }
    }

    fun setAskServerFirst(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAskServerFirst(enabled)
            if (enabled) {
                _uiState.update { it.copy(activeServerOverride = null) }
                _toasts.tryEmit("Mode Tanya Server & Situs diaktifkan")
            } else {
                val concrete = settingsRepo.currentSettings().lastConcreteServer
                _toasts.tryEmit("Server langsung aktif (Server $concrete)")
            }
        }
    }

    fun openQuickServerSwitcher() {
        _uiState.update { it.copy(showQuickServerSwitcher = true) }
    }

    fun dismissQuickServerSwitcher() {
        _uiState.update { it.copy(showQuickServerSwitcher = false) }
    }

    fun switchSessionServer(serverId: String) {
        if (serverId == "ask") {
            _uiState.update { it.copy(activeServerOverride = null, showQuickServerSwitcher = false) }
            viewModelScope.launch { settingsRepo.setAskServerFirst(true) }
            _toasts.tryEmit("Mode diubah ke Tanya Server & Situs")
            return
        }
        _uiState.update { it.copy(activeServerOverride = serverId, showQuickServerSwitcher = false) }
        if (serverId in setOf("1", "2", "3", "4")) {
            viewModelScope.launch { settingsRepo.setPreferredServer(serverId) }
        }
        val label = when (serverId) {
            "1" -> "Server 1"
            "2" -> "Server 2"
            "3" -> "Server Aixi"
            "ytmp3mobi" -> "ytmp3.mobi (Video + MP3)"
            "ytmp3gg" -> "ytmp3.gg (Video + MP3)"
            else -> "Server Scrapr"
        }
        _toasts.tryEmit("Server aktif diubah ke $label")
        if (_uiState.value.urlInput.isNotBlank() && _uiState.value.scrapeResult != null) {
            analyzeCurrentInput(serverOverride = serverId)
        }
    }

    fun onPasteText(rawClipboard: String?, fromAutoLaunch: Boolean = false) {
        if (rawClipboard.isNullOrBlank()) {
            if (!fromAutoLaunch) _toasts.tryEmit("Papan klip kosong")
            return
        }
        val share = ShareTextParser.parseShareText(rawClipboard)
        val extracted = if (share != null) share.url else ShareTextParser.firstHttpUrl(rawClipboard)
        val textToUse = extracted.ifBlank { if (fromAutoLaunch) "" else rawClipboard.trim() }
        if (textToUse.isBlank()) {
            if (!fromAutoLaunch) _toasts.tryEmit("Tidak ada tautan yang ditemukan di papan klip")
            return
        }
        if (fromAutoLaunch && textToUse == lastAutoPastedText) return
        if (fromAutoLaunch && scraperRepo.detectPlatform(textToUse) == null && share == null) return

        lastAutoPastedText = textToUse
        _uiState.update { it.copy(urlInput = textToUse, analyzeError = null) }

        if (share != null) {
            val codeSuffix = if (share.password.isNotBlank()) " (kode ${share.password})" else ""
            _toasts.tryEmit("Tautan ${share.platform}$codeSuffix disimpan")
            return
        }

        if (fromAutoLaunch) {
            _toasts.tryEmit("Tautan otomatis ditempel dari papan klip")
        }

        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            if (settings.autoAnalyze && !_uiState.value.isBatchMode) {
                analyzeCurrentInput()
            }
        }
    }

    fun analyzeUrlDirectly(url: String) {
        _uiState.update { it.copy(urlInput = url, isBatchMode = false, analyzeError = null) }
        analyzeCurrentInput()
    }

    fun analyzeCurrentInput(serverOverride: String? = null) {
        val raw = _uiState.value.urlInput.trim()
        if (raw.isBlank()) {
            _toasts.tryEmit("Tempel tautan terlebih dahulu")
            return
        }
        if (_uiState.value.isBatchMode) {
            startBatchAnalysis(raw)
            return
        }

        val share = ShareTextParser.parseShareText(raw)
        if (share != null) {
            val codeSuffix = if (share.password.isNotBlank()) " (kode ${share.password})" else ""
            _toasts.tryEmit("Tautan ${share.platform}$codeSuffix terdeteksi. Unduhan langsung cloud drive belum tersedia.")
            return
        }

        val normalized = ShareTextParser.firstHttpUrl(raw).ifBlank { raw }
        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            soundHaptic.triggerHaptic(settings.hapticsEnabled)

            val platform = scraperRepo.detectPlatform(normalized)
            // Mode Mori: bila "Tanya Server Dulu" aktif & belum ada pilihan eksplisit untuk tautan ini, tanya dulu situs/servernya
            if (serverOverride == null && settings.preferredServer == "ask" && platform != null && platform.supportsServerChoice) {
                _uiState.update {
                    it.copy(serverPromptPlatform = platform, pendingUrlForServer = normalized)
                }
                return@launch
            }

            val effectiveOverride = serverOverride
                ?: _uiState.value.activeServerOverride
                ?: settings.preferredServer.takeIf { it in setOf("1", "2", "3", "4") }

            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    analyzeError = null,
                    serverPromptPlatform = null,
                    pendingUrlForServer = null,
                )
            }
            runCatching {
                scraperRepo.analyze(normalized, effectiveOverride)
            }.onSuccess { result ->
                historyRepo.saveAnalyzedResult(result, normalized)
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        scrapeResult = result,
                        urlInput = if (settings.autoClearInput) "" else it.urlInput,
                    )
                }
                if (settings.autoDownload && result.options.isNotEmpty()) {
                    downloadOption(result.options.first(), bypassCellularCheck = false)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = err.message ?: "Gagal menganalisis tautan",
                    )
                }
            }
        }
    }

    fun selectServerAndAnalyze(serverId: String) {
        val url = _uiState.value.pendingUrlForServer ?: _uiState.value.urlInput
        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            _uiState.update {
                it.copy(
                    activeServerOverride = if (settings.preferredServer == "ask") null else serverId,
                    serverPromptPlatform = null,
                    pendingUrlForServer = null,
                    urlInput = url,
                )
            }
            analyzeCurrentInput(serverOverride = serverId)
        }
    }

    fun dismissServerPrompt() {
        _uiState.update { it.copy(serverPromptPlatform = null, pendingUrlForServer = null) }
    }

    fun playLiveResultInFullPlayer(res: ScrapeResult) {
        val playable = res.options.firstOrNull {
            it.type == "VIDEO" && !it.isAudio && it.url.startsWith("http")
        } ?: res.options.firstOrNull {
            (it.isAudio || it.type == "MP3") && it.url.startsWith("http")
        } ?: res.options.firstOrNull { it.url.startsWith("http") }
        if (playable == null) {
            _toasts.tryEmit("Tidak ada aliran media langsung yang dapat diputar")
            return
        }
        val isVideo = !playable.isAudio && playable.type != "MP3"
        playerController.playUrlStream(
            url = playable.url,
            title = res.title,
            artist = res.author.ifBlank { res.platform },
            isVideo = isVideo,
            headers = playable.headers,
            openFullPlayer = true,
        )
    }

    fun downloadOption(option: MediaOption, bypassCellularCheck: Boolean = false) {
        val result = _uiState.value.scrapeResult ?: return
        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            if (!bypassCellularCheck && settings.cellularWarning && downloadManager.isOnCellular() && !downloadManager.isOnWifi()) {
                _uiState.update { it.copy(pendingCellularOption = option) }
                return@launch
            }
            soundHaptic.triggerHaptic(settings.hapticsEnabled)
            downloadManager.enqueue(
                option = option,
                title = option.title.ifBlank { result.title },
                platform = result.platform,
                sourceUrl = result.sourceUrl,
                thumbnail = result.thumbnail,
            )
            _toasts.tryEmit("Unduhan dimulai: ${option.quality}")
        }
    }

    fun confirmCellularDownload() {
        val opt = _uiState.value.pendingCellularOption ?: return
        _uiState.update { it.copy(pendingCellularOption = null) }
        downloadOption(opt, bypassCellularCheck = true)
    }

    fun dismissCellularWarning() {
        _uiState.update { it.copy(pendingCellularOption = null) }
    }

    fun downloadAllPhotos() {
        val result = _uiState.value.scrapeResult ?: return
        val imageOptions = result.options.filter { it.type == "IMAGE" }
        if (imageOptions.isEmpty()) {
            _toasts.tryEmit("Tidak ada foto untuk diunduh")
            return
        }
        viewModelScope.launch {
            imageOptions.forEachIndexed { idx, opt ->
                downloadManager.enqueue(
                    option = opt,
                    title = "${result.title}_${idx + 1}",
                    platform = result.platform,
                    sourceUrl = result.sourceUrl,
                    thumbnail = result.thumbnail,
                )
            }
            _toasts.tryEmit("${imageOptions.size} foto ditambahkan ke antrean")
        }
    }

    fun exportCarouselAsPdf() {
        val result = _uiState.value.scrapeResult ?: return
        val imgs = result.carouselImages.ifEmpty {
            result.options.filter { it.type == "IMAGE" }.map { it.url }
        }
        if (imgs.isEmpty()) {
            _toasts.tryEmit("Tidak ada gambar untuk diekspor ke PDF")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingPdf = true, pdfProgressText = "Menyiapkan PDF…") }
            runCatching {
                storageHelper.exportCarouselToPdf(
                    imageUrls = imgs,
                    title = result.title,
                    platform = result.platform,
                    http = container.httpClientProvider,
                    historyRepo = historyRepo,
                    onProgress = { cur, total ->
                        _uiState.update { it.copy(pdfProgressText = "Memproses gambar $cur / $total…") }
                    }
                )
            }.onSuccess { saved ->
                _toasts.tryEmit("PDF tersimpan: ${saved.displayPath}")
            }.onFailure { err ->
                _toasts.tryEmit(err.message ?: "Gagal mengekspor PDF")
            }
            _uiState.update { it.copy(isExportingPdf = false, pdfProgressText = "") }
        }
    }

    private fun startBatchAnalysis(raw: String) {
        val urls = ShareTextParser.extractAllHttpUrls(raw)
        if (urls.isEmpty()) {
            _toasts.tryEmit("Tidak ada URL valid ditemukan pada mode massal")
            return
        }
        batchJob?.cancel()
        val initial = urls.map { BatchItemState(it) }
        _uiState.update {
            it.copy(
                batchItems = initial,
                isBatchRunning = true,
                showBatchModal = true,
            )
        }
        val override = _uiState.value.activeServerOverride
        batchJob = viewModelScope.launch {
            urls.forEachIndexed { idx, u ->
                updateBatchItem(idx) { it.copy(status = "Menganalisis…") }
                try {
                    val res = scraperRepo.analyze(u, override)
                    historyRepo.saveAnalyzedResult(res, u)
                    updateBatchItem(idx) { it.copy(status = "Siap", result = res) }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    updateBatchItem(idx) { it.copy(status = "Gagal", error = e.message) }
                }
            }
            _uiState.update { it.copy(isBatchRunning = false) }
        }
    }

    fun downloadAllBatchResults() {
        viewModelScope.launch {
            val settings = settingsRepo.currentSettings()
            val ready = _uiState.value.batchItems.filter { it.result != null }
            if (ready.isEmpty()) {
                _toasts.tryEmit("Belum ada item yang siap diunduh")
                return@launch
            }
            var count = 0
            for (item in ready) {
                val res = item.result ?: continue
                if (res.isPhotoPost && res.carouselImages.isNotEmpty()) {
                    when (settings.batchPhotoMode) {
                        "pdf" -> {
                            runCatching {
                                storageHelper.exportCarouselToPdf(
                                    imageUrls = res.carouselImages,
                                    title = res.title,
                                    platform = res.platform,
                                    http = container.httpClientProvider,
                                    historyRepo = historyRepo,
                                )
                            }
                            count++
                        }
                        "first" -> {
                            val firstImg = res.options.firstOrNull { it.type == "IMAGE" } ?: res.options.firstOrNull()
                            if (firstImg != null) {
                                downloadManager.enqueue(firstImg, res.title, res.platform, res.sourceUrl, res.thumbnail)
                                count++
                            }
                        }
                        else -> {
                            res.options.filter { it.type == "IMAGE" }.forEachIndexed { i, opt ->
                                downloadManager.enqueue(opt, "${res.title}_${i + 1}", res.platform, res.sourceUrl, res.thumbnail)
                            }
                            count++
                        }
                    }
                } else {
                    val chosen = if (settings.batchFormat == "audio") {
                        res.options.firstOrNull { it.isAudio || it.type == "MP3" } ?: res.options.firstOrNull()
                    } else {
                        res.options.firstOrNull { it.type == "VIDEO" } ?: res.options.firstOrNull()
                    }
                    if (chosen != null) {
                        downloadManager.enqueue(chosen, res.title, res.platform, res.sourceUrl, res.thumbnail)
                        count++
                    }
                }
            }
            _toasts.tryEmit("$count item massal ditambahkan ke antrean")
            _uiState.update { it.copy(showBatchModal = false) }
        }
    }

    fun cancelBatch() {
        batchJob?.cancel()
        _uiState.update { it.copy(isBatchRunning = false, showBatchModal = false) }
    }

    fun dismissBatchModal() {
        _uiState.update { it.copy(showBatchModal = false) }
    }

    private fun updateBatchItem(index: Int, transform: (BatchItemState) -> BatchItemState) {
        _uiState.update { state ->
            val list = state.batchItems.toMutableList()
            if (index in list.indices) {
                list[index] = transform(list[index])
            }
            state.copy(batchItems = list)
        }
    }
}
