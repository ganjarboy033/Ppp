package com.mori.downloader.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mori.downloader.BuildConfig
import com.mori.downloader.data.audio.MixerRepository
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.service.AlisaPlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Modal pemutar media penuh untuk Foto & PDF (non-background), atau pemutar persisten Audio & Video
 * yang terhubung langsung ke PlaybackService (tetap berjalan saat keluar / swipe Recent Apps + Auto-PiP).
 */
@Composable
fun StaticMediaViewerModal(
    item: GalleryMediaItem,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("viewer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup pratinjau")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatBytes(item.sizeBytes)} • ${formatDateShort(item.dateModifiedMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (onToggleFavorite != null) {
                        IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("viewer_fav_button")) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorit",
                            )
                        }
                    }
                    IconButton(
                        onClick = { shareMediaItem(context, item) },
                        modifier = Modifier.testTag("viewer_share_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Bagikan media")
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.testTag("viewer_delete_button")) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus berkas")
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    when (item.category) {
                        MediaCategory.IMAGE -> ZoomableImageContent(item.uriString, item.name)
                        MediaCategory.PDF -> PdfPagesContent(item.uriString)
                        else -> Text("Pratinjau tidak tersedia untuk jenis berkas ini.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Berkas") },
            text = { Text("Hapus permanen \"${item.name}\" dari perangkat Anda?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
fun PersistentPlaybackModal(
    controller: AlisaPlayerController,
    onEnterPip: () -> Unit,
    onDismissToBackground: () -> Unit,
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val exoPlayer by controller.exoPlayerFlow.collectAsStateWithLifecycle()
    val fx by MixerRepository.mixToolsFx.collectAsStateWithLifecycle()
    val mixer by MixerRepository.settings.collectAsStateWithLifecycle()

    if (!state.showFullPlayer || !state.hasMedia) return

    Dialog(
        onDismissRequest = onDismissToBackground,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismissToBackground, modifier = Modifier.testTag("player_minimize_bg_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Putar di Latar Belakang")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.currentTitle.ifBlank { "Pemutar Alisa" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildList {
                                if (state.currentArtist.isNotBlank()) add(state.currentArtist)
                                if (fx.speedPercent != 100) add("Speed ${fx.speedPercent}%")
                                if (fx.reverbEnabled) add("Reverb")
                                if (mixer.enabled) add("8D Aktif")
                            }.joinToString(" • ").ifBlank { "Pemutar Persisten Latar Belakang" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { controller.toggleMute() },
                        modifier = Modifier.testTag("player_mute_btn"),
                    ) {
                        Icon(
                            imageVector = if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (state.isMuted) "Bunyikan suara" else "Bisukan suara",
                            tint = if (state.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier.testTag("player_pip_btn"),
                    ) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Masuk Mode PiP")
                    }
                }

                TabRow(selectedTabIndex = state.playerTabIndex) {
                    Tab(
                        selected = state.playerTabIndex == 0,
                        onClick = { controller.selectPlayerTab(0) },
                        text = { Text("Pemutar") },
                    )
                    Tab(
                        selected = state.playerTabIndex == 1,
                        onClick = { controller.selectPlayerTab(1) },
                        text = { Text("MixTools FX") },
                    )
                    Tab(
                        selected = state.playerTabIndex == 2,
                        onClick = { controller.selectPlayerTab(2) },
                        text = { Text("Audio 8D") },
                    )
                    Tab(
                        selected = state.playerTabIndex == 3,
                        onClick = { controller.selectPlayerTab(3) },
                        text = { Text("Antrean (${state.queue.size})") },
                    )
                }

                when (state.playerTabIndex) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Video surface OR Audio cover card
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        MaterialTheme.shapes.large,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isVideo && exoPlayer != null) {
                                    AndroidView(
                                        factory = { ctx ->
                                            PlayerView(ctx).apply {
                                                useController = true
                                                player = exoPlayer
                                            }
                                        },
                                        update = { view ->
                                            if (view.player !== exoPlayer) {
                                                view.player = exoPlayer
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(24.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(128.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (mixer.enabled) Icons.Default.Headphones else Icons.Default.AudioFile,
                                                    contentDescription = "Ikon Audio",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(56.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(16.dp))
                                        Text(
                                            text = state.currentTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Tetap berjalan meski aplikasi ditutup dari Recent Apps",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            // Seekbar + Transport controls
                            val dur = state.durationMs.coerceAtLeast(1L)
                            val pos = state.positionMs.coerceIn(0L, dur)
                            Slider(
                                value = pos.toFloat() / dur.toFloat(),
                                onValueChange = { ratio -> controller.seekTo((ratio * dur).toLong()) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(formatDurationMs(pos), style = MaterialTheme.typography.labelSmall)
                                Text(formatDurationMs(state.durationMs), style = MaterialTheme.typography.labelSmall)
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { controller.toggleShuffle() }) {
                                    Icon(
                                        Icons.Default.Shuffle,
                                        contentDescription = "Acak",
                                        tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { controller.skipPrevious() }) {
                                    Icon(Icons.Default.SkipPrevious, contentDescription = "Sebelumnya", modifier = Modifier.size(32.dp))
                                }
                                FilledIconButton(
                                    onClick = { controller.togglePlayPause() },
                                    modifier = Modifier.size(62.dp).testTag("player_play_pause_btn"),
                                ) {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                                IconButton(onClick = { controller.skipNext() }) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya", modifier = Modifier.size(32.dp))
                                }
                                IconButton(onClick = { controller.toggleRepeatMode() }) {
                                    Icon(
                                        imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                        contentDescription = "Mode Ulang",
                                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onDismissToBackground,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Putar di Latar Belakang")
                                }
                                OutlinedButton(
                                    onClick = onEnterPip,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Jendela PiP")
                                }
                            }
                        }
                    }

                    1 -> MixToolsFxSheet(
                        onSetSleepTimer = { m, eot -> controller.setSleepTimer(m, eot) },
                        onCancelSleepTimer = { controller.cancelSleepTimer() },
                        modifier = Modifier.weight(1f),
                    )

                    2 -> EightDAudioSheet(modifier = Modifier.weight(1f))

                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(state.queue) { idx, entry ->
                                val isCurrent = idx == state.currentIndex
                                Surface(
                                    onClick = { controller.jumpToQueueIndex(idx) },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${idx + 1}.", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = if (entry.isVideo) "Video" else "Audio",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun shareMediaItem(context: android.content.Context, item: GalleryMediaItem) {
    runCatching {
        val parsed = Uri.parse(item.uriString)
        val shareUri = if (parsed.scheme == "file") {
            FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                File(parsed.path!!),
            )
        } else parsed
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Bagikan ${item.name}"))
    }
}

@Composable
private fun ZoomableImageContent(uriString: String, name: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    AsyncImage(
        model = Uri.parse(uriString),
        contentDescription = name,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 4f)
                    if (scale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            }
    )
}

@Composable
private fun PdfPagesContent(uriString: String) {
    val context = LocalContext.current
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uriString) {
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val pfd: ParcelFileDescriptor = if (uri.scheme == "file") {
                    ParcelFileDescriptor.open(File(uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    context.contentResolver.openFileDescriptor(uri, "r") ?: error("Tidak dapat membuka PDF")
                }
                val rendered = mutableListOf<Bitmap>()
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(30)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { p ->
                                val bmp = Bitmap.createBitmap(
                                    p.width.coerceIn(480, 1200),
                                    (p.height * (p.width.coerceIn(480, 1200).toFloat() / p.width)).toInt(),
                                    Bitmap.Config.ARGB_8888,
                                )
                                bmp.eraseColor(Color.WHITE)
                                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                rendered += bmp
                            }
                        }
                    }
                }
                pages = rendered
            }.onFailure {
                errorMsg = it.message ?: "Gagal memuat PDF"
            }
        }
    }

    if (errorMsg != null) {
        Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
    } else if (pages.isEmpty()) {
        Text("Memuat halaman PDF…", style = MaterialTheme.typography.bodyMedium)
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(pages) { index, bmp ->
                Surface(shape = MaterialTheme.shapes.small, shadowElevation = 2.dp) {
                    Column {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Halaman PDF ${index + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat()),
                        )
                        Text(
                            text = "Halaman ${index + 1} dari ${pages.size}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
