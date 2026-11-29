package com.mori.downloader.ui.screens.home

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mori.downloader.R
import com.mori.downloader.data.model.SupportedPlatform
import com.mori.downloader.data.network.HttpClientProvider
import com.mori.downloader.ui.components.MoriCard
import com.mori.downloader.ui.components.formatBytes
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onShowToast: (String) -> Unit,
    onToggleFloatingQuickSave: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val livePreviewEnabled by viewModel.livePreviewEnabled.collectAsStateWithLifecycle()
    val preferredServerSetting by viewModel.preferredServerSetting.collectAsStateWithLifecycle()
    val askServerFirst by viewModel.askServerFirst.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val loaderPhrases = remember {
        listOf(
            "Menganalisis tautan…",
            "Menghubungi server pilihan…",
            "Memeriksa aliran asli yang tersedia…",
            "Memverifikasi tautan unduhan aktif…",
            "Hampir selesai…",
        )
    }
    var phraseIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiState.isAnalyzing) {
        while (uiState.isAnalyzing) {
            delay(1300)
            phraseIdx = (phraseIdx + 1) % loaderPhrases.size
        }
    }

    val activeServerLabel = when (uiState.activeServerOverride ?: preferredServerSetting) {
        "1" -> "Server 1"
        "2" -> "Server 2"
        "3" -> "Server Aixi"
        "4" -> "Server Scrapr"
        "ytmp3mobi" -> "ytmp3.mobi"
        "ytmp3gg" -> "ytmp3.gg"
        else -> "Tanya Dulu"
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header Merek Alisa
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_alisa_brand),
                    contentDescription = "Logo Alisa",
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alisa",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Unduh media Ori & audio 8D dengan cepat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onToggleFloatingQuickSave,
                    modifier = Modifier.testTag("home_quicksave_btn"),
                ) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = "Buka Quick Save Melayang",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Kartu Input, Switch Tanya Server Dulu & Ganti Server
            MoriCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (uiState.isBatchMode) "Tautan Massal" else "Tautan Media",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = uiState.activeServerOverride != null || !askServerFirst,
                            onClick = { viewModel.openQuickServerSwitcher() },
                            label = { Text(activeServerLabel, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.SwapHoriz,
                                    contentDescription = "Ganti Server",
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            modifier = Modifier.testTag("switch_server_chip"),
                        )
                        FilterChip(
                            selected = uiState.isBatchMode,
                            onClick = { viewModel.toggleBatchMode() },
                            label = { Text("Massal") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.FormatListBulleted,
                                    contentDescription = "Mode Massal",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.testTag("batch_mode_chip"),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Switch Mori: Tanya Server & Situs Dulu sebelum mengekstrak
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Tanya Server & Situs Dulu",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (askServerFirst) "Selalu pilih situs server saat analisis" else "Langsung ekstrak via $activeServerLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = askServerFirst,
                            onCheckedChange = { viewModel.setAskServerFirst(it) },
                            modifier = Modifier.testTag("ask_server_first_switch"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = { viewModel.onUrlInputChange(it) },
                    placeholder = {
                        Text(
                            if (uiState.isBatchMode) "Tempel banyak tautan (satu per baris)…"
                            else "Tempel tautan TikTok, Instagram, YouTube, SoundCloud, X…"
                        )
                    },
                    minLines = if (uiState.isBatchMode) 4 else 1,
                    maxLines = if (uiState.isBatchMode) 8 else 3,
                    singleLine = !uiState.isBatchMode,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_input_field"),
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text
                            viewModel.onPasteText(clip, fromAutoLaunch = false)
                        },
                        modifier = Modifier.weight(1f).testTag("paste_button"),
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tempel")
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearInput() },
                        modifier = Modifier.weight(1f).testTag("clear_button"),
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bersihkan")
                    }
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { viewModel.analyzeCurrentInput() },
                    enabled = !uiState.isAnalyzing && !uiState.isExportingPdf,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("analyze_button"),
                ) {
                    if (uiState.isAnalyzing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(loaderPhrases[phraseIdx])
                    } else {
                        Text(
                            text = if (uiState.isBatchMode) "Analisis Massal" else "Analisis Tautan",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (!uiState.analyzeError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = uiState.analyzeError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Banner Ekspor PDF
            AnimatedVisibility(visible = uiState.isExportingPdf) {
                MoriCard(modifier = Modifier.fillMaxWidth()) {
                    Text(uiState.pdfProgressText.ifBlank { "Mengekspor ke PDF…" }, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // Kartu Hasil Analisis + Pratinjau Video Autoplay Bersuara & Sesuai Rasio Asli
            uiState.scrapeResult?.let { res ->
                MoriCard(modifier = Modifier.fillMaxWidth().testTag("analysis_result_card")) {
                    val primaryStream = res.options.firstOrNull {
                        it.url.startsWith("http") && it.type == "VIDEO" && !it.isAudio
                    } ?: res.options.firstOrNull {
                        it.url.startsWith("http") && (it.isAudio || it.type == "MP3")
                    }
                    val isStreamPreview = livePreviewEnabled && primaryStream != null && res.carouselImages.isEmpty()

                    if (isStreamPreview && primaryStream != null) {
                        InlineLiveStreamPreview(
                            streamUrl = primaryStream.url,
                            streamHeaders = primaryStream.headers,
                            isAudio = primaryStream.isAudio || primaryStream.type == "MP3",
                            title = res.title,
                            onOpenFullPlayer = { viewModel.playLiveResultInFullPlayer(res) },
                        )
                        Spacer(Modifier.height(12.dp))
                    } else {
                        val previewUrls = res.carouselImages.ifEmpty { listOfNotNull(res.thumbnail) }
                        if (previewUrls.isNotEmpty()) {
                            val pagerState = rememberPagerState(pageCount = { previewUrls.size })
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 10f)
                                    .clip(MaterialTheme.shapes.small),
                            ) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    AsyncImage(
                                        model = previewUrls[page],
                                        contentDescription = "Pratinjau media ${page + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                if (previewUrls.size > 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp),
                                    ) {
                                        Text(
                                            text = "${pagerState.currentPage + 1} / ${previewUrls.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = res.platform,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Surface(
                                onClick = { viewModel.openQuickServerSwitcher() },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                val srvName = when (res.serverUsed) {
                                    "4" -> "Server Scrapr"
                                    "3" -> "Server Aixi"
                                    "2" -> "Server 2"
                                    "ytmp3mobi" -> "ytmp3.mobi"
                                    "ytmp3gg" -> "ytmp3.gg"
                                    else -> "Server 1"
                                }
                                val providerShort = res.sourceProvider.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                Text(
                                    text = "$srvName$providerShort • Ganti",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (res.caption.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(res.caption))
                                    onShowToast("Teks keterangan disalin ke papan klip")
                                },
                                modifier = Modifier.testTag("copy_caption_button"),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Salin Teks")
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = res.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (res.author.isNotBlank()) {
                        Text(
                            text = "@${res.author.trimStart('@')}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (primaryStream != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.playLiveResultInFullPlayer(res) },
                            modifier = Modifier.fillMaxWidth().testTag("open_full_player_live_btn"),
                        ) {
                            Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka di Pemutar Penuh (Notifikasi Musik + 8D/FX)")
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Unduh Semua Foto + Ekspor PDF
                    val photoCount = res.options.count { it.type == "IMAGE" }
                    if (photoCount > 1 || res.carouselImages.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { viewModel.downloadAllPhotos() },
                                modifier = Modifier.weight(1f).testTag("download_all_photos_btn"),
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Semua Foto ($photoCount)")
                            }
                            OutlinedButton(
                                onClick = { viewModel.exportCarouselAsPdf() },
                                modifier = Modifier.weight(1f).testTag("export_carousel_pdf_btn"),
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan PDF")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    // Pilihan Kualitas Unduhan Terverifikasi (Hanya aliran nyata yang tersedia!)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        res.options.forEachIndexed { idx, opt ->
                            val sizeLabel = opt.fileSizeHint?.takeIf { it > 0 }?.let { " • ${formatBytes(it)}" }.orEmpty()
                            Surface(
                                onClick = { viewModel.downloadOption(opt) },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_option_$idx"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = when {
                                            opt.isAudio || opt.type == "MP3" -> Icons.Default.AudioFile
                                            opt.type == "IMAGE" -> Icons.Default.Image
                                            else -> Icons.Default.VideoFile
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.title.ifBlank { opt.quality },
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${opt.type} • ${opt.quality}$sizeLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = "Unduh opsi ini",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Platform yang Didukung
            MoriCard(modifier = Modifier.fillMaxWidth()) {
                Text("Platform yang Didukung (17+)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SupportedPlatform.entries.forEach { plat ->
                        Surface(
                            onClick = { onShowToast("Tempel tautan ${plat.displayName} di atas untuk menganalisis") },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text(
                                text = plat.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(72.dp))
        }
    }

    // Dialog Mori: Pilih Server & Situs Spesifik Platform
    uiState.serverPromptPlatform?.let { plat ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissServerPrompt() },
            title = { Text("Pilih Server & Situs ${plat.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Setiap server memakai situs ekstraktor berbeda. Pilih situs untuk menganalisis tautan ${plat.displayName} ini:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = { viewModel.selectServerAndAnalyze("4") },
                        modifier = Modifier.fillMaxWidth().testTag("server_choice_4"),
                    ) {
                        Text("Server 4 — ${plat.server4Label}")
                    }
                    OutlinedButton(
                        onClick = { viewModel.selectServerAndAnalyze("3") },
                        modifier = Modifier.fillMaxWidth().testTag("server_choice_3"),
                    ) {
                        Text("Server 3 — ${plat.server3Label}")
                    }
                    OutlinedButton(
                        onClick = { viewModel.selectServerAndAnalyze("1") },
                        modifier = Modifier.fillMaxWidth().testTag("server_choice_1"),
                    ) {
                        Text("Server 1 — ${plat.server1Label}")
                    }
                    OutlinedButton(
                        onClick = { viewModel.selectServerAndAnalyze("2") },
                        modifier = Modifier.fillMaxWidth().testTag("server_choice_2"),
                    ) {
                        Text("Server 2 — ${plat.server2Label}")
                    }
                    if (plat == SupportedPlatform.YOUTUBE) {
                        OutlinedButton(
                            onClick = { viewModel.selectServerAndAnalyze("ytmp3mobi") },
                            modifier = Modifier.fillMaxWidth().testTag("server_choice_ytmp3mobi"),
                        ) {
                            Text("ytmp3.mobi — Video MP4 + Audio MP3")
                        }
                        OutlinedButton(
                            onClick = { viewModel.selectServerAndAnalyze("ytmp3gg") },
                            modifier = Modifier.fillMaxWidth().testTag("server_choice_ytmp3gg"),
                        ) {
                            Text("ytmp3.gg — Video MP4 + Audio MP3")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissServerPrompt() }) { Text("Batal") }
            },
        )
    }

    // Dialog Ganti Server Cepat
    if (uiState.showQuickServerSwitcher) {
        val isYouTubeActive = uiState.scrapeResult?.platform == "YouTube" ||
            uiState.urlInput.contains("youtube.com", ignoreCase = true) ||
            uiState.urlInput.contains("youtu.be", ignoreCase = true)
        val quickServerItems = buildList {
            add("ask" to "Tanya Setiap Kali (Mode Mori)")
            add("4" to "Server 4 (Scrapr — coflyn/scrapr)")
            add("3" to "Server 3 (Aixi — AIXI-DOWNLOADER)")
            add("1" to "Server 1 (Utama / Ori)")
            add("2" to "Server 2 (Cadangan / Mirror)")
            if (isYouTubeActive) {
                add("ytmp3mobi" to "ytmp3.mobi (Video MP4 + Audio MP3)")
                add("ytmp3gg" to "ytmp3.gg (Video MP4 + Audio MP3)")
            }
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissQuickServerSwitcher() },
            title = { Text("Ganti Server Aktif") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pilih mode tanya otomatis atau kunci ke salah satu server:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    quickServerItems.forEach { (id, title) ->
                        OutlinedButton(
                            onClick = { viewModel.switchSessionServer(id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(title)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissQuickServerSwitcher() }) { Text("Tutup") }
            },
        )
    }

    // Modal Antrean Massal
    if (uiState.showBatchModal) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isBatchRunning) viewModel.dismissBatchModal() },
            title = { Text("Antrean Massal (${uiState.batchItems.size})") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(280.dp),
                ) {
                    items(uiState.batchItems) { item ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Text(
                                    text = item.result?.title ?: item.url,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.error ?: item.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.downloadAllBatchResults() },
                    enabled = !uiState.isBatchRunning && uiState.batchItems.any { it.result != null },
                    modifier = Modifier.testTag("batch_download_all_btn"),
                ) {
                    Text("Unduh Semua")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.cancelBatch() },
                    modifier = Modifier.testTag("batch_cancel_btn"),
                ) {
                    Text(if (uiState.isBatchRunning) "Hentikan" else "Tutup")
                }
            },
        )
    }

    // Peringatan Data Seluler
    if (uiState.pendingCellularOption != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCellularWarning() },
            title = { Text("Peringatan Data Seluler") },
            text = { Text("Anda sedang memakai paket data seluler. Tetap unduh media ini?") },
            confirmButton = {
                Button(onClick = { viewModel.confirmCellularDownload() }) { Text("Tetap Unduh") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCellularWarning() }) { Text("Batal") }
            },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InlineLiveStreamPreview(
    streamUrl: String,
    streamHeaders: Map<String, String>,
    isAudio: Boolean,
    title: String,
    onOpenFullPlayer: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var videoAspectRatio by remember(streamUrl) { mutableFloatStateOf(if (isAudio) 16f / 5f else 16f / 9f) }
    var isMuted by remember(streamUrl) { mutableStateOf(false) }

    val player = remember(streamUrl, streamHeaders) {
        val mergedHeaders = buildMap {
            put("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            putAll(streamHeaders)
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(mergedHeaders["User-Agent"] ?: HttpClientProvider.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mergedHeaders)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(Uri.parse(streamUrl)))
                volume = 1f
                playWhenReady = true // Autoplay langsung bersuara!
                prepare()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (!isAudio && videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(0.45f, 2.25f)
                    videoAspectRatio = ratio
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            player.removeListener(listener)
            player.release()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isAudio) "Pratinjau Audio Langsung" else "Pratinjau Video Langsung",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = {
                    val nextMuted = !isMuted
                    isMuted = nextMuted
                    player.volume = if (nextMuted) 0f else 1f
                },
                modifier = Modifier.size(36.dp).testTag("preview_mute_btn"),
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "Bunyikan pratinjau" else "Bisukan pratinjau",
                    tint = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            TextButton(onClick = {
                player.pause()
                onOpenFullPlayer()
            }) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Putar Latar Belakang")
            }
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isAudio) {
                        Modifier.height(104.dp)
                    } else {
                        Modifier
                            .aspectRatio(videoAspectRatio)
                            .heightIn(max = 460.dp)
                    }
                ),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
