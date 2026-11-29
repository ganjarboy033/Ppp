package com.mori.downloader.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.mori.downloader.MainActivity
import com.mori.downloader.data.audio.MixerProcessor
import com.mori.downloader.data.audio.MixerRepository
import com.mori.downloader.data.audio.PathLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.pow

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private lateinit var mixer: MixerProcessor
    private var sleepJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        MixerRepository.init(this)
        mixer = MixerProcessor(applicationContext)

        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val base = DefaultAudioSink.DefaultAudioProcessorChain()
                val chain = object : DefaultAudioSink.AudioProcessorChain {
                    override fun getAudioProcessors(): Array<AudioProcessor> = base.audioProcessors + mixer
                    override fun applyPlaybackParameters(p: PlaybackParameters) = base.applyPlaybackParameters(p)
                    override fun applySkipSilenceEnabled(enabled: Boolean) = base.applySkipSilenceEnabled(enabled)
                    override fun getMediaDuration(playoutDuration: Long) = base.getMediaDuration(playoutDuration)
                    override fun getSkippedOutputFrameCount() = base.skippedOutputFrameCount
                }
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setAudioProcessorChain(chain)
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        activePlayer.value = player

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val fx = MixerRepository.mixToolsFx.value
                if (fx.sleepEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    MixerRepository.mixToolsFx.value = fx.copy(sleepEndOfTrack = false, sleepTimerMinutes = 0, sleepRemainingSec = 0)
                }
            }
        })

        // Sync MixerSettings to AudioProcessor
        scope.launch {
            MixerRepository.settings.collect { s ->
                mixer.settings = s
            }
        }

        // Resolve path changes cleanly
        scope.launch {
            MixerRepository.settings
                .map { listOf(it.pathId, it.customRaw, it.smoothLevel, it.lissajousFreqX, it.lissajousFreqZ, it.lissajousPhase) }
                .distinctUntilChanged()
                .collect {
                    val s = MixerRepository.settings.value
                    mixer.path = PathLib.resolve(
                        s.pathId,
                        s.customRaw,
                        s.smoothLevel,
                        s.lissajousFreqX,
                        s.lissajousFreqZ,
                        s.lissajousPhase,
                    )
                }
        }

        // Tempo & Pitch (MixTools Speed FX 60%-140% + 8D pitch)
        scope.launch {
            MixerRepository.settings
                .map { Triple(it.tempo, it.pitchSemitones, it.keepPitch) }
                .distinctUntilChanged()
                .collect { (tempo, semis, keep) ->
                    val ratio = 2.0.pow(semis / 12.0).toFloat()
                    val pitch = if (keep) ratio else (ratio * tempo).coerceIn(0.4f, 2.2f)
                    player.playbackParameters = PlaybackParameters(tempo.coerceIn(0.5f, 2.0f), pitch)
                }
        }

        // Sleep volume & ReplayGain scaling
        scope.launch {
            MixerRepository.sleepVolumeMultiplier.collect { vol ->
                mixer.externalVolumeScale = vol
            }
        }

        // Sleep timer countdown handler
        scope.launch {
            MixerRepository.mixToolsFx
                .map { it.sleepTimerMinutes to it.sleepEndOfTrack }
                .distinctUntilChanged()
                .collect { (mins, endOfTrack) ->
                    sleepJob?.cancel()
                    MixerRepository.sleepVolumeMultiplier.value = 1f
                    if (mins > 0 && !endOfTrack) {
                        sleepJob = launch {
                            var remaining = mins * 60
                            while (remaining > 0) {
                                MixerRepository.mixToolsFx.value = MixerRepository.mixToolsFx.value.copy(sleepRemainingSec = remaining)
                                val vol = if (remaining <= 6) (remaining / 6f).coerceIn(0.08f, 1f) else 1f
                                MixerRepository.sleepVolumeMultiplier.value = vol
                                delay(1000L)
                                remaining--
                            }
                            player.pause()
                            MixerRepository.sleepVolumeMultiplier.value = 1f
                            MixerRepository.mixToolsFx.value = MixerRepository.mixToolsFx.value.copy(
                                sleepTimerMinutes = 0,
                                sleepRemainingSec = 0,
                            )
                        }
                    }
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * Penting: Saat aplikasi Alisa ditutup/geser dari Recent Apps, musik & video tetap diputar
     * selama masih aktif (playWhenReady == true & ada media di antrean).
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        sleepJob?.cancel()
        scope.cancel()
        activePlayer.value = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        val activePlayer = MutableStateFlow<ExoPlayer?>(null)
    }
}
