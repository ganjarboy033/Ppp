package com.mori.downloader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mori.downloader.data.model.AnimSpeedPreset
import com.mori.downloader.data.model.AppFontPreset
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.CornerPreset
import com.mori.downloader.data.model.GlassPreset
import com.mori.downloader.data.model.LiveBgShape
import com.mori.downloader.data.model.LockTypePreset
import com.mori.downloader.data.model.PendingServerUpdate
import com.mori.downloader.data.model.ScraperServerSource
import com.mori.downloader.data.model.SoundPackPreset
import com.mori.downloader.data.model.TextSizePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mori_settings")

class SettingsRepository(private val context: Context) {

    @Volatile
    private var cachedSettings: AppSettings? = null

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("mori_dark_mode")
        val LIVE_BG_ENABLED = booleanPreferencesKey("mori_animated_bg")
        val LIVE_BG_SHAPE = stringPreferencesKey("mori_bg_shape")
        val LIVE_BG_BRIGHTNESS = floatPreferencesKey("mori_bg_brightness")
        val LIVE_BG_SPEED = floatPreferencesKey("mori_bg_speed")
        val APP_FONT = stringPreferencesKey("mori_font")
        val TEXT_SIZE = stringPreferencesKey("mori_text_size")
        val CORNER_STYLE = stringPreferencesKey("mori_ui_corner")
        val GLASSMORPHISM = stringPreferencesKey("mori_glassmorphism")
        val ANIM_SPEED = stringPreferencesKey("mori_anim_speed")
        val COMPACT_MODE = booleanPreferencesKey("mori_compact_mode")
        val SHOW_GALLERY_TAB = booleanPreferencesKey("mori_show_gallery")
        val SHOW_TOOLS_TAB = booleanPreferencesKey("mori_show_tools")
        val HAPTICS_ENABLED = booleanPreferencesKey("mori_haptic")
        val SOUND_ENABLED = booleanPreferencesKey("mori_download_sound")
        val SOUND_PACK = stringPreferencesKey("mori_sound_pack")
        val DOWNLOAD_SUBFOLDER = stringPreferencesKey("mori_download_path")
        val MUSIC_SUBFOLDER = stringPreferencesKey("mori_music_path")
        val CUSTOM_TREE_URI = stringPreferencesKey("mori_custom_tree_uri")
        val FILENAME_TEMPLATE = stringPreferencesKey("mori_filename")
        val CUSTOM_FILENAME_PATTERN = stringPreferencesKey("mori_filename_custom")
        val OVERWRITE_MODE = stringPreferencesKey("mori_overwrite")
        val CONCURRENT_LIMIT = intPreferencesKey("mori_concurrent")
        val BATCH_PHOTO_MODE = stringPreferencesKey("mori_batch_photo_mode")
        val BATCH_FORMAT = stringPreferencesKey("mori_batch_format")
        val PREFERRED_SERVER = stringPreferencesKey("mori_prefer_server")
        val LAST_CONCRETE_SERVER = stringPreferencesKey("alisa_last_concrete_server")
        val AUTO_FOLDER_PER_PLATFORM = booleanPreferencesKey("mori_auto_folder")
        val LOCK_TYPE = stringPreferencesKey("mori_lock_type")
        val PRIVACY_LOCK_ENABLED = booleanPreferencesKey("mori_privacy_lock")
        val PIN_HASH = stringPreferencesKey("mori_pin_hash")
        val AUTO_PASTE = booleanPreferencesKey("mori_auto_paste")
        val AUTO_ANALYZE = booleanPreferencesKey("mori_auto_analyze")
        val AUTO_DOWNLOAD = booleanPreferencesKey("mori_auto_download")
        val AUTO_CLEAR_INPUT = booleanPreferencesKey("mori_auto_clear_input")
        val INCOGNITO_MODE = booleanPreferencesKey("mori_incognito")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("mori_keep_awake")
        val AUTO_RETRY = booleanPreferencesKey("mori_auto_retry")
        val MAX_RETRIES = intPreferencesKey("mori_max_retry")
        val REQUEST_TIMEOUT_SEC = intPreferencesKey("mori_request_timeout")
        val USER_AGENT_PRESET = stringPreferencesKey("mori_user_agent")
        val HEADER_SPOOFING = booleanPreferencesKey("mori_header_spoofing")
        val FORCE_IPV4 = booleanPreferencesKey("mori_force_ipv4")
        val WIFI_ONLY = booleanPreferencesKey("mori_wifi_only")
        val CELLULAR_WARNING = booleanPreferencesKey("mori_cellular_warning")
        val HIDE_PROGRESS = booleanPreferencesKey("mori_hide_progress")
        val DATA_SAVER = booleanPreferencesKey("mori_data_saver")
        val AUTO_PLAY = booleanPreferencesKey("mori_autoplay")
        val AUTO_LOOP = booleanPreferencesKey("mori_loop")
        val HISTORY_LIMIT = intPreferencesKey("mori_history_limit")
        val AUTO_CLEAR_HISTORY_DAYS = intPreferencesKey("mori_auto_clear_days")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("mori_auto_update")
        val LANGUAGE = stringPreferencesKey("mori_lang")
        val HAS_SEEN_GUIDE = booleanPreferencesKey("mori_has_seen_guide")
        val TOTAL_DOWNLOADS_COUNT = longPreferencesKey("mori_dl_count")

