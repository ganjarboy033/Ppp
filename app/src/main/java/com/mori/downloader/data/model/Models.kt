package com.mori.downloader.data.model

import kotlinx.serialization.Serializable

enum class SupportedPlatform(
    val id: String,
    val displayName: String,
    val supportsServerChoice: Boolean = true,
    val server1Label: String = "Server 1",
    val server2Label: String = "Server 2",
    val server3Label: String = "Aixi",
    val server4Label: String = "Scrapr",
) {
    TIKTOK("tiktok", "TikTok", true, "TikTokIO", "TikDownloader", "Aixi (SnapTik / SSSTik)", "Scrapr (TikWM / MusicalDown)"),
    INSTAGRAM("instagram", "Instagram", true, "InDown", "FastDL / Embed", "Aixi (DownReels)", "Scrapr (Cobalt / SnapInsta)"),
    YOUTUBE("youtube", "YouTube", true, "Piped / ytmp3.mobi", "Invidious / ytmp3.gg", "Aixi (Invidious + Fallback)", "Scrapr (Piped / Invidious)"),
    TWITTER("twitter", "X / Twitter", true, "FxTwitter / TVD", "SaveTWT", "Aixi (Tweeload)", "Scrapr (VXTwitter / Direct)"),
    FACEBOOK("facebook", "Facebook", true, "SnapSave", "FDown Mirror", "Aixi (SnapSave Decode)", "Scrapr (FB Direct)"),
    PINTEREST("pinterest", "Pinterest", true, "Direct HTML", "PinImg Ori", "Aixi (PinDown Crypto)", "Scrapr (Pin Resolver)"),
    SPOTIFY("spotify", "Spotify", true, "SpotiDown", "SoundLoaders", "Aixi (Spotmate)", "Scrapr (SpotMate Mirror)"),
    APPLE_MUSIC("applemusic", "Apple Music", true, "AplMate", "Direct Mirror", "Aixi (AplMate Token)", "Scrapr (AplMate Resolver)"),
    SOUNDCLOUD("soundcloud", "SoundCloud", true, "Klickaud", "SC Direct", "Aixi (Klickaud SSE)", "Scrapr (Cobalt / SC Stream)"),
    REDNOTE("rednote", "RedNote", true, "XHS HTML", "CDN Direct", "Aixi (XHS Mirror)", "Scrapr (XHS Unshorten)"),
    DOUYIN("douyin", "Douyin", true, "IESDouyin", "Aweme Play", "Aixi (Douyin Mirror)", "Scrapr (Douyin Direct)"),
    BILIBILI("bilibili", "Bilibili", true, "BiliAPI", "Bili HTML5", "Aixi (Bili Mirror)", "Scrapr (Bili Direct)"),
    THREADS("threads", "Threads", true, "Threadster", "Threads Embed", "Aixi (Threadster Token)", "Scrapr (Threads Direct)"),
    BANDCAMP("bandcamp", "Bandcamp", true, "Direct Stream", "BandcampDL", "Aixi (BandcampDL)", "Scrapr (BCBits Stream)"),
    PIXIV("pixiv", "Pixiv", true, "Pixiv Ajax", "Direct Mirror", "Aixi (Pixiv Mirror)", "Scrapr (Pixiv Direct)"),
    REDDIT("reddit", "Reddit", true, "RapidSave", "Reddit JSON", "Aixi (RapidSave Info)", "Scrapr (Reddit JSON Direct)"),
    TERABOX("terabox", "TeraBox", true, "Sechno API", "Tera Mirror", "Aixi (Sechno Stream)", "Scrapr (TeraBox Direct)"),
}

enum class MediaCategory(val labelId: String) {
    VIDEO("Video"),
    AUDIO("Lagu"),
    IMAGE("Foto"),
    PDF("PDF"),
    OTHER("Lainnya"),
}

enum class GallerySubTab(val label: String) {
    SEMUA("Semua"),
    UNDUHAN("Unduhan Alisa"),
    FOLDER_PERANGKAT("Folder Perangkat"),
    PLAYLIST("Playlist"),
}

