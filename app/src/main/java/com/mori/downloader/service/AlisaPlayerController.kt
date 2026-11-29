package com.mori.downloader.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.mori.downloader.data.audio.MixerRepository
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.MediaCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QueueEntry(
    val id: String,
    val uriString: String,
    val title: String,
    val artist: String,
    val isVideo: Boolean,
    val mimeType: String,
    val sizeBytes: Long = 0L,
)

data class PlaybackUiState(
    val hasMedia: Boolean = false,
    val isPlaying: Boolean = false,
    val isMuted: Boolean = false,
    val isVideo: Boolean = false,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val currentUri: String = "",
    val currentIndex: Int = 0,
    val queue: List<QueueEntry> = emptyList(),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val shuffleEnabled: Boolean = false,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val showFullPlayer: Boolean = false,
    val playerTabIndex: Int = 0, // 0 = Pemutar, 1 = MixTools FX, 2 = 8D Audio
)

@OptIn(UnstableApi::class)
class AlisaPlayerController(private val context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    val exoPlayerFlow: StateFlow<ExoPlayer?> = PlaybackService.activePlayer

    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var pendingActions = mutableListOf<(Player) -> Unit>()

    init {
        MixerRepository.init(appContext)
        connectController()
        scope.launch {
            PlaybackService.isMutedState.collect { muted ->
                _uiState.update { it.copy(isMuted = muted) }
            }
        }
    }

    private fun ensureServiceAndController(onReady: ((Player) -> Unit)? = null) {
        runCatching {
            val intent = Intent(appContext, PlaybackService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
        }
        val current = PlaybackService.activePlayer.value ?: controller
        if (current != null) {
            onReady?.invoke(current)
            return
        }
        if (onReady != null) pendingActions.add(onReady)
        connectController()
    }

    private fun connectController() {
        runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
            val future = MediaController.Builder(appContext, token).buildAsync()
            future.addListener({
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachPlayerListener(mc)
                    syncState(mc)
                    val queued = pendingActions.toList()
                    pendingActions.clear()
                    val target = PlaybackService.activePlayer.value ?: mc
                    queued.forEach { it(target) }
                }
            }, ContextCompat.getMainExecutor(appContext))
        }
    }

    private var listenerAttachedTo: Player? = null

    private fun attachPlayerListener(player: Player) {
        if (listenerAttachedTo === player) return
        listenerAttachedTo = player
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = syncState(player)
            override fun onPlaybackStateChanged(playbackState: Int) = syncState(player)
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = syncState(player)
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = syncState(player)
            override fun onRepeatModeChanged(repeatMode: Int) = syncState(player)
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = syncState(player)
            override fun onVolumeChanged(volume: Float) {
                val muted = volume <= 0.01f
                PlaybackService.isMutedState.value = muted
                _uiState.update { it.copy(isMuted = muted) }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    _uiState.update { it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height) }
                }
            }
        })
        startProgressLoop()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val p = PlaybackService.activePlayer.value ?: controller
                if (p != null) {
                    attachPlayerListener(p)
                    if (p.isPlaying || _uiState.value.hasMedia) {
                        _uiState.update {
                            it.copy(
                                isPlaying = p.isPlaying,
                                isMuted = p.volume <= 0.01f,
                                positionMs = p.currentPosition.coerceAtLeast(0L),
                                durationMs = p.duration.coerceAtLeast(0L),
                            )
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    private fun syncState(player: Player) {
        val count = player.mediaItemCount
        val curItem = player.currentMediaItem
        val extras = curItem?.mediaMetadata?.extras
        val isVid = extras?.getBoolean(EXTRA_IS_VIDEO, false) == true
        val uri = extras?.getString(EXTRA_URI_STRING).orEmpty()
        val entries = (0 until count).map { idx ->
            val mi = player.getMediaItemAt(idx)
            val ex = mi.mediaMetadata.extras
            QueueEntry(
                id = mi.mediaId,
                uriString = ex?.getString(EXTRA_URI_STRING).orEmpty(),
                title = mi.mediaMetadata.title?.toString() ?: "Media Alisa",
                artist = mi.mediaMetadata.artist?.toString().orEmpty(),
                isVideo = ex?.getBoolean(EXTRA_IS_VIDEO, false) == true,
                mimeType = ex?.getString(EXTRA_MIME).orEmpty(),
                sizeBytes = ex?.getLong(EXTRA_SIZE, 0L) ?: 0L,
            )
        }
        val muted = player.volume <= 0.01f
        PlaybackService.isMutedState.value = muted
        _uiState.update {
            it.copy(
                hasMedia = count > 0,
                isPlaying = player.isPlaying,
                isMuted = muted,
                isVideo = isVid,
                currentTitle = curItem?.mediaMetadata?.title?.toString().orEmpty(),
                currentArtist = curItem?.mediaMetadata?.artist?.toString().orEmpty(),
                currentUri = uri,
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                queue = entries,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
                repeatMode = player.repeatMode,
                shuffleEnabled = player.shuffleModeEnabled,
            )
        }
    }

    fun playMediaItem(
        item: GalleryMediaItem,
        openFullPlayer: Boolean = true,
        initialTab: Int = 0,
        queueContext: List<GalleryMediaItem> = listOf(item),
    ) {
        val items = if (queueContext.isEmpty()) listOf(item) else queueContext
        val startIdx = items.indexOfFirst { it.uriString == item.uriString }.coerceAtLeast(0)
        val mediaItems = items.map { it.toMedia3Item() }

        _uiState.update {
            it.copy(
                showFullPlayer = openFullPlayer,
                playerTabIndex = initialTab,
                hasMedia = true,
                isVideo = item.category == MediaCategory.VIDEO,
                currentTitle = item.name,
                currentArtist = item.artist,
                currentUri = item.uriString,
            )
        }

        ensureServiceAndController { player ->
            player.repeatMode = _uiState.value.repeatMode
            player.setMediaItems(mediaItems, startIdx, 0L)
            player.prepare()
            player.play()
            syncState(player)
        }
    }

    fun playUrlStream(
        url: String,
        title: String,
        artist: String = "",
        isVideo: Boolean,
        headers: Map<String, String> = emptyMap(),
        openFullPlayer: Boolean = true,
    ) {
        val entry = GalleryMediaItem(
            id = url,
            uriString = url,
            name = title,
            displayPath = url,
            category = if (isVideo) MediaCategory.VIDEO else MediaCategory.AUDIO,
            sizeBytes = 0L,
            dateModifiedMillis = System.currentTimeMillis(),
            artist = artist,
            mimeType = if (isVideo) "video/mp4" else "audio/mpeg",
        )
        val mediaItem = entry.toMedia3Item(headers)

        _uiState.update {
            it.copy(
                showFullPlayer = openFullPlayer,
                playerTabIndex = 0,
                hasMedia = true,
                isVideo = isVideo,
                currentTitle = title,
                currentArtist = artist,
                currentUri = url,
            )
        }

        ensureServiceAndController { player ->
            player.repeatMode = _uiState.value.repeatMode
            player.setMediaItems(listOf(mediaItem), 0, 0L)
            player.prepare()
            player.play()
            syncState(player)
        }
    }

    fun toggleMute() {
        val mc = controller
        if (mc != null) {
            mc.sendCustomCommand(SessionCommand(PlaybackService.ACTION_TOGGLE_MUTE, Bundle.EMPTY), Bundle.EMPTY)
        }
        val p = PlaybackService.activePlayer.value ?: mc ?: return
        val nextMuted = p.volume > 0.01f
        p.volume = if (nextMuted) 0f else 1f
        PlaybackService.isMutedState.value = nextMuted
        _uiState.update { it.copy(isMuted = nextMuted) }
    }

    fun openPlayerFromNotification() {
        ensureServiceAndController { player ->
            syncState(player)
            if (player.mediaItemCount > 0 || _uiState.value.hasMedia) {
                _uiState.update { it.copy(showFullPlayer = true) }
            }
        }
        if (_uiState.value.hasMedia) {
            _uiState.update { it.copy(showFullPlayer = true) }
        }
    }

    fun playNext(item: GalleryMediaItem) {
        ensureServiceAndController { player ->
            val mi = item.toMedia3Item()
            if (player.mediaItemCount == 0) {
                player.setMediaItem(mi)
                player.prepare()
                player.play()
            } else {
                val insertIdx = (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
                player.addMediaItem(insertIdx, mi)
            }
            syncState(player)
        }
    }

    fun addToQueue(item: GalleryMediaItem) {
        ensureServiceAndController { player ->
            val mi = item.toMedia3Item()
            player.addMediaItem(mi)
            if (player.mediaItemCount == 1) {
                player.prepare()
            }
            syncState(player)
        }
    }

    fun togglePlayPause() {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        if (p.isPlaying) p.pause() else {
            if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
                p.prepare()
            }
            p.play()
        }
        syncState(p)
    }

    fun pause() {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        p.pause()
        syncState(p)
    }

    fun seekTo(ms: Long) {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        p.seekTo(ms.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = ms.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        if (p.hasNextMediaItem()) {
            p.seekToNextMediaItem()
        } else if (p.mediaItemCount > 0) {
            p.seekTo(0, 0L)
        }
        p.play()
        syncState(p)
    }

    fun skipPrevious() {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        if (p.currentPosition > 3500L) {
            p.seekTo(0L)
        } else if (p.hasPreviousMediaItem()) {
            p.seekToPreviousMediaItem()
        }
        syncState(p)
    }

    fun jumpToQueueIndex(index: Int) {
        val p = PlaybackService.activePlayer.value ?: controller ?: return
        if (index in 0 until p.mediaItemCount) {
            p.seekTo(index, 0L)
            p.play()
            syncState(p)
        }
    }

    fun toggleRepeatMode() {
        val p = PlaybackService.activePlayer.value ?: controller
        val next = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        p?.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun toggleShuffle() {
        val p = PlaybackService.activePlayer.value ?: controller
        val next = !_uiState.value.shuffleEnabled
        p?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun openFullPlayer(tabIndex: Int = 0) {
        _uiState.update { it.copy(showFullPlayer = true, playerTabIndex = tabIndex) }
    }

    fun selectPlayerTab(tabIndex: Int) {
        _uiState.update { it.copy(playerTabIndex = tabIndex) }
    }

    fun closeFullPlayer() {
        // Tetap berjalan di latar belakang + notifikasi musik
        _uiState.update { it.copy(showFullPlayer = false) }
    }

    fun stopAndClear() {
        val p = PlaybackService.activePlayer.value ?: controller
        p?.stop()
        p?.clearMediaItems()
        _uiState.value = PlaybackUiState()
    }

    fun setSleepTimer(minutes: Int, endOfTrack: Boolean = false) {
        MixerRepository.mixToolsFx.value = MixerRepository.mixToolsFx.value.copy(
            sleepTimerMinutes = if (endOfTrack) 0 else minutes.coerceAtLeast(0),
            sleepRemainingSec = if (endOfTrack) 0 else minutes.coerceAtLeast(0) * 60,
            sleepEndOfTrack = endOfTrack,
        )
    }

    fun cancelSleepTimer() {
        MixerRepository.sleepVolumeMultiplier.value = 1f
        MixerRepository.mixToolsFx.value = MixerRepository.mixToolsFx.value.copy(
            sleepTimerMinutes = 0,
            sleepRemainingSec = 0,
            sleepEndOfTrack = false,
        )
    }

    private fun GalleryMediaItem.toMedia3Item(headers: Map<String, String> = emptyMap()): MediaItem {
        val headersBundle = Bundle().apply {
            headers.forEach { (k, v) -> putString(k, v) }
        }
        val extras = Bundle().apply {
            putBoolean(EXTRA_IS_VIDEO, category == MediaCategory.VIDEO)
            putString(EXTRA_URI_STRING, uriString)
            putString(EXTRA_MIME, mimeType)
            putLong(EXTRA_SIZE, sizeBytes)
            putBundle(PlaybackService.EXTRA_HEADERS_BUNDLE, headersBundle)
        }
        val meta = MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(artist.ifBlank { sourceTag })
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(uriString)
            .setUri(Uri.parse(uriString))
            .setMediaMetadata(meta)
            .build()
    }

    companion object {
        private const val EXTRA_IS_VIDEO = "alisa_is_video"
        private const val EXTRA_URI_STRING = "alisa_uri"
        private const val EXTRA_MIME = "alisa_mime"
        private const val EXTRA_SIZE = "alisa_size"
    }
}
