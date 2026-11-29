package com.mori.downloader.ui.screens.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mori.downloader.BuildConfig
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.model.AnimSpeedPreset
import com.mori.downloader.data.model.AppFontPreset
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.CornerPreset
import com.mori.downloader.data.model.GlassPreset
import com.mori.downloader.data.model.LiveBgShape
import com.mori.downloader.data.model.LockTypePreset
import com.mori.downloader.data.model.SkinManifest
import com.mori.downloader.data.model.SoundPackPreset
import com.mori.downloader.data.model.TextSizePreset
import com.mori.downloader.data.scraper.ScraperUpdateCheckResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class SettingsSubPage(val title: String) {
    LOOK_FEEL("Tampilan & Skin"),
    STORAGE("Penyimpanan & Unduhan"),
    GENERAL_PRIVACY("Umum, Pemutaran & Privasi"),
    NETWORK("Jaringan, Server & Scraper"),
    ABOUT("Tentang & Bantuan"),
}

data class UpdateCheckResult(
    val latestTag: String,
    val releaseUrl: String,
    val isNewer: Boolean,
    val notes: String,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MoriApplication).container
    private val settingsRepo = container.settingsRepository
    private val historyRepo = container.historyRepository
    private val storageHelper = container.mediaStorageHelper
    private val httpProvider = container.httpClientProvider
    private val soundHaptic = container.soundAndHapticHelper
    val skinEngine = container.skinTemplateEngine
    val scraperUpdater = container.scraperManifestUpdater
    private val json = Json { ignoreUnknownKeys = true }

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _activePage = MutableStateFlow<SettingsSubPage?>(null)
    val activePage: StateFlow<SettingsSubPage?> = _activePage.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _latencyText = MutableStateFlow<String?>(null)
    val latencyText: StateFlow<String?> = _latencyText.asStateFlow()

    private val _isCheckingLatency = MutableStateFlow(false)
    val isCheckingLatency: StateFlow<Boolean> = _isCheckingLatency.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isCheckingScraper = MutableStateFlow(false)
    val isCheckingScraper: StateFlow<Boolean> = _isCheckingScraper.asStateFlow()

    private val _updateResult = MutableStateFlow<UpdateCheckResult?>(null)
    val updateResult: StateFlow<UpdateCheckResult?> = _updateResult.asStateFlow()

    private val _remoteSkins = MutableStateFlow<List<SkinManifest>>(emptyList())
    val remoteSkins: StateFlow<List<SkinManifest>> = _remoteSkins.asStateFlow()

    private val _isLoadingSkinCatalog = MutableStateFlow(false)
    val isLoadingSkinCatalog: StateFlow<Boolean> = _isLoadingSkinCatalog.asStateFlow()

    private val _isInstallingSkin = MutableStateFlow(false)
    val isInstallingSkin: StateFlow<Boolean> = _isInstallingSkin.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    init {
        refreshCacheSize()
    }

    fun openPage(page: SettingsSubPage?) {
        _activePage.value = page
        if (page == SettingsSubPage.STORAGE) refreshCacheSize()
    }

    fun refreshCacheSize() {
        _cacheSizeBytes.value = storageHelper.calculateCacheSizeBytes()
    }

    fun clearCache() {
        viewModelScope.launch {
            storageHelper.clearAppCache()
            refreshCacheSize()
            _toasts.tryEmit("Tembolok sementara berhasil dibersihkan")
        }
    }

    fun wipeAllHistory() {
        viewModelScope.launch {
            historyRepo.clearAll()
            _toasts.tryEmit("Seluruh catatan riwayat dihapus")
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            settingsRepo.resetSettingsPreservingStatsAndHistory()
            _toasts.tryEmit("Setelan dikembalikan ke bawaan")
        }
    }

    fun onCustomTreeUriPicked(uri: Uri?) {
        if (uri == null) return
        val cr = getApplication<Application>().contentResolver
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            cr.takePersistableUriPermission(uri, flags)
        }
        viewModelScope.launch {
            settingsRepo.setCustomTreeUri(uri.toString())
            _toasts.tryEmit("Folder penyimpanan khusus dipilih")
        }
    }

    fun clearCustomTreeUri() {
        viewModelScope.launch {
            settingsRepo.setCustomTreeUri("")
            _toasts.tryEmit("Kembali menggunakan folder MediaStore bawaan")
        }
    }

    fun setDarkMode(v: Boolean) = viewModelScope.launch { settingsRepo.setDarkMode(v) }
    fun setLiveBgEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setLiveBgEnabled(v) }
    fun setLiveBgShape(v: LiveBgShape) = viewModelScope.launch { settingsRepo.setLiveBgShape(v) }
    fun setLiveBgBrightness(v: Float) = viewModelScope.launch { settingsRepo.setLiveBgBrightness(v) }
    fun setLiveBgSpeed(v: Float) = viewModelScope.launch { settingsRepo.setLiveBgSpeed(v) }
    fun setAppFont(v: AppFontPreset) = viewModelScope.launch { settingsRepo.setAppFont(v) }
    fun setTextSize(v: TextSizePreset) = viewModelScope.launch { settingsRepo.setTextSize(v) }
    fun setCornerStyle(v: CornerPreset) = viewModelScope.launch { settingsRepo.setCornerStyle(v) }
    fun setGlassmorphism(v: GlassPreset) = viewModelScope.launch { settingsRepo.setGlassmorphism(v) }
    fun setAnimSpeed(v: AnimSpeedPreset) = viewModelScope.launch { settingsRepo.setAnimSpeed(v) }
    fun setCompactMode(v: Boolean) = viewModelScope.launch { settingsRepo.setCompactMode(v) }
    fun setShowGalleryTab(v: Boolean) = viewModelScope.launch { settingsRepo.setShowGalleryTab(v) }
    fun setShowToolsTab(v: Boolean) = viewModelScope.launch { settingsRepo.setShowToolsTab(v) }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepo.setHapticsEnabled(v)
        if (v) soundHaptic.triggerHaptic(true)
    }

    fun setSoundEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setSoundEnabled(v) }
    fun setSoundPack(v: SoundPackPreset) = viewModelScope.launch {
        settingsRepo.setSoundPack(v)
        soundHaptic.playCompletionSound(true, v)
    }

    // ---- Skin & Splash Screen ----
    fun setSplashScreenEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setSplashScreenEnabled(v) }
    fun setLivePreviewEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setLivePreviewEnabled(v) }
    fun setAutoDownloadSkinEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoDownloadSkinEnabled(v) }
    fun setSkinRepoUrl(url: String) = viewModelScope.launch { settingsRepo.setSkinRepoUrl(url) }
    fun setDynamicIslandOverlayEnabled(v: Boolean) = viewModelScope.launch { settingsRepo.setDynamicIslandOverlayEnabled(v) }

    fun applyBuiltinSkin(skinId: String) {
        viewModelScope.launch {
            skinEngine.applyBuiltinSkin(skinId)
            _toasts.tryEmit("Tema skin diterapkan")
        }
    }

    fun fetchGithubSkinCatalog(repoUrl: String) {
        viewModelScope.launch {
            settingsRepo.setSkinRepoUrl(repoUrl)
            _isLoadingSkinCatalog.value = true
            skinEngine.fetchGithubCatalog(repoUrl)
                .onSuccess { index ->
                    _remoteSkins.value = index.skins
                    if (index.skins.isEmpty()) {
                        _toasts.tryEmit("Katalog kosong atau tidak ada skin terdaftar")
                    } else if (settings.value.autoDownloadSkinEnabled) {
                        val first = index.skins.first()
                        installRemoteSkin(first)
                    } else {
                        _toasts.tryEmit("Ditemukan ${index.skins.size} skin dari GitHub. Ketuk Pasang untuk memilih.")
                    }
                }
                .onFailure { err ->
                    _toasts.tryEmit(err.message ?: "Gagal memuat katalog skin GitHub")
                }
            _isLoadingSkinCatalog.value = false
        }
    }

    fun installRemoteSkin(skin: SkinManifest) {
        viewModelScope.launch {
            _isInstallingSkin.value = true
            skinEngine.installRemoteSkin(skin)
                .onSuccess { installed ->
                    _toasts.tryEmit("Skin \"${installed.name}\" berhasil dipasang")
                }
                .onFailure { err ->
                    _toasts.tryEmit(err.message ?: "Gagal memasang skin")
                }
            _isInstallingSkin.value = false
        }
    }

    fun importSkinFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _isInstallingSkin.value = true
            skinEngine.importSkinFromLocalUri(uri)
                .onSuccess { installed ->
                    _toasts.tryEmit("Skin lokal \"${installed.name}\" berhasil dipasang")
                }
                .onFailure { err ->
                    _toasts.tryEmit(err.message ?: "Berkas skin tidak valid (.json/.alisa-skin/.zip)")
                }
            _isInstallingSkin.value = false
        }
    }

    fun setDownloadSubfolder(v: String) = viewModelScope.launch { settingsRepo.setDownloadSubfolder(v) }
    fun setMusicSubfolder(v: String) = viewModelScope.launch { settingsRepo.setMusicSubfolder(v) }
    fun setFilenameTemplate(v: String) = viewModelScope.launch { settingsRepo.setFilenameTemplate(v) }
    fun setCustomFilenamePattern(v: String) = viewModelScope.launch { settingsRepo.setCustomFilenamePattern(v) }
    fun setOverwriteMode(v: String) = viewModelScope.launch { settingsRepo.setOverwriteMode(v) }
    fun setConcurrentLimit(v: Int) = viewModelScope.launch { settingsRepo.setConcurrentLimit(v) }
    fun setAutoFolderPerPlatform(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoFolderPerPlatform(v) }
    fun setBatchFormat(v: String) = viewModelScope.launch { settingsRepo.setBatchFormat(v) }
    fun setBatchPhotoMode(v: String) = viewModelScope.launch { settingsRepo.setBatchPhotoMode(v) }

    fun setLockConfig(type: LockTypePreset, enabled: Boolean, rawPin: String? = null) {
        viewModelScope.launch {
            settingsRepo.setLockConfig(type, enabled, rawPin)
            _toasts.tryEmit(if (enabled) "Kunci Privasi diaktifkan (${type.label})" else "Kunci Privasi dinonaktifkan")
        }
    }

    fun setAutoPaste(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoPaste(v) }
    fun setAutoAnalyze(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoAnalyze(v) }
    fun setAutoDownload(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoDownload(v) }
    fun setAutoClearInput(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoClearInput(v) }
    fun setIncognitoMode(v: Boolean) = viewModelScope.launch { settingsRepo.setIncognitoMode(v) }
    fun setKeepScreenAwake(v: Boolean) = viewModelScope.launch { settingsRepo.setKeepScreenAwake(v) }
    fun setAutoPlay(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoPlay(v) }
    fun setAutoLoop(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoLoop(v) }
    fun setHistoryLimit(v: Int) = viewModelScope.launch { settingsRepo.setHistoryLimit(v) }
    fun setAutoClearHistoryDays(v: Int) = viewModelScope.launch { settingsRepo.setAutoClearHistoryDays(v) }

    fun setPreferredServer(v: String) = viewModelScope.launch { settingsRepo.setPreferredServer(v) }
    fun setAutoRetry(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoRetry(v) }
    fun setMaxRetries(v: Int) = viewModelScope.launch { settingsRepo.setMaxRetries(v) }
    fun setRequestTimeoutSec(v: Int) = viewModelScope.launch { settingsRepo.setRequestTimeoutSec(v) }
    fun setUserAgentPreset(v: String) = viewModelScope.launch { settingsRepo.setUserAgentPreset(v) }
    fun setHeaderSpoofing(v: Boolean) = viewModelScope.launch { settingsRepo.setHeaderSpoofing(v) }
    fun setForceIpv4(v: Boolean) = viewModelScope.launch { settingsRepo.setForceIpv4(v) }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { settingsRepo.setWifiOnly(v) }
    fun setCellularWarning(v: Boolean) = viewModelScope.launch { settingsRepo.setCellularWarning(v) }
    fun setHideProgress(v: Boolean) = viewModelScope.launch { settingsRepo.setHideProgress(v) }
    fun setAutoUpdateCheck(v: Boolean) = viewModelScope.launch { settingsRepo.setAutoUpdateCheck(v) }
    fun setScraperManifestUrl(url: String) = viewModelScope.launch { settingsRepo.setScraperManifestUrl(url) }
    fun setAixiRepoUrl(url: String) = viewModelScope.launch { settingsRepo.setAixiRepoUrl(url) }
    fun setScraprRepoUrl(url: String) = viewModelScope.launch { settingsRepo.setScraprRepoUrl(url) }

    fun checkScraperUpdates() {
        viewModelScope.launch {
            _isCheckingScraper.value = true
            when (val res = scraperUpdater.checkAllServers(isStartupAutoCheck = false)) {
                is ScraperUpdateCheckResult.UpToDate -> {
                    _toasts.tryEmit(res.summary)
                }
                is ScraperUpdateCheckResult.Failed -> {
                    _toasts.tryEmit(res.reason)
                }
                is ScraperUpdateCheckResult.UpdatesAvailable -> {
                    // Dialog konfirmasi otomatis muncul melalui AppScaffold (pendingUpdates)
                    _toasts.tryEmit("${res.updates.size} pembaruan server scraper ditemukan — silakan konfirmasi")
                }
            }
            _isCheckingScraper.value = false
        }
    }

    fun checkServerLatency() {
        viewModelScope.launch {
            _isCheckingLatency.value = true
            runCatching { httpProvider.measureGithubLatencyMs() }
                .onSuccess { ms -> _latencyText.value = "$ms ms (Sehat)" }
                .onFailure { err -> _latencyText.value = "Galat: ${err.message ?: "Tidak terjangkau"}" }
            _isCheckingLatency.value = false
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            runCatching {
                val res = httpProvider.getString(
                    "https://api.github.com/repos/kruzenlab/Alisa/releases/latest",
                    headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Alisa-Android"),
                )
                if (!res.isSuccessful) error("Rilis GitHub belum tersedia (HTTP ${res.code})")
                val obj = json.parseToJsonElement(res.body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.content ?: BuildConfig.VERSION_NAME
                val url = obj["html_url"]?.jsonPrimitive?.content ?: "https://github.com/kruzenlab/Alisa/releases"
                val notes = obj["body"]?.jsonPrimitive?.content.orEmpty().take(360)
                val cleanTag = tag.trimStart('v', 'V')
                val isNewer = compareVersions(cleanTag, BuildConfig.VERSION_NAME) > 0
                UpdateCheckResult(tag, url, isNewer, notes)
            }.onSuccess { result ->
                _updateResult.value = result
                if (!result.isNewer) {
                    _toasts.tryEmit("Anda sudah memakai versi terbaru (v${BuildConfig.VERSION_NAME})")
                }
            }.onFailure { err ->
                _toasts.tryEmit(err.message ?: "Tidak dapat memeriksa pembaruan aplikasi")
            }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdateDialog() {
        _updateResult.value = null
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
