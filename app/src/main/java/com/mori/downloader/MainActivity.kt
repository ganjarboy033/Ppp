package com.mori.downloader

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.scraper.ShareTextParser
import com.mori.downloader.service.PlaybackService
import com.mori.downloader.service.PlaybackUiState
import com.mori.downloader.ui.MoriAppRoot
import com.mori.downloader.ui.theme.AlisaTheme

class MainActivity : AppCompatActivity() {

    private var sharedUrlState by mutableStateOf<String?>(null)
    private var openPlayerSignal by mutableIntStateOf(0)
    private var inPipModeState by mutableStateOf(false)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val container = (application as MoriApplication).container
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> container.playerController.togglePlayPause()
                ACTION_PIP_NEXT -> container.playerController.skipNext()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedUrl(intent)?.let { sharedUrlState = it }
        if (intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerSignal++
        }

        addOnPictureInPictureModeChangedListener(Consumer { info ->
            inPipModeState = info.isInPictureInPictureMode
        })

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val container = (application as MoriApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val playbackState by container.playerController.uiState.collectAsStateWithLifecycle()
            val exoPlayer by container.playerController.exoPlayerFlow.collectAsStateWithLifecycle()

            LaunchedEffect(playbackState.hasMedia, playbackState.isPlaying, playbackState.videoWidth, playbackState.videoHeight) {
                updatePipParams(playbackState)
            }

            if (inPipModeState) {
                AlisaTheme(settings = settings) {
                    AlisaPipScreen(
                        playbackState = playbackState,
                        exoPlayer = exoPlayer,
                    )
                }
            } else {
                MoriAppRoot(
                    activity = this,
                    incomingSharedUrl = sharedUrlState,
                    onConsumeSharedUrl = { sharedUrlState = null },
                    openPlayerSignal = openPlayerSignal,
                    onEnterPip = { enterPipIfPossible(playbackState) },
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUrl(intent)?.let { sharedUrlState = it }
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) {
            openPlayerSignal++
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            val playback = (application as MoriApplication).container.playerController.uiState.value
            if (playback.hasMedia && playback.isPlaying) {
                enterPipIfPossible(playback)
            }
        }
    }

    private fun enterPipIfPossible(state: PlaybackUiState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && state.hasMedia) {
            runCatching {
                enterPictureInPictureMode(buildPipParams(state))
            }
        }
    }

    private fun updatePipParams(state: PlaybackUiState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                setPictureInPictureParams(buildPipParams(state))
            }
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(state: PlaybackUiState): PictureInPictureParams {
        val ratio = if (state.isVideo && state.videoWidth > 0 && state.videoHeight > 0) {
            val w = state.videoWidth
            val h = state.videoHeight
            val minRatio = 0.45f
            val maxRatio = 2.2f
            val r = (w.toFloat() / h.toFloat()).coerceIn(minRatio, maxRatio)
            Rational((r * 100).toInt(), 100)
        } else {
            Rational(16, 9)
        }

        val toggleIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val nextIntent = PendingIntent.getBroadcast(
            this,
            102,
            Intent(ACTION_PIP_NEXT).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            ),
            if (state.isPlaying) "Jeda" else "Putar",
            if (state.isPlaying) "Jeda" else "Putar",
            toggleIntent,
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "Berikutnya",
            "Berikutnya",
            nextIntent,
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(playPauseAction, nextAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(state.hasMedia && state.isPlaying)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val raw = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            return ShareTextParser.firstHttpUrl(raw).ifBlank { raw.trim() }
        }
        return null
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.kruzenlab.alisa.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.kruzenlab.alisa.PIP_NEXT"
    }
}

@Composable
private fun AlisaPipScreen(
    playbackState: PlaybackUiState,
    exoPlayer: androidx.media3.exoplayer.ExoPlayer?,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        if (playbackState.isVideo && exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = "Alisa PiP",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = playbackState.currentTitle.ifBlank { "Alisa Audio" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
