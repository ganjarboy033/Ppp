package com.mori.downloader.ui.screens.tools

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.audio.AudioRenderer
import com.mori.downloader.data.audio.ExportAudioFormat
import com.mori.downloader.data.audio.MixerSettings
import com.mori.downloader.data.audio.RenderedAudioResult
import com.mori.downloader.data.audio.TrackAnalysis
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.tools.AnimeMatchItem
import com.mori.downloader.data.tools.ProcessedToolResult
import com.mori.downloader.data.tools.SniffedMediaItem
import com.mori.downloader.data.tools.TikTokProfileResult
import com.mori.downloader.data.tools.UsernameCheckResult
import com.mori.downloader.data.tools.UsernameStatus
import com.mori.downloader.data.tools.VideoEstimate
import com.mori.downloader.data.tools.VideoMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class MoriTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
) {
    VIDEO_COMPRESSOR("video_compressor", "Kompresor Video", "Perkecil ukuran MP4 dengan estimasi langsung", "Media"),
    AUDIO_EXTRACTOR("audio_extractor", "Video ke Audio", "Ekstrak trek audio M4A jernih", "Media"),
    FPS_CONVERTER("fps_converter", "Konverter FPS", "Ubah laju bingkai video 15–120 FPS", "Media"),
    IMAGE_CONVERTER("image_converter", "Konverter Gambar", "Ubah ke JPEG / PNG / WebP & ubah skala", "Media"),
    PDF_COMPRESSOR("pdf_compressor", "Kompresor PDF", "Optimalkan ukuran PDF per halaman", "Media"),
    MIXTOOLS_STUDIO("mixtools_studio", "Studio MixTools FX & 8D", "Ekspor Slowed, Reverb & Audio 8D offline + BPM", "Media"),
    WEB_SNIFFER("web_sniffer", "Pelacak Media Web", "Ekstrak aliran & tangkap via browser langsung", "Jaringan"),
    SAFELINKU("safelinku", "Pembuka Safelinku", "Lewati pengalihan sfl.gl & tautan aman", "Jaringan"),
    TIKTOK_FINDER("tiktok_finder", "Pencari Akun TikTok", "Cek UID, SecUID, statistik & avatar HD", "Pencarian"),
    ANIME_SEARCH("anime_search", "Pencari Adegan Anime", "Lacak judul anime & episode dari cuplikan", "Pencarian"),
    USERNAME_CHECKER("username_checker", "Cek Nama Pengguna", "Pindai ketersediaan di 20+ platform & domain", "Pencarian"),
}

data class PickedFileInfo(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
)