enum class MediaMenuAction(val label: String) {
    PLAY_NOW("Putar Sekarang"),
    PLAY_BACKGROUND("Putar di Latar Belakang"),
    PLAY_NEXT("Putar Berikutnya"),
    ADD_TO_QUEUE("Tambah ke Antrean"),
    ADD_TO_PLAYLIST("Tambah ke Playlist"),
    TOGGLE_FAVORITE("Favoritkan / Hapus Favorit"),
    SEND_TO_MIXTOOLS("Buka di MixTools FX / 8D Audio"),
    EXTRACT_MP3("Ekstrak Audio MP3/M4A"),
    RENAME("Ganti Nama"),
    SHARE("Bagikan"),
    OPEN_WITH("Buka dengan Aplikasi Lain"),
    DETAILS("Info & Detail Berkas"),
    DELETE("Hapus Berkas"),
}

@Serializable
data class MediaOption(
    val id: String = "",
    val title: String = "",
    val quality: String = "Ori",
    val type: String = "VIDEO", // VIDEO, MP3, IMAGE, PDF
    val url: String = "",
    val fallbackUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val isAudio: Boolean = false,
    val formatHint: String = "mp4",
    val fileSizeHint: Long? = null,
    val isVerified: Boolean = false,
)

@Serializable
data class LocalSavedFile(
    val uri: String,
    val path: String,
    val type: String = "VIDEO",
    val title: String = "",
    val thumbnail: String? = null,
    val sizeBytes: Long = 0L,
    val savedAt: Long = System.currentTimeMillis(),
)

data class ScrapeResult(
    val platform: String,
    val title: String,
    val author: String = "",
    val thumbnail: String? = null,
    val sourceUrl: String,
    val caption: String = "",
    val options: List<MediaOption> = emptyList(),
    val carouselImages: List<String> = emptyList(),
    val isPlaylist: Boolean = false,
    val isPhotoPost: Boolean = false,
    val serverUsed: String = "1",
    val sourceProvider: String = "",
)

enum class DownloadStatus {
    QUEUED, RESOLVING, DOWNLOADING, COMPLETED, FAILED, CANCELLED
}

