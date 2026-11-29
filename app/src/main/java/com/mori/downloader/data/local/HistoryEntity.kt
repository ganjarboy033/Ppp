package com.mori.downloader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.mori.downloader.data.model.LocalSavedFile
import com.mori.downloader.data.model.MediaOption
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "download_history")
data class HistoryEntity(
    @PrimaryKey
    val cleanUrlKey: String,
    val url: String,
    val sourceUrl: String,
    val platform: String,
    val title: String,
    val thumbnail: String? = null,
    val localThumbnail: String? = null,
    val localUri: String? = null,
    val favorite: Boolean = false,
    val favTimestamp: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val optionsJson: String = "[]",
    val localFilesJson: String = "[]",
)

class MoriTypeConverters {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @TypeConverter
    fun fromOptionsList(list: List<MediaOption>): String = json.encodeToString(list)

    @TypeConverter
    fun toOptionsList(raw: String): List<MediaOption> = runCatching {
        json.decodeFromString<List<MediaOption>>(raw)
    }.getOrDefault(emptyList())

    @TypeConverter
    fun fromLocalFilesList(list: List<LocalSavedFile>): String = json.encodeToString(list)

    @TypeConverter
    fun toLocalFilesList(raw: String): List<LocalSavedFile> = runCatching {
        json.decodeFromString<List<LocalSavedFile>>(raw)
    }.getOrDefault(emptyList())
}