        // Alisa 5.0
        val SPLASH_SCREEN_ENABLED = booleanPreferencesKey("alisa_splash_enabled")
        val LIVE_PREVIEW_ENABLED = booleanPreferencesKey("alisa_live_preview")
        val AUTO_DOWNLOAD_SKIN = booleanPreferencesKey("alisa_auto_skin")
        val ACTIVE_SKIN_ID = stringPreferencesKey("alisa_active_skin_id")
        val ACTIVE_SKIN_JSON = stringPreferencesKey("alisa_active_skin_json")
        val SKIN_REPO_URL = stringPreferencesKey("alisa_skin_repo_url")
        val DYNAMIC_ISLAND_OVERLAY = booleanPreferencesKey("alisa_island_overlay")

        // 3-Server Scraper Updater Persistence
        val SCRAPER_MANIFEST_VERSION = stringPreferencesKey("alisa_scraper_version")
        val SCRAPER_MANIFEST_URL = stringPreferencesKey("alisa_scraper_url")
        val SCRAPER_MANIFEST_JSON = stringPreferencesKey("alisa_scraper_json")
        val SCRAPER_MANIFEST_SIG = stringPreferencesKey("alisa_scraper_sig")
        val SCRAPER_MANIFEST_DISMISSED = stringPreferencesKey("alisa_scraper_dismissed")
        val AIXI_REPO_URL = stringPreferencesKey("alisa_aixi_repo_url")
        val AIXI_VERSION = stringPreferencesKey("alisa_aixi_version")
        val AIXI_SIG = stringPreferencesKey("alisa_aixi_sig")
        val AIXI_DISMISSED = stringPreferencesKey("alisa_aixi_dismissed")
        val SCRAPR_REPO_URL = stringPreferencesKey("alisa_scrapr_repo_url")
        val SCRAPR_VERSION = stringPreferencesKey("alisa_scrapr_version")
        val SCRAPR_SIG = stringPreferencesKey("alisa_scrapr_sig")
        val SCRAPR_DISMISSED = stringPreferencesKey("alisa_scrapr_dismissed")
        val SCRAPR_MODULES_JSON = stringPreferencesKey("alisa_scrapr_modules_json")
        val LAST_SCRAPER_CHECK = longPreferencesKey("alisa_scraper_last_check")
    }

    private fun mapPrefs(prefs: Preferences): AppSettings = AppSettings(
        darkMode = prefs[Keys.DARK_MODE] ?: false,
        liveBgEnabled = prefs[Keys.LIVE_BG_ENABLED] ?: true,
        liveBgShape = LiveBgShape.entries.find { it.id == prefs[Keys.LIVE_BG_SHAPE] } ?: LiveBgShape.STARS,
        liveBgBrightness = prefs[Keys.LIVE_BG_BRIGHTNESS] ?: 1.0f,
        liveBgSpeed = prefs[Keys.LIVE_BG_SPEED] ?: 1.0f,
        appFont = AppFontPreset.entries.find { it.id == prefs[Keys.APP_FONT] } ?: AppFontPreset.DISPLAY,
        textSize = TextSizePreset.entries.find { it.id == prefs[Keys.TEXT_SIZE] } ?: TextSizePreset.MEDIUM,
        cornerStyle = CornerPreset.entries.find { it.id == prefs[Keys.CORNER_STYLE] } ?: CornerPreset.MODERN,
        glassmorphism = GlassPreset.entries.find { it.id == prefs[Keys.GLASSMORPHISM] } ?: GlassPreset.SUBTLE,
        animSpeed = AnimSpeedPreset.entries.find { it.id == prefs[Keys.ANIM_SPEED] } ?: AnimSpeedPreset.NORMAL,
        compactMode = prefs[Keys.COMPACT_MODE] ?: false,
        showGalleryTab = prefs[Keys.SHOW_GALLERY_TAB] ?: true,
        showToolsTab = prefs[Keys.SHOW_TOOLS_TAB] ?: true,
        hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
        soundPack = SoundPackPreset.entries.find { it.id == prefs[Keys.SOUND_PACK] } ?: SoundPackPreset.CHIME,
        downloadSubfolder = prefs[Keys.DOWNLOAD_SUBFOLDER] ?: "Download/Alisa",
        musicSubfolder = prefs[Keys.MUSIC_SUBFOLDER] ?: "Music/Alisa",
        customTreeUri = prefs[Keys.CUSTOM_TREE_URI] ?: "",
        filenameTemplate = prefs[Keys.FILENAME_TEMPLATE] ?: "title",
        customFilenamePattern = prefs[Keys.CUSTOM_FILENAME_PATTERN] ?: "{platform}_{date}_{num}",
        overwriteMode = prefs[Keys.OVERWRITE_MODE] ?: "rename",
        concurrentLimit = prefs[Keys.CONCURRENT_LIMIT] ?: 2,
        batchPhotoMode = prefs[Keys.BATCH_PHOTO_MODE] ?: "all",
        batchFormat = prefs[Keys.BATCH_FORMAT] ?: "video",
        preferredServer = prefs[Keys.PREFERRED_SERVER] ?: "ask",
        lastConcreteServer = prefs[Keys.LAST_CONCRETE_SERVER] ?: "4",
        autoFolderPerPlatform = prefs[Keys.AUTO_FOLDER_PER_PLATFORM] ?: true,
        lockType = LockTypePreset.entries.find { it.id == prefs[Keys.LOCK_TYPE] } ?: LockTypePreset.NONE,
        privacyLockEnabled = prefs[Keys.PRIVACY_LOCK_ENABLED] ?: false,
        pinHash = prefs[Keys.PIN_HASH] ?: "",
        autoPaste = prefs[Keys.AUTO_PASTE] ?: true,
        autoAnalyze = prefs[Keys.AUTO_ANALYZE] ?: false,
        autoDownload = prefs[Keys.AUTO_DOWNLOAD] ?: false,
        autoClearInput = prefs[Keys.AUTO_CLEAR_INPUT] ?: false,
        incognitoMode = prefs[Keys.INCOGNITO_MODE] ?: false,
        keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: false,
        autoRetry = prefs[Keys.AUTO_RETRY] ?: true,
        maxRetries = prefs[Keys.MAX_RETRIES] ?: 3,
        requestTimeoutSec = prefs[Keys.REQUEST_TIMEOUT_SEC] ?: 20,
        userAgentPreset = prefs[Keys.USER_AGENT_PRESET] ?: "default",
        headerSpoofing = prefs[Keys.HEADER_SPOOFING] ?: true,
        forceIpv4 = prefs[Keys.FORCE_IPV4] ?: false,
        wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
        cellularWarning = prefs[Keys.CELLULAR_WARNING] ?: false,
        hideProgress = prefs[Keys.HIDE_PROGRESS] ?: false,
        dataSaver = prefs[Keys.DATA_SAVER] ?: false,
        autoPlay = prefs[Keys.AUTO_PLAY] ?: true,
        autoLoop = prefs[Keys.AUTO_LOOP] ?: true,
        historyLimit = prefs[Keys.HISTORY_LIMIT] ?: -1,
        autoClearHistoryDays = prefs[Keys.AUTO_CLEAR_HISTORY_DAYS] ?: 0,
        autoUpdateCheck = prefs[Keys.AUTO_UPDATE_CHECK] ?: true,
        language = prefs[Keys.LANGUAGE] ?: "id",
        hasSeenGuide = prefs[Keys.HAS_SEEN_GUIDE] ?: false,
        totalDownloadsCount = prefs[Keys.TOTAL_DOWNLOADS_COUNT] ?: 0L,
        splashScreenEnabled = prefs[Keys.SPLASH_SCREEN_ENABLED] ?: true,
        livePreviewEnabled = prefs[Keys.LIVE_PREVIEW_ENABLED] ?: true,
        autoDownloadSkinEnabled = prefs[Keys.AUTO_DOWNLOAD_SKIN] ?: false,
        activeSkinId = prefs[Keys.ACTIVE_SKIN_ID] ?: "default",
        activeSkinJson = prefs[Keys.ACTIVE_SKIN_JSON] ?: "",
        skinRepoUrl = prefs[Keys.SKIN_REPO_URL]
            ?: "https://raw.githubusercontent.com/kruzenlab/alisa-skins/main/skins-index.json",
        dynamicIslandOverlayEnabled = prefs[Keys.DYNAMIC_ISLAND_OVERLAY] ?: false,
        scraperManifestVersion = prefs[Keys.SCRAPER_MANIFEST_VERSION] ?: "5.0.0",
        scraperManifestUrl = prefs[Keys.SCRAPER_MANIFEST_URL]
            ?: "https://raw.githubusercontent.com/kruzenlab/alisa-scrapers/main/manifest.json",
        scraperManifestJson = prefs[Keys.SCRAPER_MANIFEST_JSON] ?: "",
        scraperManifestSignature = prefs[Keys.SCRAPER_MANIFEST_SIG] ?: "",
        scraperManifestDismissedSig = prefs[Keys.SCRAPER_MANIFEST_DISMISSED] ?: "",
        aixiRepoUrl = prefs[Keys.AIXI_REPO_URL]
            ?: "https://api.github.com/repos/AiraeXiyu/AIXI-DOWNLOADER/commits/main",
        aixiInstalledVersion = prefs[Keys.AIXI_VERSION] ?: "3.0.0",
        aixiInstalledSignature = prefs[Keys.AIXI_SIG] ?: "",
        aixiDismissedSignature = prefs[Keys.AIXI_DISMISSED] ?: "",
        scraprRepoUrl = prefs[Keys.SCRAPR_REPO_URL]
            ?: "https://raw.githubusercontent.com/coflyn/scrapr/main/package.json",
        scraprInstalledVersion = prefs[Keys.SCRAPR_VERSION] ?: "0.0.0",
        scraprInstalledSignature = prefs[Keys.SCRAPR_SIG] ?: "",
        scraprDismissedSignature = prefs[Keys.SCRAPR_DISMISSED] ?: "",
        scraprModulesJson = prefs[Keys.SCRAPR_MODULES_JSON] ?: "",
        lastScraperUpdateCheck = prefs[Keys.LAST_SCRAPER_CHECK] ?: 0L,
    )

    val settingsFlow: Flow<AppSettings> = context.dataStore.data
        .map { prefs -> mapPrefs(prefs) }
        .onEach { cachedSettings = it }

    suspend fun currentSettings(): AppSettings {
        cachedSettings?.let { return it }
        return settingsFlow.first().also { cachedSettings = it }
    }

    suspend fun awaitInitializedSettings(): AppSettings = settingsFlow.first().also { cachedSettings = it }

    suspend fun update(transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        val updatedPrefs = context.dataStore.edit(transform)
        cachedSettings = mapPrefs(updatedPrefs)
    }

    suspend fun setDarkMode(enabled: Boolean) = update { it[Keys.DARK_MODE] = enabled }
    suspend fun setLiveBgEnabled(enabled: Boolean) = update { it[Keys.LIVE_BG_ENABLED] = enabled }
    suspend fun setLiveBgShape(shape: LiveBgShape) = update { it[Keys.LIVE_BG_SHAPE] = shape.id }
    suspend fun setLiveBgBrightness(value: Float) = update { it[Keys.LIVE_BG_BRIGHTNESS] = value.coerceIn(0.2f, 2.0f) }
    suspend fun setLiveBgSpeed(value: Float) = update { it[Keys.LIVE_BG_SPEED] = value.coerceIn(0.3f, 2.0f) }
    suspend fun setAppFont(font: AppFontPreset) = update { it[Keys.APP_FONT] = font.id }
    suspend fun setTextSize(size: TextSizePreset) = update { it[Keys.TEXT_SIZE] = size.id }
    suspend fun setCornerStyle(corner: CornerPreset) = update { it[Keys.CORNER_STYLE] = corner.id }
    suspend fun setGlassmorphism(glass: GlassPreset) = update { it[Keys.GLASSMORPHISM] = glass.id }
    suspend fun setAnimSpeed(speed: AnimSpeedPreset) = update { it[Keys.ANIM_SPEED] = speed.id }
    suspend fun setCompactMode(enabled: Boolean) = update { it[Keys.COMPACT_MODE] = enabled }
    suspend fun setShowGalleryTab(enabled: Boolean) = update { it[Keys.SHOW_GALLERY_TAB] = enabled }
    suspend fun setShowToolsTab(enabled: Boolean) = update { it[Keys.SHOW_TOOLS_TAB] = enabled }
    suspend fun setHapticsEnabled(enabled: Boolean) = update { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setSoundEnabled(enabled: Boolean) = update { it[Keys.SOUND_ENABLED] = enabled }
    suspend fun setSoundPack(pack: SoundPackPreset) = update { it[Keys.SOUND_PACK] = pack.id }
    suspend fun setDownloadSubfolder(path: String) = update { it[Keys.DOWNLOAD_SUBFOLDER] = path }
    suspend fun setMusicSubfolder(path: String) = update { it[Keys.MUSIC_SUBFOLDER] = path }
    suspend fun setCustomTreeUri(uri: String) = update { it[Keys.CUSTOM_TREE_URI] = uri }
    suspend fun setFilenameTemplate(template: String) = update { it[Keys.FILENAME_TEMPLATE] = template }
    suspend fun setCustomFilenamePattern(pattern: String) = update { it[Keys.CUSTOM_FILENAME_PATTERN] = pattern }
    suspend fun setOverwriteMode(mode: String) = update { it[Keys.OVERWRITE_MODE] = mode }
    suspend fun setConcurrentLimit(limit: Int) = update { it[Keys.CONCURRENT_LIMIT] = limit.coerceIn(1, 5) }
    suspend fun setBatchPhotoMode(mode: String) = update { it[Keys.BATCH_PHOTO_MODE] = mode }
    suspend fun setBatchFormat(format: String) = update { it[Keys.BATCH_FORMAT] = format }
    suspend fun setPreferredServer(server: String) = update {
        it[Keys.PREFERRED_SERVER] = server
        if (server in setOf("1", "2", "3", "4")) {
            it[Keys.LAST_CONCRETE_SERVER] = server
        }
    }

    suspend fun setAskServerFirst(enabled: Boolean) = update { prefs ->
        if (enabled) {
            prefs[Keys.PREFERRED_SERVER] = "ask"
        } else {
            val fallback = prefs[Keys.LAST_CONCRETE_SERVER]?.takeIf { it in setOf("1", "2", "3", "4") } ?: "4"
            prefs[Keys.PREFERRED_SERVER] = fallback
        }
    }

    suspend fun setAutoFolderPerPlatform(enabled: Boolean) = update { it[Keys.AUTO_FOLDER_PER_PLATFORM] = enabled }
    suspend fun setAutoPaste(enabled: Boolean) = update { it[Keys.AUTO_PASTE] = enabled }
    suspend fun setAutoAnalyze(enabled: Boolean) = update { it[Keys.AUTO_ANALYZE] = enabled }
    suspend fun setAutoDownload(enabled: Boolean) = update { it[Keys.AUTO_DOWNLOAD] = enabled }
    suspend fun setAutoClearInput(enabled: Boolean) = update { it[Keys.AUTO_CLEAR_INPUT] = enabled }
    suspend fun setIncognitoMode(enabled: Boolean) = update { it[Keys.INCOGNITO_MODE] = enabled }
    suspend fun setKeepScreenAwake(enabled: Boolean) = update { it[Keys.KEEP_SCREEN_AWAKE] = enabled }
    suspend fun setAutoRetry(enabled: Boolean) = update { it[Keys.AUTO_RETRY] = enabled }
    suspend fun setMaxRetries(retries: Int) = update { it[Keys.MAX_RETRIES] = retries }
    suspend fun setRequestTimeoutSec(sec: Int) = update { it[Keys.REQUEST_TIMEOUT_SEC] = sec }
    suspend fun setUserAgentPreset(preset: String) = update { it[Keys.USER_AGENT_PRESET] = preset }
    suspend fun setHeaderSpoofing(enabled: Boolean) = update { it[Keys.HEADER_SPOOFING] = enabled }
    suspend fun setForceIpv4(enabled: Boolean) = update { it[Keys.FORCE_IPV4] = enabled }
    suspend fun setWifiOnly(enabled: Boolean) = update { it[Keys.WIFI_ONLY] = enabled }
    suspend fun setCellularWarning(enabled: Boolean) = update { it[Keys.CELLULAR_WARNING] = enabled }
    suspend fun setHideProgress(enabled: Boolean) = update { it[Keys.HIDE_PROGRESS] = enabled }
    suspend fun setDataSaver(enabled: Boolean) = update { it[Keys.DATA_SAVER] = enabled }
    suspend fun setAutoPlay(enabled: Boolean) = update { it[Keys.AUTO_PLAY] = enabled }
    suspend fun setAutoLoop(enabled: Boolean) = update { it[Keys.AUTO_LOOP] = enabled }
    suspend fun setHistoryLimit(limit: Int) = update { it[Keys.HISTORY_LIMIT] = limit }
    suspend fun setAutoClearHistoryDays(days: Int) = update { it[Keys.AUTO_CLEAR_HISTORY_DAYS] = days }
    suspend fun setAutoUpdateCheck(enabled: Boolean) = update { it[Keys.AUTO_UPDATE_CHECK] = enabled }
    suspend fun setLanguage(lang: String) = update { it[Keys.LANGUAGE] = lang }
    suspend fun setHasSeenGuide(seen: Boolean) = update { it[Keys.HAS_SEEN_GUIDE] = seen }

    // Alisa 5.0 setters
    suspend fun setSplashScreenEnabled(enabled: Boolean) = update { it[Keys.SPLASH_SCREEN_ENABLED] = enabled }
    suspend fun setLivePreviewEnabled(enabled: Boolean) = update { it[Keys.LIVE_PREVIEW_ENABLED] = enabled }
    suspend fun setAutoDownloadSkinEnabled(enabled: Boolean) = update { it[Keys.AUTO_DOWNLOAD_SKIN] = enabled }
    suspend fun setActiveSkin(skinId: String, skinJson: String) = update {
        it[Keys.ACTIVE_SKIN_ID] = skinId
        it[Keys.ACTIVE_SKIN_JSON] = skinJson
    }
    suspend fun setSkinRepoUrl(url: String) = update { it[Keys.SKIN_REPO_URL] = url.trim() }
    suspend fun setDynamicIslandOverlayEnabled(enabled: Boolean) = update { it[Keys.DYNAMIC_ISLAND_OVERLAY] = enabled }
    suspend fun setScraperManifestUrl(url: String) = update { it[Keys.SCRAPER_MANIFEST_URL] = url.trim() }
    suspend fun setAixiRepoUrl(url: String) = update { it[Keys.AIXI_REPO_URL] = url.trim() }
    suspend fun setScraprRepoUrl(url: String) = update { it[Keys.SCRAPR_REPO_URL] = url.trim() }

    suspend fun applyMultiServerUpdates(updates: List<PendingServerUpdate>) = update { prefs ->
        updates.forEach { upd ->
            when (upd.source) {
                ScraperServerSource.DEFAULT -> {
                    prefs[Keys.SCRAPER_MANIFEST_VERSION] = upd.remoteVersion
                    prefs[Keys.SCRAPER_MANIFEST_JSON] = upd.rawPayload
                    prefs[Keys.SCRAPER_MANIFEST_SIG] = upd.remoteSignature
                    prefs[Keys.SCRAPER_MANIFEST_DISMISSED] = ""
                }
                ScraperServerSource.AIXI -> {
                    prefs[Keys.AIXI_VERSION] = upd.remoteVersion
                    prefs[Keys.AIXI_SIG] = upd.remoteSignature
                    prefs[Keys.AIXI_DISMISSED] = ""
                }
                ScraperServerSource.SCRAPR -> {
                    prefs[Keys.SCRAPR_VERSION] = upd.remoteVersion
                    prefs[Keys.SCRAPR_SIG] = upd.remoteSignature
                    prefs[Keys.SCRAPR_DISMISSED] = ""
                    if (upd.detectedModules.isNotEmpty()) {
                        prefs[Keys.SCRAPR_MODULES_JSON] = upd.detectedModules.joinToString(",")
                    }
                }
            }
        }
        prefs[Keys.LAST_SCRAPER_CHECK] = System.currentTimeMillis()
    }

    suspend fun dismissMultiServerUpdates(updates: List<PendingServerUpdate>) = update { prefs ->
        updates.forEach { upd ->
            when (upd.source) {
                ScraperServerSource.DEFAULT -> prefs[Keys.SCRAPER_MANIFEST_DISMISSED] = upd.remoteSignature
                ScraperServerSource.AIXI -> prefs[Keys.AIXI_DISMISSED] = upd.remoteSignature
                ScraperServerSource.SCRAPR -> prefs[Keys.SCRAPR_DISMISSED] = upd.remoteSignature
            }
        }
    }

    suspend fun markScraperCheckTimestamp() = update { it[Keys.LAST_SCRAPER_CHECK] = System.currentTimeMillis() }

    suspend fun setLockConfig(lockType: LockTypePreset, enabled: Boolean, rawPin: String? = null) {
        update { prefs ->
            prefs[Keys.LOCK_TYPE] = lockType.id
            prefs[Keys.PRIVACY_LOCK_ENABLED] = enabled
            if (!rawPin.isNullOrBlank()) {
                prefs[Keys.PIN_HASH] = sha256(rawPin)
            }
        }
    }

    suspend fun verifyPin(rawPin: String): Boolean {
        val currentHash = currentSettings().pinHash
        if (currentHash.isBlank()) return false
        return sha256(rawPin) == currentHash
    }

    suspend fun nextPlatformCounter(platform: String): Int {
        val key = intPreferencesKey("mori_counter_${platform.lowercase()}")
        var next = 1
        context.dataStore.edit { prefs ->
            next = (prefs[key] ?: 0) + 1
            prefs[key] = next
        }
        return next
    }

    suspend fun incrementTotalDownloads() {
        update { prefs ->
            prefs[Keys.TOTAL_DOWNLOADS_COUNT] = (prefs[Keys.TOTAL_DOWNLOADS_COUNT] ?: 0L) + 1L
        }
    }

    suspend fun resetSettingsPreservingStatsAndHistory() {
        val snap = currentSettings()
        update { prefs ->
            prefs.clear()
            prefs[Keys.TOTAL_DOWNLOADS_COUNT] = snap.totalDownloadsCount
            prefs[Keys.INCOGNITO_MODE] = snap.incognitoMode
            prefs[Keys.HAS_SEEN_GUIDE] = true
        }
    }

    companion object {
        fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
