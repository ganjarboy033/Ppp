package com.mori.downloader.data.theme

import android.content.Context
import android.net.Uri
import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.SkinCatalogIndex
import com.mori.downloader.data.model.SkinManifest
import com.mori.downloader.data.model.SkinPaletteSpec
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class SkinTemplateEngine(
    private val context: Context,
    private val http: HttpClientProvider,
    private val settingsRepo: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    val builtinSkins: List<SkinManifest> = listOf(
        SkinManifest(
            id = "default",
            name = "Alisa Sakura (Bawaan)",
            author = "KruzenLab",
            version = "5.0.0",
            description = "Palet merah muda lembut dan krem hangat khas Alisa.",
        ),
        SkinManifest(
            id = "midnight_neon",
            name = "Midnight Cyber",
            author = "KruzenLab",
            version = "1.0.0",
            light = SkinPaletteSpec(
                primary = "#6D28D9",
                onPrimary = "#FFFFFF",
                background = "#F5F3FF",
                surface = "#EDE9FE",
                surfaceVariant = "#DDD6FE",
                onBackground = "#1E1B4B",
                secondary = "#5B21B6",
                accent = "#06B6D4",
            ),
            dark = SkinPaletteSpec(
                primary = "#22D3EE",
                onPrimary = "#082F49",
                background = "#0B0E17",
                surface = "#13192B",
                surfaceVariant = "#1E293B",
                onBackground = "#E2E8F0",
                secondary = "#94A3B8",
                accent = "#A855F7",
            ),
            description = "Tema futuristik ungu & cyan berenergi tinggi.",
        ),
        SkinManifest(
            id = "matcha_zen",
            name = "Matcha Studio",
            author = "KruzenLab",
            version = "1.0.0",
            light = SkinPaletteSpec(
                primary = "#15803D",
                onPrimary = "#FFFFFF",
                background = "#F7FBF6",
                surface = "#ECF5EA",
                surfaceVariant = "#DCFCE7",
                onBackground = "#142619",
                secondary = "#4D7C5B",
                accent = "#10B981",
            ),
            dark = SkinPaletteSpec(
                primary = "#4ADE80",
                onPrimary = "#052E16",
                background = "#0D1510",
                surface = "#15221A",
                surfaceVariant = "#1F3327",
                onBackground = "#E7F5EC",
                secondary = "#86EFAC",
                accent = "#34D399",
            ),
            description = "Nuansa hijau teh tenang untuk fokus kerja & edit media.",
        ),
        SkinManifest(
            id = "mori_cream",
            name = "Klasik Paper Cream",
            author = "KruzenLab",
            version = "1.0.0",
            light = SkinPaletteSpec(
                primary = "#1A1917",
                onPrimary = "#FFFBF2",
                background = "#FFFBF2",
                surface = "#F7F3E9",
                surfaceVariant = "#EFE9DC",
                onBackground = "#1A1917",
                secondary = "#6E6A64",
                accent = "#D97706",
            ),
            dark = SkinPaletteSpec(
                primary = "#F8F8FA",
                onPrimary = "#141416",
                background = "#141416",
                surface = "#1E1E22",
                surfaceVariant = "#28282E",
                onBackground = "#F8F8FA",
                secondary = "#94949E",
                accent = "#F59E0B",
            ),
            description = "Tema klasik minimalis krem & obsidian.",
        ),
    )

    fun parseActiveSkin(skinJson: String): SkinManifest {
        if (skinJson.isBlank()) return builtinSkins.first()
        return runCatching { json.decodeFromString<SkinManifest>(skinJson) }
            .getOrElse { builtinSkins.first() }
    }

    suspend fun applyBuiltinSkin(skinId: String) {
        val found = builtinSkins.firstOrNull { it.id == skinId } ?: builtinSkins.first()
        if (found.id == "default") {
            settingsRepo.setActiveSkin("default", "")
        } else {
            settingsRepo.setActiveSkin(found.id, json.encodeToString(found))
        }
    }

    suspend fun fetchGithubCatalog(repoUrl: String): Result<SkinCatalogIndex> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = normalizeGithubUrl(repoUrl)
            val res = http.getString(clean, mapOf("Accept" to "application/json", "User-Agent" to "Alisa-SkinEngine/5.0"))
            if (!res.isSuccessful) error("HTTP ${res.code} saat mengambil katalog skin GitHub")
            val trimmed = res.body.trim()
            if (trimmed.startsWith("[")) {
                val list = json.decodeFromString<List<SkinManifest>>(trimmed)
                SkinCatalogIndex(version = "1.0.0", skins = list)
            } else if (trimmed.contains("\"skins\"")) {
                json.decodeFromString<SkinCatalogIndex>(trimmed)
            } else {
                // Single skin.json manifest pointed directly
                val single = json.decodeFromString<SkinManifest>(trimmed)
                SkinCatalogIndex(version = single.version, skins = listOf(single))
            }
        }
    }

    suspend fun installRemoteSkin(skin: SkinManifest): Result<SkinManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val dlUrl = skin.downloadUrl?.takeIf { it.startsWith("http") }
            val prepared = if (dlUrl != null && (dlUrl.endsWith(".zip", true) || skin.bundleType == "zip")) {
                downloadAndInstallZipSkin(dlUrl, skin.id)
            } else {
                var enriched = skin
                val skinDir = File(context.filesDir, "skins/${safeId(skin.id)}").apply { mkdirs() }
                if (!skin.backgroundImageUrl.isNullOrBlank()) {
                    val bgFile = File(skinDir, "background.img")
                    if (downloadFile(skin.backgroundImageUrl, bgFile)) {
                        enriched = enriched.copy(localBackgroundPath = bgFile.absolutePath)
                    }
                }
                if (!skin.splashImageUrl.isNullOrBlank()) {
                    val spFile = File(skinDir, "splash.img")
                    if (downloadFile(skin.splashImageUrl, spFile)) {
                        enriched = enriched.copy(localSplashPath = spFile.absolutePath)
                    }
                }
                enriched
            }
            settingsRepo.setActiveSkin(prepared.id, json.encodeToString(prepared))
            prepared
        }
    }

    suspend fun importSkinFromLocalUri(uri: Uri): Result<SkinManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val name = uri.lastPathSegment.orEmpty().lowercase()
            val isZip = mime.contains("zip") || name.endsWith(".zip")
            val installed = context.contentResolver.openInputStream(uri)?.use { input ->
                if (isZip) {
                    installZipBundleStream(input, "local_${System.currentTimeMillis() % 10000}")
                } else {
                    val raw = input.readBytes().toString(Charsets.UTF_8)
                    json.decodeFromString<SkinManifest>(raw)
                }
            } ?: error("Tidak dapat membaca berkas skin")
            settingsRepo.setActiveSkin(installed.id, json.encodeToString(installed))
            installed
        }
    }

    private suspend fun downloadAndInstallZipSkin(url: String, fallbackId: String): SkinManifest {
        val req = Request.Builder().url(normalizeGithubUrl(url)).get().build()
        http.executeRaw(req).use { resp ->
            if (!resp.isSuccessful) error("Gagal mengunduh paket ZIP skin (HTTP ${resp.code})")
            val stream = resp.body?.byteStream() ?: error("Isi ZIP skin kosong")
            return installZipBundleStream(stream, fallbackId)
        }
    }

    /**
     * Ekstrak ZIP skin secara aman (HANYA .json & gambar .png/.jpg/.webp; blokir path traversal & file kode).
     */
    private fun installZipBundleStream(stream: InputStream, fallbackId: String): SkinManifest {
        val tempDir = File(context.cacheDir, "skin_tmp_${System.currentTimeMillis()}").apply { mkdirs() }
        var parsedManifest: SkinManifest? = null
        var bgFile: File? = null
        var splashFile: File? = null

        try {
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val entryName = entry.name.substringAfterLast('/').lowercase()
                    if (!entry.isDirectory && !entry.name.contains("..")) {
                        when {
                            entryName == "skin.json" || entryName.endsWith(".alisa-skin") || entryName.endsWith(".json") -> {
                                val text = zis.readBytes().toString(Charsets.UTF_8)
                                parsedManifest = json.decodeFromString<SkinManifest>(text)
                            }
                            entryName.startsWith("background.") && (entryName.endsWith(".png") || entryName.endsWith(".jpg") || entryName.endsWith(".jpeg") || entryName.endsWith(".webp")) -> {
                                val out = File(tempDir, entryName)
                                out.outputStream().use { zis.copyTo(it) }
                                bgFile = out
                            }
                            entryName.startsWith("splash.") && (entryName.endsWith(".png") || entryName.endsWith(".jpg") || entryName.endsWith(".jpeg") || entryName.endsWith(".webp")) -> {
                                val out = File(tempDir, entryName)
                                out.outputStream().use { zis.copyTo(it) }
                                splashFile = out
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val base = parsedManifest ?: error("Berkas skin.json tidak ditemukan di dalam arsip ZIP")
            val skinId = safeId(base.id.ifBlank { fallbackId })
            val finalDir = File(context.filesDir, "skins/$skinId").apply {
                deleteRecursively()
                mkdirs()
            }

            var finalBgPath: String? = null
            bgFile?.let { src ->
                val dest = File(finalDir, src.name)
                src.copyTo(dest, overwrite = true)
                finalBgPath = dest.absolutePath
            }
            var finalSplashPath: String? = null
            splashFile?.let { src ->
                val dest = File(finalDir, src.name)
                src.copyTo(dest, overwrite = true)
                finalSplashPath = dest.absolutePath
            }

            return base.copy(
                id = skinId,
                localBackgroundPath = finalBgPath,
                localSplashPath = finalSplashPath,
                bundleType = "zip",
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun downloadFile(url: String, dest: File): Boolean = runCatching {
        val req = Request.Builder().url(normalizeGithubUrl(url)).get().build()
        http.executeRaw(req).use { resp ->
            if (!resp.isSuccessful) return@runCatching false
            val stream = resp.body?.byteStream() ?: return@runCatching false
            dest.outputStream().use { out -> stream.copyTo(out) }
            true
        }
    }.getOrDefault(false)

    private fun normalizeGithubUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.contains("github.com/") && trimmed.contains("/blob/")) {
            trimmed.replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        } else trimmed
    }

    private fun safeId(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "custom_skin" }

    fun getTemplateAlgorithmDocumentation(): String = buildString {
        appendLine("ALGORITMA & FORMAT TEMPLATE SKIN ALISA (MULTI-FORMAT GITHUB)")
        appendLine("==========================================================")
        appendLine("1. Format Katalog Indeks GitHub (skins-index.json):")
        appendLine("   Berisi daftar objek `skins` dengan link download `.json` atau `.zip`.")
        appendLine()
        appendLine("2. Format Manifes Tunggal (`skin.json` atau `.alisa-skin`):")
        appendLine("   - `id`, `name`, `author`, `version`, `formatVersion`")
        appendLine("   - `light` & `dark`: warna hex `#RRGGBB` untuk `primary`, `onPrimary`, `background`, `surface`, `surfaceVariant`, `onBackground`, `secondary`, `accent`.")
        appendLine("   - Opsional URL gambar: `backgroundImageUrl`, `splashImageUrl`.")
        appendLine()
        appendLine("3. Format Bundel Aset (`skin-bundle.zip`):")
        appendLine("   - Wajib berisi `skin.json` (atau `*.alisa-skin`) di root arsip.")
        appendLine("   - Opsional: `background.png/jpg/webp` & `splash.png/jpg/webp`.")
        appendLine("   - Demi keamanan Google Play, Alisa hanya mengekstrak JSON & gambar (kode eksekusi ditolak).")
        appendLine()
        appendLine("Contoh skin.json:")
        appendLine(json.encodeToString(builtinSkins[1]))
    }
}
