package com.mori.downloader.data.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.mori.downloader.data.downloader.FilenameGenerator
import com.mori.downloader.data.downloader.MediaStorageHelper
import com.mori.downloader.data.downloader.SavedMediaResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VideoMetadata(
    val durationSec: Double,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val name: String,
)

data class VideoEstimate(
    val estimatedBytes: Long,
    val percentReduction: Int,
)

data class ProcessedToolResult(
    val tempFile: File,
    val originalSize: Long,
    val outputSize: Long,
    val summaryText: String,
    val outputExt: String,
    val outputType: String,
)

class MediaToolsEngine(
    private val context: Context,
    private val storageHelper: MediaStorageHelper,
) {
    suspend fun getVideoMetadata(uri: Uri, displayName: String, sizeBytes: Long): VideoMetadata =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
                VideoMetadata(
                    durationSec = (durMs / 1000.0).coerceAtLeast(1.0),
                    width = w,
                    height = h,
                    sizeBytes = sizeBytes,
                    name = displayName,
                )
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun estimateVideoCompression(
        originalSize: Long,
        durationSec: Double,
        level: String,
        customScale: Float,
        customBitrate: Int,
        muteAudio: Boolean,
    ): VideoEstimate {
        val dur = durationSec.coerceAtLeast(1.0)
        val targetBitrate = when (level) {
            "low" -> 4_000_000
            "medium" -> 2_200_000
            "high" -> 1_100_000
            else -> customBitrate
        }
        val audioBitrate = if (muteAudio) 0 else 128_000
        val estBytes = (((targetBitrate + audioBitrate) * dur) / 8.0).toLong().coerceIn(50_000L, originalSize.coerceAtLeast(50_000L))
        val pct = if (originalSize > 0) (((originalSize - estBytes) * 100) / originalSize).toInt().coerceIn(5, 95) else 30
        return VideoEstimate(estBytes, pct)
    }

    @OptIn(UnstableApi::class)
    suspend fun compressVideo(
        inputUri: Uri,
        meta: VideoMetadata,
        level: String,
        customScale: Float,
        customBitrate: Int,
        muteAudio: Boolean,
        onProgress: (Int) -> Unit,
    ): ProcessedToolResult {
        val effScale = when (level) {
            "low" -> 1.0f
            "medium" -> 0.75f
            "high" -> 0.5f
            else -> customScale.coerceIn(0.25f, 1.0f)
        }
        val effBitrate = when (level) {
            "low" -> 4_000_000
            "medium" -> 2_200_000
            "high" -> 1_100_000
            else -> customBitrate.coerceIn(400_000, 12_000_000)
        }

        val targetW = (((meta.width * effScale) / 2f).toInt() * 2).coerceAtLeast(160)
        val targetH = (((meta.height * effScale) / 2f).toInt() * 2).coerceAtLeast(120)
        val outFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        runTransformer(
            inputUri = inputUri,
            outputFile = outFile,
            configureEditedItem = {
                setRemoveAudio(muteAudio)
                setEffects(Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT))))
            },
            configureTransformer = {
                setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(effBitrate).build()
                        )
                        .build()
                )
            },
            onProgress = onProgress,
        )

        val outSize = outFile.length()
        val savedPct = if (meta.sizeBytes > 0) (((meta.sizeBytes - outSize) * 100) / meta.sizeBytes).toInt() else 0
        return ProcessedToolResult(
            tempFile = outFile,
            originalSize = meta.sizeBytes,
            outputSize = outSize,
            summaryText = "$targetW×$targetH • ${if (savedPct >= 0) "-$savedPct%" else "+${-savedPct}%"} • MP4",
            outputExt = "mp4",
            outputType = "VIDEO",
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun convertVideoFps(
        inputUri: Uri,
        meta: VideoMetadata,
        targetFps: Int,
        onProgress: (Int) -> Unit,
    ): ProcessedToolResult {
        val fps = targetFps.coerceIn(1, 120)
        val outFile = File(context.cacheDir, "fps_${fps}_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        runTransformer(
            inputUri = inputUri,
            outputFile = outFile,
            configureEditedItem = {
                setEffects(Effects(emptyList(), listOf(FrameDropEffect.createSimpleFrameDropEffect(fps.toFloat(), fps.toFloat()))))
            },
            onProgress = onProgress,
        )

        return ProcessedToolResult(
            tempFile = outFile,
            originalSize = meta.sizeBytes,
            outputSize = outFile.length(),
            summaryText = "$fps FPS • ${meta.width}×${meta.height} • MP4",
            outputExt = "mp4",
            outputType = "VIDEO",
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun extractAudio(
        inputUri: Uri,
        originalSize: Long,
        onProgress: (Int) -> Unit,
    ): ProcessedToolResult {
        val outFile = File(context.cacheDir, "audio_${System.currentTimeMillis()}.m4a")
        if (outFile.exists()) outFile.delete()

        runTransformer(
            inputUri = inputUri,
            outputFile = outFile,
            configureEditedItem = {
                setRemoveVideo(true)
            },
            onProgress = onProgress,
        )

        return ProcessedToolResult(
            tempFile = outFile,
            originalSize = originalSize,
            outputSize = outFile.length(),
            summaryText = "AAC Audio Track • M4A",
            outputExt = "m4a",
            outputType = "MP3",
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformer(
        inputUri: Uri,
        outputFile: File,
        configureEditedItem: EditedMediaItem.Builder.() -> Unit = {},
        configureTransformer: Transformer.Builder.() -> Unit = {},
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            var polling = true
            lateinit var transformer: Transformer

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    polling = false
                    onProgress(100)
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    polling = false
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            }

            transformer = Transformer.Builder(context)
                .apply(configureTransformer)
                .addListener(listener)
                .build()

            val edited = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
                .apply(configureEditedItem)
                .build()

            transformer.start(edited, outputFile.absolutePath)

            val holder = ProgressHolder()
            val pollRunnable = object : Runnable {
                override fun run() {
                    if (!polling || !cont.isActive) return
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED && polling) {
                        mainHandler.postDelayed(this, 250)
                    }
                }
            }
            mainHandler.postDelayed(pollRunnable, 250)

            cont.invokeOnCancellation {
                polling = false
                mainHandler.post { runCatching { transformer.cancel() } }
            }
        }
    }

    suspend fun convertImage(
        inputUri: Uri,
        originalSize: Long,
        format: String, // "jpeg", "png", "webp"
        qualityPercent: Int,
        scale: Float,
    ): ProcessedToolResult = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(inputUri)?.use { it.readBytes() }
            ?: error("Could not read selected image")
        var bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: error("Unsupported image format")

        // Apply EXIF rotation
        val orientation = runCatching {
            context.contentResolver.openInputStream(inputUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            bitmap = rotated
        }

        val targetW = (bitmap.width * scale.coerceIn(0.25f, 1.0f)).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale.coerceIn(0.25f, 1.0f)).toInt().coerceAtLeast(1)
        val scaled = if (targetW != bitmap.width || targetH != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true).also { bitmap.recycle() }
        } else bitmap

        val (compressFmt, ext) = when (format.lowercase()) {
            "png" -> Bitmap.CompressFormat.PNG to "png"
            "webp" -> {
                val webpFmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                webpFmt to "webp"
            }
            else -> Bitmap.CompressFormat.JPEG to "jpg"
        }

        val outFile = File(context.cacheDir, "img_${System.currentTimeMillis()}.$ext")
        outFile.outputStream().use { out ->
            if (ext == "jpg") {
                val rgb = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                val c = Canvas(rgb)
                c.drawColor(Color.WHITE)
                c.drawBitmap(scaled, 0f, 0f, null)
                rgb.compress(compressFmt, qualityPercent.coerceIn(10, 100), out)
                rgb.recycle()
            } else {
                scaled.compress(compressFmt, qualityPercent.coerceIn(10, 100), out)
            }
        }
        scaled.recycle()

        ProcessedToolResult(
            tempFile = outFile,
            originalSize = originalSize,
            outputSize = outFile.length(),
            summaryText = "$targetW×$targetH • ${ext.uppercase()}",
            outputExt = ext,
            outputType = "IMAGE",
        )
    }

    suspend fun compressPdf(
        inputUri: Uri,
        originalSize: Long,
        level: String, // "low", "medium", "high"
        onProgress: (Int, Int) -> Unit,
    ): ProcessedToolResult = withContext(Dispatchers.IO) {
        val (scale, jpegQuality) = when (level) {
            "low" -> 1.1f to 85
            "high" -> 0.7f to 50
            else -> 0.9f to 70
        }
        val pfd = context.contentResolver.openFileDescriptor(inputUri, "r")
            ?: error("Unable to open PDF file")

        val outFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        var pageCount = 0

        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                pageCount = renderer.pageCount
                if (pageCount <= 0) error("PDF has no readable pages")

                for (i in 0 until pageCount) {
                    onProgress(i + 1, pageCount)
                    renderer.openPage(i).use { page ->
                        val bmpW = (page.width * scale).toInt().coerceIn(200, 1800)
                        val bmpH = (page.height * scale).toInt().coerceIn(200, 2600)
                        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        // Re-encode through JPEG compression
                        val jpegStream = java.io.ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality, jpegStream)
                        bmp.recycle()
                        val recompressed = BitmapFactory.decodeByteArray(jpegStream.toByteArray(), 0, jpegStream.size())

                        val pageInfo = PdfDocument.PageInfo.Builder(page.width, page.height, i + 1).create()
                        val outPage = doc.startPage(pageInfo)
                        outPage.canvas.drawColor(Color.WHITE)
                        outPage.canvas.drawBitmap(
                            recompressed,
                            null,
                            android.graphics.Rect(0, 0, page.width, page.height),
                            Paint(Paint.FILTER_BITMAP_FLAG)
                        )
                        recompressed.recycle()
                        doc.finishPage(outPage)
                    }
                }
            }
        }

        outFile.outputStream().use { doc.writeTo(it) }
        doc.close()

        ProcessedToolResult(
            tempFile = outFile,
            originalSize = originalSize,
            outputSize = outFile.length(),
            summaryText = "$pageCount pages • PDF",
            outputExt = "pdf",
            outputType = "PDF",
        )
    }

    suspend fun saveToolOutput(
        result: ProcessedToolResult,
        baseName: String,
    ): SavedMediaResult {
        val cleanBase = FilenameGenerator.sanitize(baseName.substringBeforeLast('.'), 50)
        val fileName = "${cleanBase}_${System.currentTimeMillis() % 10000}.${result.outputExt}"
        return storageHelper.saveTempFileToStorage(
            tempFile = result.tempFile,
            desiredFileName = fileName,
            platform = "Tools",
            type = result.outputType,
        )
    }
}
