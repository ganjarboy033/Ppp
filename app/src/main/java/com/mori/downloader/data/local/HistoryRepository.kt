package com.mori.downloader.data.local

import com.mori.downloader.data.model.LocalSavedFile
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI

data class HistoryItem(
    val cleanUrlKey: String,
    val url: String,
    val sourceUrl: String,
    val platform: String,
    val title: String,
    val thumbnail: String?,
    val localThumbnail: String?,
    val localUri: String?,
    val favorite: Boolean,
    val favTimestamp: Long,
    val timestamp: Long,
    val options: List<MediaOption>,
    val localFiles: List<LocalSavedFile>,
)

class HistoryRepository(
    private val dao: HistoryDao,
    private val settingsRepository: SettingsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val historyFlow: Flow<List<HistoryItem>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun saveAnalyzedResult(result: ScrapeResult, url: String) {
        val settings = settingsRepository.currentSettings()
        if (settings.incognitoMode) return

        val key = cleanUrlKey(url)
        val existing = dao.findByKey(key)
        val cleanTitle = result.title
            .replace(Regex("#[^\\s#]+"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .ifBlank { "Content" }

        val existingFiles = existing?.let { parseLocalFiles(it.localFilesJson) } ?: emptyList()

        val entity = HistoryEntity(
            cleanUrlKey = key,
            url = url,
            sourceUrl = result.sourceUrl.ifBlank { url },
            platform = result.platform,
            title = cleanTitle,
            thumbnail = result.thumbnail ?: existing?.thumbnail,
            localThumbnail = existing?.localThumbnail,
            localUri = existing?.localUri,
            favorite = existing?.favorite ?: false,
            favTimestamp = existing?.favTimestamp ?: 0L,
            timestamp = System.currentTimeMillis(),
            optionsJson = json.encodeToString(result.options),
            localFilesJson = json.encodeToString(existingFiles),
        )
        dao.upsert(entity)
        trimToLimitIfNeeded(settings.historyLimit)
    }

    suspend fun recordSavedFile(
        sourceUrl: String,
        platform: String,
        title: String,
        file: LocalSavedFile,
        thumbnail: String? = null,
    ) {
        val settings = settingsRepository.currentSettings()
        settingsRepository.incrementTotalDownloads()
        if (settings.incognitoMode) return

        val key = cleanUrlKey(sourceUrl.ifBlank { file.uri })
        val existing = dao.findByKey(key)
        val currentFiles = existing?.let { parseLocalFiles(it.localFilesJson).toMutableList() } ?: mutableListOf()
        if (currentFiles.none { it.uri == file.uri || (it.path.isNotBlank() && it.path == file.path) }) {
            currentFiles.add(file)
        }
        val cleanTitle = title.ifBlank { existing?.title ?: "Downloaded Media" }
        val resolvedThumb = existing?.thumbnail ?: thumbnail ?: file.thumbnail

        val entity = HistoryEntity(
            cleanUrlKey = key,
            url = existing?.url ?: sourceUrl.ifBlank { file.uri },
            sourceUrl = existing?.sourceUrl ?: sourceUrl.ifBlank { file.uri },
            platform = existing?.platform ?: platform,
            title = existing?.title?.takeIf { it.isNotBlank() } ?: cleanTitle,
            thumbnail = resolvedThumb,
            localThumbnail = file.thumbnail ?: existing?.localThumbnail ?: resolvedThumb,
            localUri = file.uri,
            favorite = existing?.favorite ?: false,
            favTimestamp = existing?.favTimestamp ?: 0L,
            timestamp = existing?.timestamp ?: System.currentTimeMillis(),
            optionsJson = existing?.optionsJson ?: "[]",
            localFilesJson = json.encodeToString(currentFiles),
        )
        dao.upsert(entity)
        trimToLimitIfNeeded(settings.historyLimit)
    }

    suspend fun toggleFavorite(cleanUrlKey: String): Boolean {
        val existing = dao.findByKey(cleanUrlKey) ?: return false
        val next = !existing.favorite
        dao.updateFavorite(cleanUrlKey, next, if (next) System.currentTimeMillis() else 0L)
        return next
    }

    suspend fun toggleFavoriteByUrlOrUri(urlOrUri: String): Boolean {
        val all = dao.getAll()
        val cleaned = cleanUrlKey(urlOrUri)
        val match = all.firstOrNull { item ->
            item.cleanUrlKey == cleaned ||
                item.url == urlOrUri ||
                item.sourceUrl == urlOrUri ||
                item.localUri == urlOrUri ||
                parseLocalFiles(item.localFilesJson).any { it.uri == urlOrUri || it.path == urlOrUri }
        } ?: return false
        val next = !match.favorite
        dao.updateFavorite(match.cleanUrlKey, next, if (next) System.currentTimeMillis() else 0L)
        return next
    }

    suspend fun getAllItems(): List<HistoryItem> = dao.getAll().map { it.toDomain() }

    suspend fun deleteItem(cleanUrlKey: String) {
        dao.deleteByKey(cleanUrlKey)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun autoClearOldHistory(days: Int) {
        if (days <= 0) return
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        dao.deleteOlderThan(cutoff)
    }

    private suspend fun trimToLimitIfNeeded(limit: Int) {
        if (limit <= 0) return
        val all = dao.getAll()
        val nonFavs = all.filter { !it.favorite }
        val allowedNonFav = (limit - all.count { it.favorite }).coerceAtLeast(0)
        if (nonFavs.size > allowedNonFav) {
            nonFavs.drop(allowedNonFav).forEach { dao.deleteByKey(it.cleanUrlKey) }
        }
    }

    private fun HistoryEntity.toDomain(): HistoryItem = HistoryItem(
        cleanUrlKey = cleanUrlKey,
        url = url,
        sourceUrl = sourceUrl,
        platform = platform,
        title = title,
        thumbnail = thumbnail,
        localThumbnail = localThumbnail,
        localUri = localUri,
        favorite = favorite,
        favTimestamp = favTimestamp,
        timestamp = timestamp,
        options = parseOptions(optionsJson),
        localFiles = parseLocalFiles(localFilesJson),
    )

    private fun parseOptions(raw: String): List<MediaOption> = runCatching {
        json.decodeFromString<List<MediaOption>>(raw)
    }.getOrDefault(emptyList())

    private fun parseLocalFiles(raw: String): List<LocalSavedFile> = runCatching {
        json.decodeFromString<List<LocalSavedFile>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        fun cleanUrlKey(raw: String): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("http", ignoreCase = true)) return trimmed
            return runCatching {
                val u = URI(trimmed)
                val host = (u.host ?: "").lowercase().removePrefix("www.")
                val path = (u.path ?: "").trimEnd('/')
                val keepQuery = u.query?.split('&')?.filter { param ->
                    val k = param.substringBefore('=').lowercase()
                    k in setOf("v", "list", "p", "id", "item_ids", "modal_id", "pwd", "password")
                }?.joinToString("&")
                if (keepQuery.isNullOrBlank()) "$host$path" else "$host$path?$keepQuery"
            }.getOrDefault(trimmed.substringBefore('#'))
        }
    }
}
