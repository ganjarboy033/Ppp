package com.mori.downloader.data.scraper

import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.ScraperManifest
import com.mori.downloader.data.model.ScraperRuleOverride
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed class ScraperUpdateCheckResult {
    data class UpdateAvailable(val manifest: ScraperManifest, val rawJson: String) : ScraperUpdateCheckResult()
    data class UpToDate(val currentVersion: String) : ScraperUpdateCheckResult()
    data class Failed(val reason: String) : ScraperUpdateCheckResult()
}

class ScraperManifestUpdater(
    private val http: HttpClientProvider,
    private val settingsRepo: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val _pendingUpdate = MutableStateFlow<ScraperUpdateCheckResult.UpdateAvailable?>(null)
    val pendingUpdate: StateFlow<ScraperUpdateCheckResult.UpdateAvailable?> = _pendingUpdate.asStateFlow()

    suspend fun checkForUpdates(): ScraperUpdateCheckResult {
        val settings = settingsRepo.currentSettings()
        val url = settings.scraperManifestUrl.trim()
        if (!url.startsWith("http")) {
            return ScraperUpdateCheckResult.Failed("URL manifest scraper belum valid.")
        }
        return runCatching {
            val res = http.getString(url, mapOf("Accept" to "application/json", "User-Agent" to "Alisa-App/5.0"))
            settingsRepo.markScraperCheckTimestamp()
            if (!res.isSuccessful) {
                error("Server mengembalikan HTTP ${res.code} (belum ada rilis manifest terbaru di URL tersebut).")
            }
            val manifest = json.decodeFromString<ScraperManifest>(res.body)
            val isNewer = compareVersions(manifest.version, settings.scraperManifestVersion) > 0 ||
                (manifest.version == settings.scraperManifestVersion && res.body.trim() != settings.scraperManifestJson.trim())
            if (isNewer) {
                val proposal = ScraperUpdateCheckResult.UpdateAvailable(manifest, res.body)
                _pendingUpdate.value = proposal
                proposal
            } else {
                _pendingUpdate.value = null
                ScraperUpdateCheckResult.UpToDate(settings.scraperManifestVersion)
            }
        }.getOrElse { err ->
            ScraperUpdateCheckResult.Failed(err.message ?: "Gagal memeriksa pembaruan scraper.")
        }
    }

    suspend fun confirmAndApplyPendingUpdate(): ScraperManifest? {
        val pending = _pendingUpdate.value ?: return null
        settingsRepo.applyScraperManifest(pending.manifest.version, pending.rawJson)
        _pendingUpdate.value = null
        return pending.manifest
    }

    fun dismissPendingUpdate() {
        _pendingUpdate.value = null
    }

    suspend fun getActiveManifest(): ScraperManifest? {
        val raw = settingsRepo.currentSettings().scraperManifestJson
        if (raw.isBlank()) return null
        return runCatching { json.decodeFromString<ScraperManifest>(raw) }.getOrNull()
    }

    suspend fun getRuleForPlatform(platformId: String): ScraperRuleOverride? {
        val manifest = getActiveManifest() ?: return null
        return manifest.rules.firstOrNull { it.platform.equals(platformId, ignoreCase = true) }
    }

    fun sampleManifestJson(): String = json.encodeToString(
        ScraperManifest(
            version = "5.0.1",
            updatedAt = "2026-11-28",
            changelog = "Perbaikan endpoint TikTok SnapTik & Invidious YouTube node",
            minAppVersion = "5.0.0",
            rules = listOf(
                ScraperRuleOverride("tiktok", "https://snaptik.app", "https://ssstik.io", true, "Gunakan SnapTik v2026"),
                ScraperRuleOverride("youtube", "https://inv.nadeko.net", "https://invidious.nerdvpn.de", true, "Node utama aktif"),
            ),
        )
    )

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
