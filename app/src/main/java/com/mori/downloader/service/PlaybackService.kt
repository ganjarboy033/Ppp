package com.mori.downloader.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mori.downloader.MainActivity
import com.mori.downloader.R
import com.mori.downloader.data.audio.MixerProcessor
import com.mori.downloader.data.audio.MixerRepository
import com.mori.downloader.data.audio.PathLib
import com.mori.downloader.data.network.HttpClientProvider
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

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.notif_channel_playback)
                .build()
        )

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(HttpClientProvider.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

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
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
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
        isMutedState.value = player.volume <= 0.01f

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ACTION_TOGGLE_MUTE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_TOGGLE_MUTE) {
                    val muted = player.volume > 0.01f
                    player.volume = if (muted) 0f else 1f
                    isMutedState.value = muted
                    session.setCustomLayout(listOf(buildMuteButton(muted)))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .setCustomLayout(listOf(buildMuteButton(isMutedState.value)))
            .build()

        fun applyItemHttpHeaders(item: MediaItem?) {
            val headerBundle = item?.mediaMetadata?.extras?.getBundle(EXTRA_HEADERS_BUNDLE)
            val map = mutableMapOf<String, String>("User-Agent" to HttpClientProvider.DEFAULT_USER_AGENT)
            if (headerBundle != null) {
                for (key in headerBundle.keySet()) {
                    val v = headerBundle.getString(key)
                    if (!v.isNullOrBlank()) map[key] = v
                }
            }
            httpDataSourceFactory.setDefaultRequestProperties(map)
        }

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyItemHttpHeaders(mediaItem)
                val fx = MixerRepository.mixToolsFx.value
                if (fx.sleepEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    MixerRepository.mixToolsFx.value = fx.copy(sleepEndOfTrack = false, sleepTimerMinutes = 0, sleepRemainingSec = 0)
                }
            }

            override fun onVolumeChanged(volume: Float) {
                val muted = volume <= 0.01f
                if (isMutedState.value != muted) {
                    isMutedState.value = muted
                    session?.setCustomLayout(listOf(buildMuteButton(muted)))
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

    @Suppress("DEPRECATION")
    private fun buildMuteButton(isMuted: Boolean): CommandButton {
        val iconRes = if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up
        val label = if (isMuted) "Bunyikan" else "Bisukan"
        return CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_MUTE, Bundle.EMPTY))
            .setIconResId(iconRes)
            .setDisplayName(label)
            .setEnabled(true)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * Saat aplikasi Alisa ditutup/geser dari Recent Apps, musik & video tetap diputar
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
        const val CHANNEL_ID = "alisa_playback_channel"
        const val ACTION_TOGGLE_MUTE = "com.kruzenlab.alisa.ACTION_TOGGLE_MUTE"
        const val EXTRA_OPEN_PLAYER = "com.kruzenlab.alisa.EXTRA_OPEN_PLAYER"
        const val EXTRA_HEADERS_BUNDLE = "alisa_headers_bundle"

        val activePlayer = MutableStateFlow<ExoPlayer?>(null)
        val isMutedState = MutableStateFlow(false)
    }
}
