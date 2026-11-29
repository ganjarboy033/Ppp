package com.mori.downloader.data.downloader

import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.AppSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FilenameGenerator {
    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val MULTI_SPACE = Regex("""\s+""")

    fun sanitize(raw: String, maxLen: Int = 80): String {
        val cleaned = raw
            .replace(INVALID_FILENAME_CHARS, "_")
            .replace(MULTI_SPACE, " ")
            .trim()
            .trim('.')
        if (cleaned.isBlank()) return "Mori_Media"
        return if (cleaned.length > maxLen) cleaned.take(maxLen).trim() else cleaned
    }

    suspend fun generateFilename(
        title: String,
        platform: String,
        quality: String,
        extension: String,
        settings: AppSettings,
        settingsRepo: SettingsRepository,
    ): String {
        val ext = extension.trimStart('.').lowercase().ifBlank { "mp4" }
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HH-mm-ss", Locale.US).format(now)
        val safeTitle = sanitize(title, 65)
        val safePlatform = sanitize(platform.ifBlank { "Mori" }, 24).lowercase()
        val safeQuality = sanitize(quality.ifBlank { "HD" }, 20)
        val num = settingsRepo.nextPlatformCounter(safePlatform)
        val numStr = num.toString().padStart(3, '0')

        val baseName = when (settings.filenameTemplate) {
            "title" -> safeTitle
            "title-date" -> "${safeTitle}_$dateStr"
            "title-platform" -> "${safeTitle}_$safePlatform"
            "platform_date_number" -> "${safePlatform}_${dateStr}_$numStr"
            "platform_time_number" -> "${safePlatform}_${timeStr}_$numStr"
            "platform_quality_number" -> "${safePlatform}_${safeQuality}_$numStr"
            "platform_date_time_quality_number" -> "${safePlatform}_${dateStr}_${timeStr}_${safeQuality}_$numStr"
            "custom" -> {
                val pattern = settings.customFilenamePattern.ifBlank { "{platform}_{date}_{num}" }
                pattern
                    .replace("{title}", safeTitle)
                    .replace("{platform}", safePlatform)
                    .replace("{date}", dateStr)
                    .replace("{time}", timeStr)
                    .replace("{quality}", safeQuality)
                    .replace("{num}", numStr)
                    .replace("{timestamp}", (System.currentTimeMillis() / 1000).toString())
                    .let { sanitize(it, 90) }
            }
            else -> "${safePlatform}_${dateStr}_$numStr"
        }

        return "$baseName.$ext"
    }

    fun inferExtension(url: String, type: String, formatHint: String = ""): String {
        val hint = formatHint.lowercase().trimStart('.')
        if (hint in setOf("mp4", "webm", "mov", "mkv", "mp3", "m4a", "wav", "ogg", "flac", "jpg", "jpeg", "png", "webp", "gif", "pdf", "zip")) {
            return hint
        }
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
        val extFromPath = cleanPath.substringAfterLast('.', "")
        if (extFromPath in setOf("mp4", "webm", "mov", "mkv", "mp3", "m4a", "wav", "ogg", "flac", "jpg", "jpeg", "png", "webp", "gif", "pdf", "zip")) {
            return extFromPath
        }
        return when (type.uppercase()) {
            "MP3", "AUDIO" -> "mp3"
            "IMAGE", "PHOTO" -> "jpg"
            "PDF" -> "pdf"
            else -> "mp4"
        }
    }
}
