package com.mori.downloader.data.scraper

import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.PendingServerUpdate
import com.mori.downloader.data.model.ScraperManifest
import com.mori.downloader.data.model.ScraperRuleOverride
import com.mori.downloader.data.model.ScraperServerSource
import com.mori.downloader.data.network.HttpClientProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed class ScraperUpdateCheckResult {
    data class UpdatesAvailable(val updates: List<PendingServerUpdate>) : ScraperUpdateCheckResult()
    data class UpToDate(val summary: String) : ScraperUpdateCheckResult()
    data class Failed(val reason: String) : ScraperUpdateCheckResult()
}

data class MultiServerSummaryStatus(
    val checkedServers: Int,
    val reachableServers: Int,
    val updatesCount: Int,
    val details: List<String>,
)

class ScraperManifestUpdater(
    private val http: HttpClientProvider,
    private val settingsRepo: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val _pendingUpdates = MutableStateFlow<List<PendingServerUpdate>>(emptyList())
    val pendingUpdates: StateFlow<List<PendingServerUpdate>> = _pendingUpdates.asStateFlow()

    private val _lastCheckSummary = MutableStateFlow<MultiServerSummaryStatus?>(null)
    val lastCheckSummary: StateFlow<MultiServerSummaryStatus?> = _lastCheckSummary.asStateFlow()

    suspend fun checkAllServers(isStartupAutoCheck: Boolean = false): ScraperUpdateCheckResult = coroutineScope {
        val settings = settingsRepo.awaitInitializedSettings()
        settingsRepo.markScraperCheckTimestamp()

        val defaultDeferred = async { checkDefaultServer(settings.scraperManifestUrl, settings.scraperManifestVersion, settings.scraperManifestSignature) }
        val aixiDeferred = async { checkAixiServer(settings.aixiRepoUrl, settings.aixiInstalledSignature) }
        val scraprDeferred = async { checkScraprServer(settings.scraprRepoUrl, settings.scraprInstalledSignature) }

        val outcomes = listOf(
            ScraperServerSource.DEFAULT to defaultDeferred.await(),
            ScraperServerSource.AIXI to aixiDeferred.await(),
            ScraperServerSource.SCRAPR to scraprDeferred.await(),
        )

        var reachable = 0
        val notes = mutableListOf<String>()
        val actionable = mutableListOf<PendingServerUpdate>()

        for ((source, outcome) in outcomes) {
            outcome.onSuccess { candidate ->
                reachable++
                if (candidate == null) {
                    notes += "${source.label}: Sudah terbaru"
                } else {
                    val dismissedSig = when (source) {
                        ScraperServerSource.DEFAULT -> settings.scraperManifestDismissedSig
                        ScraperServerSource.AIXI -> settings.aixiDismissedSignature
                        ScraperServerSource.SCRAPR -> settings.scraprDismissedSignature
                    }
                    val alreadyDismissed = isStartupAutoCheck && dismissedSig == candidate.remoteSignature
                    if (alreadyDismissed) {
                        notes += "${source.label}: Ditunda (${candidate.remoteVersion})"
                    } else {
                        actionable += candidate
                        notes += "${source.label}: Tersedia ${candidate.remoteVersion}"
                    }
                }
            }.onFailure { err ->
                notes += "${source.label}: ${err.message ?: "Tidak terjangkau"}"
            }
        }

        _lastCheckSummary.value = MultiServerSummaryStatus(
            checkedServers = 3,
            reachableServers = reachable,
            updatesCount = actionable.size,
            details = notes,
        )

        if (actionable.isNotEmpty()) {
            _pendingUpdates.value = actionable
            ScraperUpdateCheckResult.UpdatesAvailable(actionable)
        } else {
            _pendingUpdates.value = emptyList()
            if (reachable == 0) {
                ScraperUpdateCheckResult.Failed("Semua 3 server pembaruan tidak dapat dihubungi saat ini.")
            } else {
                ScraperUpdateCheckResult.UpToDate("Semua server scraper aktif sudah terbaru")
            }
        }
    }

    // Legacy compatibility helper
    suspend fun checkForUpdates(): ScraperUpdateCheckResult = checkAllServers(isStartupAutoCheck = false)

    suspend fun confirmAndApplyAllPending(): List<PendingServerUpdate> {
        val current = _pendingUpdates.value
        if (current.isEmpty()) return emptyList()
        settingsRepo.applyMultiServerUpdates(current)
        _pendingUpdates.value = emptyList()
        return current
    }

    suspend fun dismissAllPending() {
        val current = _pendingUpdates.value
        if (current.isNotEmpty()) {
            settingsRepo.dismissMultiServerUpdates(current)
        }
        _pendingUpdates.value = emptyList()
    }

    private suspend fun checkDefaultServer(
        url: String,
        installedVersion: String,
        installedSignature: String,
    ): Result<PendingServerUpdate?> = runCatching {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http")) error("URL tidak valid")
        val res = http.getString(
            trimmed,
            mapOf("Accept" to "application/json", "User-Agent" to "Alisa-Android/5.0"),
        )
        if (!res.isSuccessful || res.body.isBlank()) error("HTTP ${res.code}")
        val manifest = json.decodeFromString<ScraperManifest>(res.body)
        val bodyHash = SettingsRepository.sha256(res.body.trim()).take(12)
        val sig = "v${manifest.version}#$bodyHash"

        val isSameInstalled = if (installedSignature.isNotBlank()) {
            sig == installedSignature
        } else {
            compareVersions(manifest.version, installedVersion) <= 0
        }
        if (isSameInstalled) {
            null
        } else {
            PendingServerUpdate(
                source = ScraperServerSource.DEFAULT,
                remoteVersion = "v${manifest.version}",
                remoteSignature = sig,
                changelog = manifest.changelog.ifBlank { "Pembaruan aturan manifest scraper v${manifest.version}" },
                rawPayload = res.body,
                parsedManifest = manifest,
            )
        }
    }

    private suspend fun checkAixiServer(
        repoUrl: String,
        installedSignature: String,
    ): Result<PendingServerUpdate?> = runCatching {
        val trimmed = repoUrl.trim()
        if (!trimmed.startsWith("http")) error("URL Aixi tidak valid")
        val res = http.getString(
            trimmed,
            mapOf(
                "Accept" to "application/vnd.github+json, application/json",
                "User-Agent" to "Alisa-Android/5.0",
            ),
        )
        if (!res.isSuccessful || res.body.isBlank()) error("HTTP ${res.code}")

        val root = json.parseToJsonElement(res.body).jsonObject
        val sha = root["sha"]?.jsonPrimitive?.contentOrNull
        if (!sha.isNullOrBlank()) {
            val shortSha = sha.take(8)
            val commitObj = root["commit"]?.jsonObject
            val msg = commitObj?.get("message")?.jsonPrimitive?.contentOrNull?.lineSequence()?.firstOrNull().orEmpty()
            val date = commitObj?.get("committer")?.jsonObject?.get("date")?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
            val sig = "aixi#$shortSha"
            if (sig == installedSignature) return@runCatching null
            PendingServerUpdate(
                source = ScraperServerSource.AIXI,
                remoteVersion = "rev-$shortSha",
                remoteSignature = sig,
                changelog = buildString {
                    append("Commit Aixi ($shortSha)")
                    if (date.isNotBlank()) append(" • $date")
                    if (msg.isNotBlank()) append("\n$msg")
                },
                rawPayload = res.body,
            )
        } else {
            val pkgVersion = root["version"]?.jsonPrimitive?.contentOrNull ?: "latest"
            val hash = SettingsRepository.sha256(res.body.trim()).take(10)
            val sig = "aixi-$pkgVersion#$hash"
            if (sig == installedSignature) return@runCatching null
            PendingServerUpdate(
                source = ScraperServerSource.AIXI,
                remoteVersion = "v$pkgVersion",
                remoteSignature = sig,
                changelog = "Pembaruan konfigurasi Server Aixi ($pkgVersion)",
                rawPayload = res.body,
            )
        }
    }

    private suspend fun checkScraprServer(
        repoUrl: String,
        installedSignature: String,
    ): Result<PendingServerUpdate?> = runCatching {
        val trimmed = repoUrl.trim()
        if (!trimmed.startsWith("http")) error("URL Scrapr tidak valid")
        val pkgRes = http.getString(
            trimmed,
            mapOf("Accept" to "application/json", "User-Agent" to "Alisa-Android/5.0"),
        )
        if (!pkgRes.isSuccessful || pkgRes.body.isBlank()) error("HTTP ${pkgRes.code}")

        val pkgObj = runCatching { json.parseToJsonElement(pkgRes.body).jsonObject }.getOrNull()
        val pkgVersion = pkgObj?.get("version")?.jsonPrimitive?.contentOrNull ?: "1.0.0"

        // Opsional: cek commit & daftar modul di coflyn/scrapr/lib
        val commitRes = runCatching {
            http.getString(
                "https://api.github.com/repos/coflyn/scrapr/commits/main",
                mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Alisa-Android/5.0"),
            )
        }.getOrNull()

        val commitObj = commitRes?.takeIf { it.isSuccessful }?.let {
            runCatching { json.parseToJsonElement(it.body).jsonObject }.getOrNull()
        }
        val commitSha = commitObj?.get("sha")?.jsonPrimitive?.contentOrNull
        val commitMsg = commitObj?.get("commit")?.jsonObject
            ?.get("message")?.jsonPrimitive?.contentOrNull
            ?.lineSequence()?.firstOrNull().orEmpty()

        val modules = runCatching {
            val libRes = http.getString(
                "https://api.github.com/repos/coflyn/scrapr/contents/lib",
                mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Alisa-Android/5.0"),
            )
            if (libRes.isSuccessful) {
                json.parseToJsonElement(libRes.body).jsonArray.mapNotNull { el ->
                    el.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                }.sorted()
            } else emptyList()
        }.getOrDefault(emptyList())

        val revHash = commitSha?.take(10) ?: SettingsRepository.sha256(pkgRes.body.trim()).take(10)
        val sig = "scrapr-v$pkgVersion#$revHash"
        if (sig == installedSignature) return@runCatching null

        val changelog = buildString {
            append("Scrapr (coflyn/scrapr) v$pkgVersion • rev ${revHash.take(7)}")
            if (commitMsg.isNotBlank()) append("\n$commitMsg")
            if (modules.isNotEmpty()) append("\nModul lib/: ${modules.joinToString(", ")}")
        }

        PendingServerUpdate(
            source = ScraperServerSource.SCRAPR,
            remoteVersion = "v$pkgVersion-${revHash.take(7)}",
            remoteSignature = sig,
            changelog = changelog,
            rawPayload = pkgRes.body,
            detectedModules = modules,
        )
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
            version = "5.1.0",
            updatedAt = "2026-11-28",
            changelog = "Sinkronisasi Scrapr lib/ & Aixi",
            minAppVersion = "5.0.0",
            rules = listOf(
                ScraperRuleOverride("tiktok", "https://tikwm.com", "https://snaptik.app", true, "TikWM & SnapTik aktif"),
                ScraperRuleOverride("youtube", "https://pipedapi.kavin.rocks", "https://inv.nadeko.net", true, "Piped & Invidious aktif"),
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
