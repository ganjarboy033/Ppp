package com.mori.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.scraper.ShareTextParser
import com.mori.downloader.ui.theme.AlisaTheme
import kotlin.math.roundToInt

class ShareActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val rawText = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else ""
        val extractedUrl = ShareTextParser.firstHttpUrl(rawText).ifBlank { rawText.trim() }

        val container = (application as MoriApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            AlisaTheme(settings = settings) {
                QuickSaveOverlay(
                    url = extractedUrl,
                    initialServer = settings.preferredServer.takeIf { it == "1" || it == "2" || it == "3" } ?: "1",
                    container = container,
                    onDismiss = { finish() },
                )
            }
        }
    }
}

@Composable
private fun QuickSaveOverlay(
    url: String,
    initialServer: String,
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    var selectedServer by remember(initialServer) { mutableStateOf(initialServer) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ScrapeResult?>(null) }
    var queuedMsg by remember { mutableStateOf<String?>(null) }

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(url, selectedServer) {
        if (url.isBlank()) {
            isLoading = false
            errorMsg = "Tidak ada tautan yang ditemukan dari teks bagikan."
            return@LaunchedEffect
        }
        isLoading = true
        errorMsg = null
        result = null
        runCatching {
            container.scraperRepository.analyze(url, selectedServer)
        }.onSuccess { res ->
            container.historyRepository.saveAnalyzedResult(res, url)
            result = res
            isLoading = false
        }.onFailure { err ->
            errorMsg = err.message ?: "Gagal menganalisis tautan"
            isLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX += dragAmount.x
                                offsetY += dragAmount.y
                            }
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.DragIndicator,
                            contentDescription = "Geser jendela Quick Save",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Alisa Quick Save", style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("share_close_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                // Ganti Server chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Public, contentDescription = "Server", modifier = Modifier.size(16.dp))
                    listOf("1" to "Server 1", "2" to "Server 2", "3" to "Server Aixi").forEach { (id, lbl) ->
                        FilterChip(
                            selected = selectedServer == id,
                            onClick = { selectedServer = id },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                when {
                    isLoading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Menganalisis tautan…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    errorMsg != null -> {
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Tutup") }
                    }
                    result != null -> {
                        val res = result!!
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!res.thumbnail.isNullOrBlank()) {
                                AsyncImage(
                                    model = res.thumbnail,
                                    contentDescription = res.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.platform, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(res.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        if (queuedMsg != null) {
                            Text(queuedMsg!!, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Selesai") }
                        } else {
                            if (res.options.isNotEmpty()) {
                                Button(
                                    onClick = {
                                        val best = res.options.first()
                                        container.downloadManager.enqueue(best, res.title, res.platform, res.sourceUrl, res.thumbnail)
                                        queuedMsg = "Unduhan dimulai (${best.quality})"
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("share_download_best_btn"),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Unduh Kualitas Terbaik")
                                }
                                Spacer(Modifier.height(8.dp))
                            }

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.height(180.dp),
                            ) {
                                itemsIndexed(res.options) { idx, opt ->
                                    OutlinedButton(
                                        onClick = {
                                            container.downloadManager.enqueue(opt, res.title, res.platform, res.sourceUrl, res.thumbnail)
                                            queuedMsg = "Ditambahkan ke antrean (${opt.quality})"
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("share_opt_$idx"),
                                    ) {
                                        Text("${opt.type} • ${opt.quality}", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
