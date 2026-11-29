package com.mori.downloader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.model.MediaOption
import com.mori.downloader.data.model.ScrapeResult
import com.mori.downloader.data.scraper.ScraperRepository
import com.mori.downloader.data.scraper.ShareTextParser
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FloatingQuickSaveWindow(
    visible: Boolean,
    initialServer: String,
    scraperRepository: ScraperRepository,
    onEnqueueDownload: (MediaOption, ScrapeResult) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(240f) }
    var minimized by remember { mutableStateOf(false) }

    var inputUrl by remember { mutableStateOf("") }
    var selectedServer by remember(initialServer) {
        mutableStateOf(if (initialServer == "ask") "4" else initialServer)
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ScrapeResult?>(null) }

    fun analyzeCurrent() {
        val clean = ShareTextParser.firstHttpUrl(inputUrl).ifBlank { inputUrl.trim() }
        if (clean.isBlank()) {
            errorMsg = "Tempel tautan terlebih dahulu."
            return
        }
        inputUrl = clean
        errorMsg = null
        isLoading = true
        result = null
        scope.launch {
            runCatching {
                scraperRepository.analyze(clean, selectedServer)
            }.onSuccess { res ->
                isLoading = false
                result = res
            }.onFailure { err ->
                isLoading = false
                errorMsg = err.message ?: "Gagal menganalisis tautan"
            }
        }
    }

    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            offsetX += dragAmount.x
            offsetY += dragAmount.y
        }
    }

    if (minimized) {
        Surface(
            onClick = { minimized = false },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 10.dp,
            modifier = modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .then(dragModifier)
                .testTag("floating_quicksave_pill"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Bolt, contentDescription = "Buka Quick Save", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Quick Save", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            shadowElevation = 14.dp,
            modifier = modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .widthIn(max = 330.dp)
                .fillMaxWidth(0.9f)
                .testTag("floating_quicksave_window"),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Draggable Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragModifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.DragIndicator,
                        contentDescription = "Geser jendela Quick Save",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Quick Save Melayang",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { minimized = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Minimize, contentDescription = "Perkecil")
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Quick Save")
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Ganti Server chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(15.dp))
                    listOf("4" to "Scrapr", "3" to "Aixi", "1" to "S1", "2" to "S2").forEach { (id, label) ->
                        FilterChip(
                            selected = selectedServer == id,
                            onClick = { selectedServer = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    placeholder = { Text("Tempel tautan di sini…", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clipText = clipboard.getText()?.text.orEmpty()
                            if (clipText.isNotBlank()) {
                                inputUrl = ShareTextParser.firstHttpUrl(clipText).ifBlank { clipText }
                                analyzeCurrent()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tempel", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = { analyzeCurrent() },
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Analisis", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                result?.let { res ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${res.platform} • ${res.title}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    res.options.take(3).forEach { opt ->
                        OutlinedButton(
                            onClick = { onEnqueueDownload(opt, res) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${opt.type} • ${opt.quality}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