data class ToolsUiState(
    val activeTool: MoriTool? = null,

    // 1. Kompresor Video
    val vcFile: PickedFileInfo? = null,
    val vcMeta: VideoMetadata? = null,
    val vcLevel: String = "medium",
    val vcCustomScale: Float = 0.75f,
    val vcCustomBitrate: Int = 2_200_000,
    val vcMuteAudio: Boolean = false,
    val vcProgress: Int = 0,
    val vcRunning: Boolean = false,
    val vcResult: ProcessedToolResult? = null,
    val vcSavedPath: String? = null,

    // 2. Ekstrak Audio
    val aeFile: PickedFileInfo? = null,
    val aeProgress: Int = 0,
    val aeRunning: Boolean = false,
    val aeResult: ProcessedToolResult? = null,
    val aeSavedPath: String? = null,

    // 3. Konverter FPS
    val fpsFile: PickedFileInfo? = null,
    val fpsMeta: VideoMetadata? = null,
    val fpsTarget: Int = 60,
    val fpsProgress: Int = 0,
    val fpsRunning: Boolean = false,
    val fpsResult: ProcessedToolResult? = null,
    val fpsSavedPath: String? = null,

    // 4. Konverter Gambar
    val icFile: PickedFileInfo? = null,
    val icFormat: String = "webp",
    val icQuality: Int = 85,
    val icScale: Float = 1.0f,
    val icRunning: Boolean = false,
    val icResult: ProcessedToolResult? = null,
    val icSavedPath: String? = null,

    // 5. Kompresor PDF
    val pdfFile: PickedFileInfo? = null,
    val pdfLevel: String = "medium",
    val pdfProgressText: String = "",
    val pdfRunning: Boolean = false,
    val pdfResult: ProcessedToolResult? = null,
    val pdfSavedPath: String? = null,

    // 6. Pelacak Media Web
    val snifferUrl: String = "",
    val snifferLoading: Boolean = false,
    val snifferFilter: String = "all",
    val snifferItems: List<SniffedMediaItem> = emptyList(),
    val snifferError: String? = null,
    val showLiveBrowserSniffer: Boolean = false,

    // 7. Safelinku
    val sflUrl: String = "",
    val sflLoading: Boolean = false,
    val sflResolvedUrl: String? = null,
    val sflError: String? = null,

    // 8. Pencari TikTok
    val ttHandle: String = "",
    val ttLoading: Boolean = false,
    val ttProfile: TikTokProfileResult? = null,
    val ttError: String? = null,

    // 9. Pencari Anime
    val animeImageUrl: String = "",
    val animeLoading: Boolean = false,
    val animeMatches: List<AnimeMatchItem> = emptyList(),
    val animeError: String? = null,

    // 10. Cek Username
    val usernameInput: String = "",
    val usernameRunning: Boolean = false,
    val usernameResults: List<UsernameCheckResult> = emptyList(),

    // 11. Studio MixTools FX & 8D Offline
    val mxFile: PickedFileInfo? = null,
    val mxAnalyzing: Boolean = false,
    val mxAnalysis: TrackAnalysis? = null,
    val mxPreset: String = "slowed_reverb",
    val mxSpeedPercent: Int = 85,
    val mxKeepPitch: Boolean = false,
    val mxReverbEnabled: Boolean = true,
    val mxReverbWet: Float = 0.48f,
    val mxReverbRoom: Float = 0.72f,
    val mx8dEnabled: Boolean = true,
    val mxRotationSec: Float = 12f,
    val mxFormat: ExportAudioFormat = ExportAudioFormat.M4A,
    val mxProgress: Int = 0,
    val mxRunning: Boolean = false,
    val mxResult: RenderedAudioResult? = null,
) {
    fun currentVideoEstimate(engine: com.mori.downloader.data.tools.MediaToolsEngine): VideoEstimate? {
        val meta = vcMeta ?: return null
        return engine.estimateVideoCompression(
            originalSize = meta.sizeBytes,
            durationSec = meta.durationSec,
            level = vcLevel,
            customScale = vcCustomScale,
            customBitrate = vcCustomBitrate,
            muteAudio = vcMuteAudio,
        )
    }
}

class ToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MoriApplication).container
    val mediaEngine = container.mediaToolsEngine
    val networkEngine = container.networkToolsEngine
    private val downloadManager = container.downloadManager
    private val settingsRepo = container.settingsRepository
    private val soundHaptic = container.soundAndHapticHelper
    private val playerController = container.playerController

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private var activeMediaJob: Job? = null
    private var usernameJob: Job? = null

    fun openTool(tool: MoriTool?) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    private suspend fun resolveUriInfo(uri: Uri, fallbackName: String): PickedFileInfo =
        withContext(Dispatchers.IO) {
            var name = fallbackName
            var size = 0L
            runCatching {
                getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: fallbackName
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
            }
            if (size <= 0L) {
                size = runCatching {
                    getApplication<Application>().contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
                }.getOrDefault(0L)
            }
            PickedFileInfo(uri, name, size.coerceAtLeast(0L))
        }

    // ---- 1. Kompresor Video ----
    fun onVideoPickedForCompression(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "video.mp4")
            val meta = runCatching { mediaEngine.getVideoMetadata(uri, info.name, info.sizeBytes) }.getOrNull()
            _uiState.update {
                it.copy(vcFile = info, vcMeta = meta, vcResult = null, vcSavedPath = null, vcProgress = 0)
            }
        }
    }

    fun updateVcSettings(
        level: String = _uiState.value.vcLevel,
        scale: Float = _uiState.value.vcCustomScale,
        bitrate: Int = _uiState.value.vcCustomBitrate,
        muteAudio: Boolean = _uiState.value.vcMuteAudio,
    ) {
        _uiState.update {
            it.copy(vcLevel = level, vcCustomScale = scale, vcCustomBitrate = bitrate, vcMuteAudio = muteAudio)
        }
    }

    fun runVideoCompression() {
        val file = _uiState.value.vcFile ?: return
        val meta = _uiState.value.vcMeta ?: VideoMetadata(10.0, 1280, 720, file.sizeBytes, file.name)
        activeMediaJob?.cancel()
        activeMediaJob = viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(vcRunning = true, vcProgress = 0, vcResult = null, vcSavedPath = null) }
            runCatching {
                mediaEngine.compressVideo(
                    inputUri = file.uri,
                    meta = meta,
                    level = s.vcLevel,
                    customScale = s.vcCustomScale,
                    customBitrate = s.vcCustomBitrate,
                    muteAudio = s.vcMuteAudio,
                    onProgress = { pct -> _uiState.update { st -> st.copy(vcProgress = pct) } },
                )
            }.onSuccess { res ->
                _uiState.update { it.copy(vcRunning = false, vcResult = res, vcProgress = 100) }
                notifyDone()
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update { it.copy(vcRunning = false) }
                    _toasts.tryEmit(err.message ?: "Kompresi video gagal")
                }
            }
        }
    }

    fun saveVcOutput() = saveProcessedResult(_uiState.value.vcResult, _uiState.value.vcFile?.name ?: "kompres_video") { saved ->
        _uiState.update { it.copy(vcSavedPath = saved) }
    }

    // ---- 2. Video ke Audio ----
    fun onVideoPickedForAudio(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "video.mp4")
            _uiState.update { it.copy(aeFile = info, aeResult = null, aeSavedPath = null, aeProgress = 0) }
        }
    }

    fun runAudioExtraction() {
        val file = _uiState.value.aeFile ?: return
        activeMediaJob?.cancel()
        activeMediaJob = viewModelScope.launch {
            _uiState.update { it.copy(aeRunning = true, aeProgress = 0, aeResult = null, aeSavedPath = null) }
            runCatching {
                mediaEngine.extractAudio(
                    inputUri = file.uri,
                    originalSize = file.sizeBytes,
                    onProgress = { pct -> _uiState.update { st -> st.copy(aeProgress = pct) } },
                )
            }.onSuccess { res ->
                _uiState.update { it.copy(aeRunning = false, aeResult = res, aeProgress = 100) }
                notifyDone()
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update { it.copy(aeRunning = false) }
                    _toasts.tryEmit(err.message ?: "Ekstraksi audio gagal")
                }
            }
        }
    }

    fun saveAeOutput() = saveProcessedResult(_uiState.value.aeResult, _uiState.value.aeFile?.name ?: "ekstrak_audio") { saved ->
        _uiState.update { it.copy(aeSavedPath = saved) }
    }

    // ---- 3. Konverter FPS ----
    fun onVideoPickedForFps(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "video.mp4")
            val meta = runCatching { mediaEngine.getVideoMetadata(uri, info.name, info.sizeBytes) }.getOrNull()
            _uiState.update { it.copy(fpsFile = info, fpsMeta = meta, fpsResult = null, fpsSavedPath = null, fpsProgress = 0) }
        }
    }

    fun setTargetFps(fps: Int) {
        _uiState.update { it.copy(fpsTarget = fps.coerceIn(1, 120)) }
    }

    fun runFpsConversion() {
        val file = _uiState.value.fpsFile ?: return
        val meta = _uiState.value.fpsMeta ?: VideoMetadata(10.0, 1280, 720, file.sizeBytes, file.name)
        activeMediaJob?.cancel()
        activeMediaJob = viewModelScope.launch {
            _uiState.update { it.copy(fpsRunning = true, fpsProgress = 0, fpsResult = null, fpsSavedPath = null) }
            runCatching {
                mediaEngine.convertVideoFps(
                    inputUri = file.uri,
                    meta = meta,
                    targetFps = _uiState.value.fpsTarget,
                    onProgress = { pct -> _uiState.update { st -> st.copy(fpsProgress = pct) } },
                )
            }.onSuccess { res ->
                _uiState.update { it.copy(fpsRunning = false, fpsResult = res, fpsProgress = 100) }
                notifyDone()
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update { it.copy(fpsRunning = false) }
                    _toasts.tryEmit(err.message ?: "Konversi FPS gagal")
                }
            }
        }
    }

    fun saveFpsOutput() = saveProcessedResult(_uiState.value.fpsResult, _uiState.value.fpsFile?.name ?: "konversi_fps") { saved ->
        _uiState.update { it.copy(fpsSavedPath = saved) }
    }

    // ---- 4. Konverter Gambar ----
    fun onImagePickedForConversion(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "gambar.jpg")
            _uiState.update { it.copy(icFile = info, icResult = null, icSavedPath = null) }
        }
    }

    fun updateIcSettings(
        format: String = _uiState.value.icFormat,
        quality: Int = _uiState.value.icQuality,
        scale: Float = _uiState.value.icScale,
    ) {
        _uiState.update { it.copy(icFormat = format, icQuality = quality, icScale = scale) }
    }

    fun runImageConversion() {
        val file = _uiState.value.icFile ?: return
        viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(icRunning = true, icResult = null, icSavedPath = null) }
            runCatching {
                mediaEngine.convertImage(file.uri, file.sizeBytes, s.icFormat, s.icQuality, s.icScale)
            }.onSuccess { res ->
                _uiState.update { it.copy(icRunning = false, icResult = res) }
                notifyDone()
            }.onFailure { err ->
                _uiState.update { it.copy(icRunning = false) }
                _toasts.tryEmit(err.message ?: "Konversi gambar gagal")
            }
        }
    }

    fun saveIcOutput() = saveProcessedResult(_uiState.value.icResult, _uiState.value.icFile?.name ?: "gambar_hasil") { saved ->
        _uiState.update { it.copy(icSavedPath = saved) }
    }

    // ---- 5. Kompresor PDF ----
    fun onPdfPicked(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "dokumen.pdf")
            _uiState.update { it.copy(pdfFile = info, pdfResult = null, pdfSavedPath = null, pdfProgressText = "") }
        }
    }

    fun setPdfLevel(level: String) {
        _uiState.update { it.copy(pdfLevel = level) }
    }

    fun runPdfCompression() {
        val file = _uiState.value.pdfFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(pdfRunning = true, pdfProgressText = "Menyiapkan PDF…", pdfResult = null, pdfSavedPath = null) }
            runCatching {
                mediaEngine.compressPdf(
                    inputUri = file.uri,
                    originalSize = file.sizeBytes,
                    level = _uiState.value.pdfLevel,
                    onProgress = { cur, total ->
                        _uiState.update { st -> st.copy(pdfProgressText = "Mengoptimalkan halaman $cur dari $total…") }
                    },
                )
            }.onSuccess { res ->
                _uiState.update { it.copy(pdfRunning = false, pdfResult = res, pdfProgressText = "Selesai") }
                notifyDone()
            }.onFailure { err ->
                _uiState.update { it.copy(pdfRunning = false, pdfProgressText = "") }
                _toasts.tryEmit(err.message ?: "Kompresi PDF gagal")
            }
        }
    }

    fun savePdfOutput() = saveProcessedResult(_uiState.value.pdfResult, _uiState.value.pdfFile?.name ?: "pdf_kompres") { saved ->
        _uiState.update { it.copy(pdfSavedPath = saved) }
    }

    private fun saveProcessedResult(
        result: ProcessedToolResult?,
        baseName: String,
        onSaved: (String) -> Unit,
    ) {
        if (result == null) return
        viewModelScope.launch {
            runCatching {
                mediaEngine.saveToolOutput(result, baseName)
            }.onSuccess { saved ->
                onSaved(saved.displayPath)
                _toasts.tryEmit("Tersimpan ke ${saved.displayPath}")
                notifyDone()
            }.onFailure { err ->
                _toasts.tryEmit(err.message ?: "Gagal menyimpan berkas hasil")
            }
        }
    }

    // ---- 6. Pelacak Media Web ----
    fun updateSnifferUrl(url: String) = _uiState.update { it.copy(snifferUrl = url, snifferError = null) }
    fun setSnifferFilter(filter: String) = _uiState.update { it.copy(snifferFilter = filter) }
    fun setLiveBrowserSnifferOpen(open: Boolean) = _uiState.update { it.copy(showLiveBrowserSniffer = open) }

    fun runStaticSniff() {
        val url = _uiState.value.snifferUrl.trim()
        if (url.isBlank()) {
            _toasts.tryEmit("Masukkan URL halaman web untuk dipindai")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(snifferLoading = true, snifferError = null) }
            runCatching {
                networkEngine.sniffPageMedia(url)
            }.onSuccess { items ->
                _uiState.update { it.copy(snifferLoading = false, snifferItems = items) }
                if (items.isEmpty()) _toasts.tryEmit("Tidak ditemukan media langsung — coba Browser Langsung")
            }.onFailure { err ->
                _uiState.update { it.copy(snifferLoading = false, snifferError = err.message ?: "Gagal memindai halaman") }
            }
        }
    }

    fun addCapturedSnifferItem(item: SniffedMediaItem) {
        _uiState.update { state ->
            if (state.snifferItems.any { it.url == item.url }) state
            else state.copy(snifferItems = listOf(item) + state.snifferItems)
        }
    }

    fun downloadSniffedItem(item: SniffedMediaItem) {
        val type = when (item.type.lowercase()) {
            "audio" -> "MP3"
            "image" -> "IMAGE"
            else -> "VIDEO"
        }
        val title = item.url.substringAfterLast('/').substringBefore('?').ifBlank { "media_pelacak" }
        downloadManager.enqueue(
            option = MediaOption(
                id = "sniff_${item.url.hashCode()}",
                title = title,
                quality = item.source,
                type = type,
                url = item.url,
                isAudio = type == "MP3",
            ),
            title = title,
            platform = "Pelacak",
            sourceUrl = _uiState.value.snifferUrl.ifBlank { item.url },
        )
        _toasts.tryEmit("Unduhan ditambahkan ke antrean")
    }

    // ---- 7. Pembuka Safelinku ----
    fun updateSflUrl(url: String) = _uiState.update { it.copy(sflUrl = url, sflError = null) }

    fun resolveSafelinku() {
        val url = _uiState.value.sflUrl.trim()
        if (url.isBlank()) {
            _toasts.tryEmit("Tempel tautan Safelinku / sfl.gl terlebih dahulu")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(sflLoading = true, sflError = null, sflResolvedUrl = null) }
            runCatching { networkEngine.resolveSafelinku(url) }
                .onSuccess { dest ->
                    _uiState.update { it.copy(sflLoading = false, sflResolvedUrl = dest) }
                    notifyDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(sflLoading = false, sflError = err.message ?: "Gagal membuka tautan tujuan") }
                }
        }
    }

    // ---- 8. Pencari TikTok ----
    fun updateTtHandle(handle: String) = _uiState.update { it.copy(ttHandle = handle, ttError = null) }

    fun lookupTikTokUser() {
        val handle = _uiState.value.ttHandle.trim()
        if (handle.isBlank()) {
            _toasts.tryEmit("Masukkan username atau tautan profil TikTok")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(ttLoading = true, ttError = null, ttProfile = null) }
            runCatching { networkEngine.lookupTikTokUser(handle) }
                .onSuccess { prof ->
                    _uiState.update { it.copy(ttLoading = false, ttProfile = prof) }
                    notifyDone()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(ttLoading = false, ttError = err.message ?: "Pencarian akun gagal") }
                }
        }
    }

    fun downloadTikTokAvatar() {
        val prof = _uiState.value.ttProfile ?: return
        if (prof.avatarUrl.isBlank()) return
        downloadManager.enqueue(
            option = MediaOption(
                id = "tt_avatar_${prof.username}",
                title = "${prof.username}_avatar",
                quality = "Avatar HD",
                type = "IMAGE",
                url = prof.avatarUrl,
                formatHint = "jpg",
            ),
            title = "${prof.username}_avatar",
            platform = "TikTok",
            sourceUrl = "https://www.tiktok.com/@${prof.username}",
            thumbnail = prof.avatarUrl,
        )
        _toasts.tryEmit("Unduhan avatar dimulai")
    }

    // ---- 9. Pencari Adegan Anime ----
    fun updateAnimeUrl(url: String) = _uiState.update { it.copy(animeImageUrl = url, animeError = null) }

    fun searchAnimeByUrl() {
        val url = _uiState.value.animeImageUrl.trim()
        if (url.isBlank()) {
            _toasts.tryEmit("Masukkan URL gambar atau unggah cuplikan layar")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(animeLoading = true, animeError = null, animeMatches = emptyList()) }
            runCatching { networkEngine.searchAnimeByUrl(url) }
                .onSuccess { list ->
                    _uiState.update { it.copy(animeLoading = false, animeMatches = list) }
                    if (list.isEmpty()) _toasts.tryEmit("Tidak ditemukan adegan anime yang cocok")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(animeLoading = false, animeError = err.message ?: "Pencarian gagal") }
                }
        }
    }

    fun searchAnimeByPickedUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(animeLoading = true, animeError = null, animeMatches = emptyList()) }
            runCatching {
                val cr = getApplication<Application>().contentResolver
                val mime = cr.getType(uri) ?: "image/jpeg"
                val bytes = withContext(Dispatchers.IO) {
                    cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Tidak dapat membaca gambar")
                }
                networkEngine.searchAnimeByBytes(bytes, mime)
            }.onSuccess { list ->
                _uiState.update { it.copy(animeLoading = false, animeMatches = list) }
                if (list.isEmpty()) _toasts.tryEmit("Tidak ditemukan adegan anime yang cocok")
            }.onFailure { err ->
                _uiState.update { it.copy(animeLoading = false, animeError = err.message ?: "Unggah & cari gagal") }
            }
        }
    }

    fun previewAnimeClip(match: AnimeMatchItem) {
        if (match.videoUrl.isBlank()) return
        playerController.playUrlStream(
            url = match.videoUrl,
            title = "${match.title} (Ep ${match.episode})",
            artist = "Pencari Anime • ${match.timestamp}",
            isVideo = true,
            openFullPlayer = true,
        )
    }

    fun downloadAnimeClip(match: AnimeMatchItem) {
        if (match.videoUrl.isBlank()) return
        downloadManager.enqueue(
            option = MediaOption(
                id = "anime_${match.videoUrl.hashCode()}",
                title = "${match.title}_ep${match.episode}",
                quality = "Klip Adegan",
                type = "VIDEO",
                url = match.videoUrl,
                formatHint = "mp4",
            ),
            title = "${match.title} Ep ${match.episode}",
            platform = "AnimeSearch",
            sourceUrl = match.anilistUrl.ifBlank { match.videoUrl },
            thumbnail = match.imageUrl,
        )
        _toasts.tryEmit("Unduhan klip ditambahkan ke antrean")
    }

    // ---- 10. Cek Nama Pengguna ----
    fun updateUsernameInput(value: String) = _uiState.update { it.copy(usernameInput = value) }

    fun runUsernameCheck() {
        val raw = _uiState.value.usernameInput.trim()
        if (raw.isBlank()) {
            _toasts.tryEmit("Masukkan nama pengguna untuk diperiksa")
            return
        }
        usernameJob?.cancel()
        val initial = networkEngine.checkerSpecs.map { spec ->
            UsernameCheckResult(
                spec = spec,
                status = UsernameStatus.CHECKING,
                profileUrl = spec.urlTemplate.replace("{u}", raw.trimStart('@')),
            )
        }
        _uiState.update { it.copy(usernameRunning = true, usernameResults = initial) }
        usernameJob = viewModelScope.launch {
            networkEngine.checkAllUsernames(raw).collect { result ->
                _uiState.update { state ->
                    val updated = state.usernameResults.map {
                        if (it.spec.id == result.spec.id) result else it
                    }
                    state.copy(usernameResults = updated)
                }
            }
            _uiState.update { it.copy(usernameRunning = false) }
        }
    }

    // ---- 11. Studio MixTools FX & 8D Offline ----
    fun onAudioPickedForMixTools(uri: Uri) {
        viewModelScope.launch {
            val info = resolveUriInfo(uri, "audio.mp3")
            _uiState.update {
                it.copy(mxFile = info, mxAnalysis = null, mxAnalyzing = true, mxResult = null, mxProgress = 0)
            }
            val analysis = runCatching {
                AudioRenderer.analyzeBpmAndKey(getApplication(), uri)
            }.getOrNull()
            _uiState.update { it.copy(mxAnalyzing = false, mxAnalysis = analysis) }
        }
    }

    fun applyMixToolsPreset(presetId: String) {
        _uiState.update { state ->
            when (presetId) {
                "slowed_reverb" -> state.copy(
                    mxPreset = presetId,
                    mxSpeedPercent = 85,
                    mxKeepPitch = false,
                    mxReverbEnabled = true,
                    mxReverbWet = 0.50f,
                    mxReverbRoom = 0.78f,
                    mx8dEnabled = true,
                    mxRotationSec = 14f,
                )
                "8d_klasik" -> state.copy(
                    mxPreset = presetId,
                    mxSpeedPercent = 100,
                    mxKeepPitch = true,
                    mxReverbEnabled = true,
                    mxReverbWet = 0.28f,
                    mxReverbRoom = 0.55f,
                    mx8dEnabled = true,
                    mxRotationSec = 10f,
                )
                "nightcore" -> state.copy(
                    mxPreset = presetId,
                    mxSpeedPercent = 122,
                    mxKeepPitch = false,
                    mxReverbEnabled = false,
                    mxReverbWet = 0.15f,
                    mxReverbRoom = 0.35f,
                    mx8dEnabled = false,
                    mxRotationSec = 8f,
                )
                else -> state.copy(mxPreset = "custom")
            }
        }
    }

    fun updateMixToolsConfig(
        speedPercent: Int = _uiState.value.mxSpeedPercent,
        keepPitch: Boolean = _uiState.value.mxKeepPitch,
        reverbEnabled: Boolean = _uiState.value.mxReverbEnabled,
        reverbWet: Float = _uiState.value.mxReverbWet,
        reverbRoom: Float = _uiState.value.mxReverbRoom,
        is8dEnabled: Boolean = _uiState.value.mx8dEnabled,
        format: ExportAudioFormat = _uiState.value.mxFormat,
    ) {
        _uiState.update {
            it.copy(
                mxPreset = if (speedPercent != it.mxSpeedPercent || reverbEnabled != it.mxReverbEnabled || is8dEnabled != it.mx8dEnabled) "custom" else it.mxPreset,
                mxSpeedPercent = speedPercent.coerceIn(60, 140),
                mxKeepPitch = keepPitch,
                mxReverbEnabled = reverbEnabled,
                mxReverbWet = reverbWet.coerceIn(0f, 1f),
                mxReverbRoom = reverbRoom.coerceIn(0f, 1f),
                mx8dEnabled = is8dEnabled,
                mxFormat = format,
            )
        }
    }

    fun runMixToolsExport() {
        val file = _uiState.value.mxFile ?: return
        activeMediaJob?.cancel()
        activeMediaJob = viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(mxRunning = true, mxProgress = 5, mxResult = null) }
            val mixerConfig = MixerSettings(
                enabled = true,
                pathId = if (s.mx8dEnabled) "lingkaran" else "center",
                width = if (s.mx8dEnabled) 1f else 0f,
                rotationSeconds = s.mxRotationSec,
                orbitSpeedHz = 1f / s.mxRotationSec,
                tempo = s.mxSpeedPercent / 100f,
                keepPitch = s.mxKeepPitch,
                reverbMix = if (s.mxReverbEnabled) s.mxReverbWet * 0.65f else 0f,
                reverbDecay = if (s.mxReverbEnabled) 1.0f + s.mxReverbRoom * 5.2f else 1.0f,
                roomPresetId = if (s.mxReverbEnabled && s.mxReverbRoom > 0.7f) "cathedral" else "custom",
                bassDb = if (s.mxSpeedPercent <= 92) 3.5f else 1.5f,
            )
            AudioRenderer.renderWithEffects(
                context = getApplication(),
                sourceUri = file.uri,
                title = file.name.substringBeforeLast('.'),
                format = s.mxFormat,
                settings = mixerConfig,
                applyDsp = true,
                onProgress = { pct -> _uiState.update { st -> st.copy(mxProgress = (pct * 100f).roundToInt()) } },
            ).onSuccess { res ->
                _uiState.update { it.copy(mxRunning = false, mxResult = res, mxProgress = 100) }
                notifyDone()
                _toasts.tryEmit("Remix selesai: ${res.displayPath}")
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update { it.copy(mxRunning = false) }
                    _toasts.tryEmit(err.message ?: "Gagal merender audio MixTools")
                }
            }
        }
    }

    fun playMixToolsResult() {
        val res = _uiState.value.mxResult ?: return
        playerController.playMediaItem(
            GalleryMediaItem(
                id = res.uriString,
                uriString = res.uriString,
                name = res.fileName,
                displayPath = res.displayPath,
                category = MediaCategory.AUDIO,
                sizeBytes = res.sizeBytes,
                dateModifiedMillis = System.currentTimeMillis(),
                artist = "Studio MixTools Alisa",
                mimeType = if (res.fileName.endsWith(".wav", true)) "audio/wav" else "audio/mp4",
            ),
            openFullPlayer = true,
        )
    }

    private suspend fun notifyDone() {
        val settings = settingsRepo.currentSettings()
        soundHaptic.triggerHaptic(settings.hapticsEnabled)
        soundHaptic.playCompletionSound(settings.soundEnabled, settings.soundPack)
    }

    override fun onCleared() {
        super.onCleared()
        activeMediaJob?.cancel()
        usernameJob?.cancel()
    }
}
