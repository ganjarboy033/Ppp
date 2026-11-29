package com.mori.downloader.data.downloader

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.mori.downloader.data.local.HistoryRepository
import com.mori.downloader.data.local.PlaylistAndFolderRepository
import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.LocalSavedFile
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.data.network.HttpClientProvider
import com.mori.downloader.data.scraper.HeaderBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.InputStream

data class SavedMediaResult(
    val uriString: String,
    val displayPath: String,
    val sizeBytes: Long,
    val mimeType: String,
)

class MediaStorageHelper(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val playlistAndFolderRepo: PlaylistAndFolderRepository? = null,
) {
    fun inferMimeType(fileName: String, type: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            else -> when (type.uppercase()) {
                "VIDEO" -> "video/mp4"
                "MP3", "AUDIO" -> "audio/mpeg"
                "IMAGE", "PHOTO" -> "image/jpeg"
                "PDF" -> "application/pdf"
                else -> "application/octet-stream"
            }
        }
    }

    suspend fun saveTempFileToStorage(
        tempFile: File,
        desiredFileName: String,
        platform: String,
        type: String,
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.currentSettings()
        val mimeType = inferMimeType(desiredFileName, type)

        if (settings.customTreeUri.isNotBlank()) {
            val safResult = runCatching {
                saveToSafTree(Uri.parse(settings.customTreeUri), tempFile, desiredFileName, platform, mimeType, settings)
            }.getOrNull()
            if (safResult != null) return@withContext safResult
        }

        val isAudio = type.equals("MP3", ignoreCase = true) || type.equals("AUDIO", ignoreCase = true)
        val baseSubfolder = if (isAudio) settings.musicSubfolder else settings.downloadSubfolder
        val finalSubfolder = buildRelativeFolder(baseSubfolder, platform, settings.autoFolderPerPlatform)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreQ(tempFile, desiredFileName, finalSubfolder, mimeType, isAudio, type, settings.overwriteMode)
        } else {
            saveToAppExternalLegacy(tempFile, desiredFileName, finalSubfolder, mimeType)
        }
    }

    private fun buildRelativeFolder(base: String, platform: String, autoFolder: Boolean): String {
        val cleanBase = base.trim('/').ifBlank { "Download/Alisa" }
        if (!autoFolder || platform.isBlank()) return cleanBase
        val safePlat = FilenameGenerator.sanitize(platform, 24)
        return if (cleanBase.endsWith(safePlat, ignoreCase = true)) cleanBase else "$cleanBase/$safePlat"
    }

    private fun saveToSafTree(
        treeUri: Uri,
        tempFile: File,
        desiredFileName: String,
        platform: String,
        mimeType: String,
        settings: AppSettings,
    ): SavedMediaResult? {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!root.canWrite()) return null
        var targetDir = root
        if (settings.autoFolderPerPlatform && platform.isNotBlank()) {
            val safePlat = FilenameGenerator.sanitize(platform, 24)
            targetDir = root.findFile(safePlat)?.takeIf { it.isDirectory }
                ?: root.createDirectory(safePlat) ?: root
        }

        val existing = targetDir.findFile(desiredFileName)
        val finalName = if (existing != null) {
            when (settings.overwriteMode) {
                "skip" -> return SavedMediaResult(existing.uri.toString(), "${targetDir.name}/$desiredFileName", existing.length(), mimeType)
                "overwrite" -> {
                    existing.delete()
                    desiredFileName
                }
                else -> uniqueName(desiredFileName) { candidate -> targetDir.findFile(candidate) != null }
            }
        } else desiredFileName

        val docFile = targetDir.createFile(mimeType, finalName) ?: return null
        context.contentResolver.openOutputStream(docFile.uri)?.use { out ->
            tempFile.inputStream().use { input -> input.copyTo(out) }
        } ?: return null

        return SavedMediaResult(
            uriString = docFile.uri.toString(),
            displayPath = "${targetDir.name ?: "Alisa"}/$finalName",
            sizeBytes = tempFile.length(),
            mimeType = mimeType,
        )
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun saveViaMediaStoreQ(
        tempFile: File,
        desiredFileName: String,
        relativeSubfolder: String,
        mimeType: String,
        isAudio: Boolean,
        type: String,
        overwriteMode: String,
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val normalizedRel = normalizeRelativePathForCollection(relativeSubfolder, isAudio, type)
        val collection = when {
            normalizedRel.startsWith("Movies", ignoreCase = true) || normalizedRel.startsWith("DCIM", ignoreCase = true) ->
                if (mimeType.startsWith("image/")) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            normalizedRel.startsWith("Music", ignoreCase = true) ->
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            normalizedRel.startsWith("Pictures", ignoreCase = true) ->
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }

        val finalName = if (overwriteMode == "rename") {
            "${desiredFileName.substringBeforeLast('.')}_${System.currentTimeMillis() % 10000}.${desiredFileName.substringAfterLast('.', "bin")}"
        } else desiredFileName

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, normalizedRel)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collection, values)
            ?: error("MediaStore gagal membuat berkas $finalName")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                tempFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Tidak dapat membuka aliran output MediaStore")

            val commit = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, commit, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }

        return SavedMediaResult(
            uriString = itemUri.toString(),
            displayPath = "$normalizedRel/$finalName",
            sizeBytes = tempFile.length(),
            mimeType = mimeType,
        )
    }

    private fun normalizeRelativePathForCollection(path: String, isAudio: Boolean, type: String): String {
        val clean = path.trim('/')
        val root = clean.substringBefore('/')
        return when {
            root.equals("Download", ignoreCase = true) || root.equals("Downloads", ignoreCase = true) ->
                "Download/${clean.substringAfter('/', "Alisa")}".trimEnd('/')
            root.equals("Movies", ignoreCase = true) -> clean
            root.equals("Music", ignoreCase = true) -> clean
            root.equals("Pictures", ignoreCase = true) -> clean
            root.equals("DCIM", ignoreCase = true) -> clean
            isAudio -> "Music/$clean"
            type.equals("IMAGE", ignoreCase = true) -> "Pictures/$clean"
            else -> "Download/$clean"
        }
    }

    private fun saveToAppExternalLegacy(
        tempFile: File,
        desiredFileName: String,
        subfolder: String,
        mimeType: String,
    ): SavedMediaResult {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(root, subfolder).apply { mkdirs() }
        var target = File(dir, desiredFileName)
        if (target.exists()) {
            val base = desiredFileName.substringBeforeLast('.')
            val ext = desiredFileName.substringAfterLast('.', "bin")
            target = File(dir, "${base}_${System.currentTimeMillis() % 10000}.$ext")
        }
        tempFile.copyTo(target, overwrite = true)
        return SavedMediaResult(
            uriString = Uri.fromFile(target).toString(),
            displayPath = target.absolutePath,
            sizeBytes = target.length(),
            mimeType = mimeType,
        )
    }

    private fun uniqueName(baseName: String, exists: (String) -> Boolean): String {
        val name = baseName.substringBeforeLast('.')
        val ext = baseName.substringAfterLast('.', "")
        var idx = 1
        var candidate = baseName
        while (exists(candidate) && idx < 999) {
            candidate = if (ext.isNotBlank()) "${name}_$idx.$ext" else "${name}_$idx"
            idx++
        }
        return candidate
    }

    suspend fun exportCarouselToPdf(
        imageUrls: List<String>,
        title: String,
        platform: String,
        http: HttpClientProvider,
        historyRepo: HistoryRepository,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        if (imageUrls.isEmpty()) error("Tidak ada gambar untuk diekspor")
        val doc = PdfDocument()
        val tempPdf = File(context.cacheDir, "carousel_${System.currentTimeMillis()}.pdf")
        try {
            var addedPages = 0
            imageUrls.forEachIndexed { idx, imgUrl ->
                onProgress(idx + 1, imageUrls.size)
                val headers = HeaderBuilder.getAnti403Headers(imgUrl, platform, http.resolveUserAgent(), true)
                val reqBuilder = Request.Builder().url(imgUrl).get()
                headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                val bytes = runCatching {
                    http.executeRaw(reqBuilder.build()).use { resp -> resp.body?.bytes() }
                }.getOrNull() ?: return@forEachIndexed

                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@forEachIndexed
                try {
                    val pageW = bmp.width.coerceIn(480, 1440)
                    val scale = pageW.toFloat() / bmp.width.toFloat()
                    val pageH = (bmp.height * scale).toInt().coerceAtLeast(100)
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, addedPages + 1).create()
                    val page = doc.startPage(pageInfo)
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    val dest = android.graphics.Rect(0, 0, pageW, pageH)
                    canvas.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                    doc.finishPage(page)
                    addedPages++
                } finally {
                    bmp.recycle()
                }
            }
            if (addedPages == 0) error("Gagal mendekode gambar karosel")
            tempPdf.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }

        val fileName = "${FilenameGenerator.sanitize(title, 50)}_karosel.pdf"
        val saved = saveTempFileToStorage(tempPdf, fileName, platform, "PDF")
        tempPdf.delete()

        historyRepo.recordSavedFile(
            sourceUrl = imageUrls.firstOrNull().orEmpty(),
            platform = platform,
            title = "$title (PDF)",
            file = LocalSavedFile(
                uri = saved.uriString,
                path = saved.displayPath,
                type = "PDF",
                title = fileName,
                sizeBytes = saved.sizeBytes,
            ),
        )
        saved
    }

    suspend fun scanSavedMedia(favoriteUrisOrPaths: Set<String>): List<GalleryMediaItem> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<GalleryMediaItem>()
            val seenUris = HashSet<String>()
            val settings = settingsRepository.currentSettings()

            // 1. MediaStore entries created by Alisa or legacy Mori
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collections = listOf(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                )
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.MIME_TYPE,
                )
                for (uri in collections) {
                    runCatching {
                        context.contentResolver.query(
                            uri,
                            projection,
                            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                            arrayOf("%Alisa%", "%Mori%"),
                            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
                        )?.use { cursor ->
                            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)

                            while (cursor.moveToNext()) {
                                val id = cursor.getLong(idCol)
                                val name = cursor.getString(nameCol) ?: continue
                                val relPath = cursor.getString(pathCol) ?: "Alisa"
                                val size = cursor.getLong(sizeCol)
                                val dateSec = cursor.getLong(dateCol)
                                val mime = cursor.getString(mimeCol) ?: ""
                                val itemUri = ContentUris.withAppendedId(uri, id).toString()
                                if (seenUris.add(itemUri)) {
                                    results += GalleryMediaItem(
                                        id = itemUri,
                                        uriString = itemUri,
                                        name = name,
                                        displayPath = "$relPath$name",
                                        category = categorize(name, mime),
                                        sizeBytes = size,
                                        dateModifiedMillis = dateSec * 1000L,
                                        isFavorite = itemUri in favoriteUrisOrPaths || "$relPath$name" in favoriteUrisOrPaths,
                                        mimeType = mime.ifBlank { inferMimeType(name, "") },
                                        sourceTag = "Unduhan Alisa",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. App external downloads & music folders
            val extDirs = listOfNotNull(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC),
            )
            extDirs.forEach { extRoot ->
                if (extRoot.exists()) {
                    extRoot.walkTopDown().filter { it.isFile }.forEach { f ->
                        val uriStr = Uri.fromFile(f).toString()
                        if (seenUris.add(uriStr)) {
                            val mime = inferMimeType(f.name, "")
                            results += GalleryMediaItem(
                                id = uriStr,
                                uriString = uriStr,
                                name = f.name,
                                displayPath = f.relativeTo(extRoot).path,
                                category = categorize(f.name, mime),
                                sizeBytes = f.length(),
                                dateModifiedMillis = f.lastModified(),
                                isFavorite = uriStr in favoriteUrisOrPaths || f.absolutePath in favoriteUrisOrPaths,
                                mimeType = mime,
                                sourceTag = "Unduhan Alisa",
                            )
                        }
                    }
                }
            }

            // 3. Scan default custom download SAF tree (if set)
            if (settings.customTreeUri.isNotBlank()) {
                runCatching {
                    val root = DocumentFile.fromTreeUri(context, Uri.parse(settings.customTreeUri))
                    if (root != null) {
                        collectSafFiles(
                            dir = root,
                            prefix = "",
                            out = results,
                            seen = seenUris,
                            favorites = favoriteUrisOrPaths,
                            sourceTag = "Unduhan Alisa",
                            folderUri = settings.customTreeUri,
                            folderName = root.name ?: "Folder Unduhan",
                        )
                    }
                }
            }

            // 4. Scan user-added Local Device SAF Folders (Folder Perangkat)
            val savedFolders = playlistAndFolderRepo?.getSavedFolders().orEmpty()
            for (folder in savedFolders) {
                runCatching {
                    val root = DocumentFile.fromTreeUri(context, Uri.parse(folder.treeUri))
                    if (root != null) {
                        collectSafFiles(
                            dir = root,
                            prefix = folder.displayName,
                            out = results,
                            seen = seenUris,
                            favorites = favoriteUrisOrPaths,
                            sourceTag = "Folder Perangkat",
                            folderUri = folder.treeUri,
                            folderName = folder.displayName,
                        )
                    }
                }
            }

            results.sortedByDescending { it.dateModifiedMillis }
        }

    private fun collectSafFiles(
        dir: DocumentFile,
        prefix: String,
        out: MutableList<GalleryMediaItem>,
        seen: MutableSet<String>,
        favorites: Set<String>,
        sourceTag: String,
        folderUri: String?,
        folderName: String?,
        depth: Int = 0,
    ) {
        if (depth > 3) return
        for (child in dir.listFiles()) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val path = if (prefix.isBlank()) name else "$prefix/$name"
            if (child.isDirectory) {
                collectSafFiles(child, path, out, seen, favorites, sourceTag, folderUri, folderName, depth + 1)
            } else if (child.isFile) {
                val mime = child.type ?: inferMimeType(name, "")
                val cat = categorize(name, mime)
                if (sourceTag == "Folder Perangkat" && cat == MediaCategory.OTHER) continue
                val uriStr = child.uri.toString()
                if (seen.add(uriStr)) {
                    out += GalleryMediaItem(
                        id = uriStr,
                        uriString = uriStr,
                        name = name,
                        displayPath = path,
                        category = cat,
                        sizeBytes = child.length(),
                        dateModifiedMillis = child.lastModified(),
                        isFavorite = uriStr in favorites || path in favorites,
                        mimeType = mime,
                        sourceTag = sourceTag,
                        folderUri = folderUri,
                        folderName = folderName,
                    )
                }
            }
        }
    }

    suspend fun renameMediaItem(uriString: String, newDisplayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanNew = FilenameGenerator.sanitize(newDisplayName, 80)
            require(cleanNew.isNotBlank()) { "Nama berkas tidak boleh kosong." }
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                "file" -> {
                    val f = File(uri.path ?: error("Path file tidak valid"))
                    val ext = f.extension
                    val finalName = if (cleanNew.contains('.') || ext.isBlank()) cleanNew else "$cleanNew.$ext"
                    val dest = File(f.parentFile, finalName)
                    if (!f.renameTo(dest)) error("Gagal mengganti nama berkas.")
                    finalName
                }
                "content" -> {
                    val doc = DocumentFile.fromSingleUri(context, uri)
                    val curName = doc?.name.orEmpty()
                    val ext = curName.substringAfterLast('.', "")
                    val finalName = if (cleanNew.contains('.') || ext.isBlank()) cleanNew else "$cleanNew.$ext"
                    if (doc != null && doc.renameTo(finalName)) {
                        finalName
                    } else {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                        }
                        val updated = context.contentResolver.update(uri, values, null, null)
                        if (updated <= 0) error("Sistem menolak perubahan nama untuk berkas ini.")
                        finalName
                    }
                }
                else -> error("Skema URI tidak didukung untuk ganti nama.")
            }
        }
    }

    suspend fun extractMediaMetadata(uriString: String): Pair<Long, String> = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        runCatching {
            mmr.setDataSource(context, Uri.parse(uriString))
            val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            dur to artist
        }.getOrDefault(0L to "").also {
            runCatching { mmr.release() }
        }
    }

    suspend fun deleteMediaItem(uriString: String): Boolean = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        when (uri.scheme) {
            "content" -> {
                val deleted = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
                if (deleted) true
                else runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
            }
            "file" -> runCatching { File(uri.path ?: return@withContext false).delete() }.getOrDefault(false)
            else -> false
        }
    }

    fun openInputStream(uriString: String): InputStream? {
        val uri = Uri.parse(uriString)
        return if (uri.scheme == "file") File(uri.path ?: return null).inputStream()
        else context.contentResolver.openInputStream(uri)
    }

    fun calculateCacheSizeBytes(): Long {
        return context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearAppCache() {
        context.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    private fun categorize(name: String, mime: String): MediaCategory {
        val lower = name.lowercase()
        val m = mime.lowercase()
        return when {
            m.startsWith("video/") || lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mkv") || lower.endsWith(".mov") ->
                MediaCategory.VIDEO
            m.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".flac") || lower.endsWith(".ogg") ->
                MediaCategory.AUDIO
            m.startsWith("image/") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif") ->
                MediaCategory.IMAGE
            m == "application/pdf" || lower.endsWith(".pdf") ->
                MediaCategory.PDF
            else -> MediaCategory.OTHER
        }
    }
}
