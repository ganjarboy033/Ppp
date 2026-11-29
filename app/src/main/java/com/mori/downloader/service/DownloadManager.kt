package com.mori.downloader.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import com.mori.downloader.data.downloader.FilenameGenerator
import com.mori.downloader.data.downloader.MediaStorageHelper
import com.mori.downloader.data.downloader.SoundAndHapticHelper
import com.mori.downloader.data.local.HistoryRepository
import com.mori.downloader.data.local.SettingsRepository
import com.mori.downloader.data.model.DownloadStatus
import com.mori.downloader.data.model.DownloadTask
import com.mori.downloader.data.model.LocalSavedFile
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.network.HttpClientProvider
import com.mori.downloader.data.scraper.HeaderBuilder
import com.mori.downloader.data.scraper.LinkResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class DownloadEvent {
    data class ToastMessage(val text: String) : DownloadEvent()
    data class Finished(val task: DownloadTask) : DownloadEvent()
    data class Failed(val task: DownloadTask, val reason: String) : DownloadEvent()
}

class DownloadManager(
    private val context: Context,
    private val http: HttpClientProvider,
    private val linkResolver: LinkResolver,
    private val storageHelper: MediaStorageHelper,
    private val historyRepo: HistoryRepository,
    private val settingsRepo: SettingsRepository,
    private val soundHaptic: SoundAndHapticHelper,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _events = MutableSharedFlow<DownloadEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<DownloadEvent> = _events.asSharedFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var currentLimit = 2
    @Volatile
    private var queueSemaphore = Semaphore(2)

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isOnCellular(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    fun enqueue(
        option: MediaOption,
        title: String,
        platform: String,
        sourceUrl: String,
        thumbnail: String? = null,
    ) {
        scope.launch {
            val settings = settingsRepo.currentSettings()
            if (settings.wifiOnly && !isOnWifi()) {
                _events.tryEmit(DownloadEvent.ToastMessage("Koneksi Wi-Fi diperlukan sesuai pengaturan Anda"))
                return@launch
            }
            if (currentLimit != settings.concurrentLimit) {
                currentLimit = settings.concurrentLimit.coerceIn(1, 5)
                queueSemaphore = Semaphore(currentLimit)
            }

            val ext = FilenameGenerator.inferExtension(option.url, option.type, option.formatHint)
            val generatedName = FilenameGenerator.generateFilename(
                title = title.ifBlank { option.title },
                platform = platform,
                quality = option.quality,
                extension = ext,
                settings = settings,
                settingsRepo = settingsRepo,
            )

            val task = DownloadTask(
                id = UUID.randomUUID().toString(),
                url = option.url,
                fallbackUrl = option.fallbackUrl,
                title = title.ifBlank { option.title }.ifBlank { generatedName },
                platform = platform,
                quality = option.quality,
                fileName = generatedName,
                type = option.type,
                sourceUrl = sourceUrl,
                thumbnail = thumbnail,
                headers = option.headers,
                status = DownloadStatus.QUEUED,
            )

            _tasks.update { listOf(task) + it }
            startForegroundServiceIfNeeded()

            val job = scope.launch {
                runDownloadWithSemaphore(task)
            }
            jobs[task.id] = job
        }
    }

    fun cancel(taskId: String) {
        jobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELLED, errorMessage = "Dibatalkan")
        }
    }

    fun retry(taskId: String) {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val reset = existing.copy(status = DownloadStatus.QUEUED, progress = 0f, errorMessage = null)
        _tasks.update { list -> list.map { if (it.id == taskId) reset else it } }
        startForegroundServiceIfNeeded()
        jobs[taskId] = scope.launch { runDownloadWithSemaphore(reset) }
    }

    fun clearCompleted() {
        _tasks.update { list ->
            list.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.RESOLVING ||
                    it.status == DownloadStatus.DOWNLOADING
            }
        }
    }

    private fun startForegroundServiceIfNeeded() {
        runCatching {
            val intent = Intent(context, DownloadForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private suspend fun runDownloadWithSemaphore(initialTask: DownloadTask) {
        queueSemaphore.withPermit {
            val settings = settingsRepo.currentSettings()
            val maxRetries = if (settings.autoRetry) settings.maxRetries.coerceIn(1, 5) else 1
            var lastError: Throwable? = null

            for (attempt in 1..maxRetries) {
                try {
                    executeSingleDownload(initialTask)
                    return
                } catch (c: CancellationException) {
                    updateTask(initialTask.id) { it.copy(status = DownloadStatus.CANCELLED) }
                    throw c
                } catch (e: Throwable) {
                    lastError = e
                    if (attempt < maxRetries) {
                        updateTask(initialTask.id) {
                            it.copy(status = DownloadStatus.RESOLVING, errorMessage = "Mencoba ulang ($attempt/$maxRetries)…")
                        }
                        delay(1200L * attempt)
                    }
                }
            }

            val reason = lastError?.message ?: "Unduhan gagal"
            updateTask(initialTask.id) {
                it.copy(status = DownloadStatus.FAILED, errorMessage = reason)
            }
            val failedTask = _tasks.value.firstOrNull { it.id == initialTask.id } ?: initialTask
            _events.tryEmit(DownloadEvent.Failed(failedTask, reason))
        }
    }

    private suspend fun executeSingleDownload(task: DownloadTask) {
        var resolvedUrl = task.url
        if (linkResolver.needsAsyncResolving(resolvedUrl)) {
            updateTask(task.id) { it.copy(status = DownloadStatus.RESOLVING) }
            resolvedUrl = linkResolver.resolveDownloadUrl(
                url = resolvedUrl,
                onStatus = { statusText ->
                    updateTask(task.id) { it.copy(errorMessage = statusText) }
                },
                isCancelled = { jobs[task.id]?.isCancelled == true },
            )
        }

        updateTask(task.id) {
            it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null, progress = 0.02f)
        }

        val settings = settingsRepo.currentSettings()
        val tempFile = File(context.cacheDir, "dl_${task.id}.tmp")

        try {
            downloadStreamToFile(task, resolvedUrl, tempFile, settings.headerSpoofing)
        } catch (e: Exception) {
            val fb = task.fallbackUrl
            if (!fb.isNullOrBlank() && fb != resolvedUrl) {
                downloadStreamToFile(task, fb, tempFile, settings.headerSpoofing)
            } else {
                tempFile.delete()
                throw e
            }
        }

        val saved = storageHelper.saveTempFileToStorage(
            tempFile = tempFile,
            desiredFileName = task.fileName,
            platform = task.platform,
            type = task.type,
        )
        tempFile.delete()

        historyRepo.recordSavedFile(
            sourceUrl = task.sourceUrl,
            platform = task.platform,
            title = task.title,
            file = LocalSavedFile(
                uri = saved.uriString,
                path = saved.displayPath,
                type = task.type,
                title = task.fileName,
                thumbnail = task.thumbnail,
                sizeBytes = saved.sizeBytes,
            ),
            thumbnail = task.thumbnail,
        )

        val completed = task.copy(
            status = DownloadStatus.COMPLETED,
            progress = 1f,
            bytesDownloaded = saved.sizeBytes,
            totalBytes = saved.sizeBytes,
            localUri = saved.uriString,
            localPath = saved.displayPath,
            errorMessage = null,
        )
        updateTask(task.id) { completed }
        soundHaptic.playCompletionSound(settings.soundEnabled, settings.soundPack)
        soundHaptic.triggerHaptic(settings.hapticsEnabled)
        _events.tryEmit(DownloadEvent.Finished(completed))
    }

    private suspend fun downloadStreamToFile(
        task: DownloadTask,
        targetUrl: String,
        tempFile: File,
        headerSpoofing: Boolean,
    ) {
        val anti403 = HeaderBuilder.getAnti403Headers(
            mediaUrl = targetUrl,
            platform = task.platform,
            customUserAgent = http.resolveUserAgent(),
            enableSpoofing = headerSpoofing,
        )
        val mergedHeaders = anti403 + task.headers
        val reqBuilder = Request.Builder().url(targetUrl).get()
        mergedHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        http.executeRaw(reqBuilder.build()).use { resp ->
            if (!resp.isSuccessful) {
                error("Server merespons HTTP ${resp.code}")
            }
            val body = resp.body ?: error("Respons server kosong")
            val total = body.contentLength()
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastTickTime = System.currentTimeMillis()
            var lastTickBytes = 0L
            var speed = 0L

            body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    while (true) {
                        if (jobs[task.id]?.isCancelled == true) throw CancellationException()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastTickTime >= 250L) {
                            val elapsedMs = (now - lastTickTime).coerceAtLeast(1L)
                            speed = ((downloaded - lastTickBytes) * 1000L) / elapsedMs
                            lastTickTime = now
                            lastTickBytes = downloaded
                            val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.99f) else 0f
                            updateTask(task.id) {
                                it.copy(
                                    progress = pct,
                                    bytesDownloaded = downloaded,
                                    totalBytes = total,
                                    speedBytesPerSec = speed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }
}