data class DownloadTask(
    val id: String,
    val url: String,
    val fallbackUrl: String? = null,
    val title: String,
    val platform: String,
    val quality: String = "",
    val fileName: String,
    val type: String = "VIDEO",
    val sourceUrl: String = "",
    val thumbnail: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val localUri: String? = null,
    val localPath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

data class GalleryMediaItem(
    val id: String,
    val uriString: String,
    val name: String,
    val displayPath: String,
    val category: MediaCategory,
    val sizeBytes: Long,
    val dateModifiedMillis: Long,
    val isFavorite: Boolean = false,
    val sourceUrl: String? = null,
    val mimeType: String = "*/*",
    val sourceTag: String = "Unduhan Alisa",
    val folderUri: String? = null,
    val folderName: String? = null,
    val durationMs: Long = 0L,
    val artist: String = "",
)

data class LocalMediaFolderItem(
    val treeUri: String,
    val displayName: String,
    val addedAt: Long,
    val fileCount: Int = 0,
)

data class PlaylistUiItem(
    val id: Long,
    val name: String,
    val trackCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

enum class LiveBgShape(val id: String, val label: String) {
    STARS("stars", "Bintang"),
    WAVES("waves", "Gelombang"),
    BUBBLES("bubbles", "Gelembung"),
    PARTICLES("particles", "Partikel"),
    SAKURA("sakura", "Sakura"),
    RAIN("rain", "Hujan"),
    SNOW("snow", "Salju"),
    FIREFLIES("fireflies", "Kunang-kunang"),
}

enum class AppFontPreset(val id: String, val label: String) {
    INTER("default", "Inter"),
    DISPLAY("display", "Outfit Display"),
    JAKARTA("jakarta", "Plus Jakarta Sans"),
    MONO("mono", "Space Mono"),
    SERIF("serif", "Lora Serif"),
}

enum class CornerPreset(val id: String, val label: String, val dpValue: Int) {
    SHARP("sharp", "Tajam (4dp)", 4),
    MODERN("modern", "Modern (10dp)", 10),
    ROUND("round", "Membulat (20dp)", 20),
}

enum class TextSizePreset(val id: String, val label: String, val scale: Float) {
    SMALL("small", "Kecil", 0.94f),
    MEDIUM("medium", "Sedang", 1.0f),
    LARGE("large", "Besar", 1.12f),
}

enum class GlassPreset(val id: String, val label: String, val alpha: Float) {
    OFF("off", "Solid", 1.0f),
    SUBTLE("subtle", "Halus", 0.92f),
    DEEP("deep", "Kaca Buram", 0.78f),
}

enum class AnimSpeedPreset(val id: String, val label: String, val multiplier: Float) {
    OFF("off", "Mati", 0f),
    SLOW("slow", "Lambat", 0.55f),
    NORMAL("normal", "Normal", 1.0f),
    FAST("fast", "Cepat", 1.75f),
}

enum class SoundPackPreset(val id: String, val label: String) {
    CHIME("chime", "Lonceng Modern"),
    DROPLET("droplet", "Tetes Air"),
    POP("pop", "Pop Lembut"),
    ZEN("zen", "Genta Zen"),
}

enum class LockTypePreset(val id: String, val label: String) {
    NONE("none", "Nonaktif"),
    PIN("pin", "PIN 4-Digit"),
    BIOMETRIC("biometric", "Biometrik"),
}

@Serializable
data class SkinPaletteSpec(
    val primary: String = "#E11D48",
    val onPrimary: String = "#FFFFFF",
    val background: String = "#FFF9FB",
    val surface: String = "#FFF1F5",
    val surfaceVariant: String = "#FCE7F3",
    val onBackground: String = "#1F1218",
    val secondary: String = "#7C5266",
    val accent: String = "#EC4899",
)

@Serializable
data class SkinManifest(
    val id: String = "default",
    val name: String = "Alisa Default",
    val author: String = "KruzenLab",
    val version: String = "1.0.0",
    val formatVersion: Int = 1,
    val light: SkinPaletteSpec = SkinPaletteSpec(),
    val dark: SkinPaletteSpec = SkinPaletteSpec(
        primary = "#FB7185",
        onPrimary = "#1C0D14",
        background = "#141115",
        surface = "#1F1A20",
        surfaceVariant = "#2B222C",
        onBackground = "#FCE7F3",
        secondary = "#D1A9BA",
        accent = "#F472B6",
    ),
    val backgroundImageUrl: String? = null,
    val splashImageUrl: String? = null,
    val localBackgroundPath: String? = null,
    val localSplashPath: String? = null,
    val downloadUrl: String? = null,
    val bundleType: String = "json", // json, alisa-skin, zip
    val description: String = "",
)

@Serializable
data class SkinCatalogIndex(
    val version: String = "1.0.0",
    val skins: List<SkinManifest> = emptyList(),
)

@Serializable
data class ScraperRuleOverride(
    val platform: String,
    val endpoint: String = "",
    val mirrorUrl: String = "",
    val enabled: Boolean = true,
    val note: String = "",
)

@Serializable
data class ScraperManifest(
    val version: String = "5.0.0",
    val updatedAt: String = "",
    val changelog: String = "",
    val minAppVersion: String = "5.0.0",
    val rules: List<ScraperRuleOverride> = emptyList(),
)

enum class ScraperServerSource(val id: String, val label: String) {
    DEFAULT("default", "Server Bawaan (Manifest)"),
    AIXI("aixi", "Server Aixi (GitHub)"),
    SCRAPR("scrapr", "Server Scrapr (coflyn/scrapr/lib)"),
}

data class PendingServerUpdate(
    val source: ScraperServerSource,
    val remoteVersion: String,
    val remoteSignature: String,
    val changelog: String,
    val rawPayload: String,
    val parsedManifest: ScraperManifest? = null,
    val detectedModules: List<String> = emptyList(),
)

data class AppSettings(
    val darkMode: Boolean = false,
    val liveBgEnabled: Boolean = true,
    val liveBgShape: LiveBgShape = LiveBgShape.STARS,
    val liveBgBrightness: Float = 1.0f,
    val liveBgSpeed: Float = 1.0f,
    val appFont: AppFontPreset = AppFontPreset.DISPLAY,
    val textSize: TextSizePreset = TextSizePreset.MEDIUM,
    val cornerStyle: CornerPreset = CornerPreset.MODERN,
    val glassmorphism: GlassPreset = GlassPreset.SUBTLE,
    val animSpeed: AnimSpeedPreset = AnimSpeedPreset.NORMAL,
    val compactMode: Boolean = false,
    val showGalleryTab: Boolean = true,
    val showToolsTab: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val soundPack: SoundPackPreset = SoundPackPreset.CHIME,
    val downloadSubfolder: String = "Download/Alisa",
    val musicSubfolder: String = "Music/Alisa",
    val customTreeUri: String = "",
    val filenameTemplate: String = "title",
    val customFilenamePattern: String = "{platform}_{date}_{num}",
    val overwriteMode: String = "rename", // rename, skip, overwrite
    val concurrentLimit: Int = 2,
    val batchPhotoMode: String = "all", // all, first, pdf
    val batchFormat: String = "video", // video, audio
    val preferredServer: String = "ask", // ask, 1, 2, 3 (Aixi), 4 (Scrapr)
    val lastConcreteServer: String = "4", // server fallback remembered when toggling Tanya Dulu off
    val autoFolderPerPlatform: Boolean = true,
    val lockType: LockTypePreset = LockTypePreset.NONE,
    val privacyLockEnabled: Boolean = false,
    val pinHash: String = "",
    val autoPaste: Boolean = true,
    val autoAnalyze: Boolean = false,
    val autoDownload: Boolean = false,
    val autoClearInput: Boolean = false,
    val incognitoMode: Boolean = false,
    val keepScreenAwake: Boolean = false,
    val autoRetry: Boolean = true,
    val maxRetries: Int = 3,
    val requestTimeoutSec: Int = 20,
    val userAgentPreset: String = "default",
    val headerSpoofing: Boolean = true,
    val forceIpv4: Boolean = false,
    val wifiOnly: Boolean = false,
    val cellularWarning: Boolean = false,
    val hideProgress: Boolean = false,
    val dataSaver: Boolean = false,
    val autoPlay: Boolean = true,
    val autoLoop: Boolean = true,
    val historyLimit: Int = -1, // -1 = unlimited
    val autoClearHistoryDays: Int = 0, // 0 = off
    val autoUpdateCheck: Boolean = true,
    val language: String = "id",
    val hasSeenGuide: Boolean = false,
    val totalDownloadsCount: Long = 0L,

    // Alisa 5.0 extensions
    val splashScreenEnabled: Boolean = true,
    val livePreviewEnabled: Boolean = true,
    val autoDownloadSkinEnabled: Boolean = false,
    val activeSkinId: String = "default",
    val activeSkinJson: String = "",
    val skinRepoUrl: String = "https://raw.githubusercontent.com/kruzenlab/alisa-skins/main/skins-index.json",
    val dynamicIslandOverlayEnabled: Boolean = false,

    // 3-Server Scraper Updater Persistence
    val scraperManifestVersion: String = "5.0.0",
    val scraperManifestUrl: String = "https://raw.githubusercontent.com/kruzenlab/alisa-scrapers/main/manifest.json",
    val scraperManifestJson: String = "",
    val scraperManifestSignature: String = "",
    val scraperManifestDismissedSig: String = "",
    val aixiRepoUrl: String = "https://api.github.com/repos/AiraeXiyu/AIXI-DOWNLOADER/commits/main",
    val aixiInstalledVersion: String = "3.0.0",
    val aixiInstalledSignature: String = "",
    val aixiDismissedSignature: String = "",
    val scraprRepoUrl: String = "https://raw.githubusercontent.com/coflyn/scrapr/main/package.json",
    val scraprInstalledVersion: String = "0.0.0",
    val scraprInstalledSignature: String = "",
    val scraprDismissedSignature: String = "",
    val scraprModulesJson: String = "",
    val lastScraperUpdateCheck: Long = 0L,
)
