package com.mori.downloader.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.components.MoriSectionHeader
import com.mori.downloader.ui.components.StaticMediaViewerModal
import com.mori.downloader.ui.components.formatDateShort
import com.mori.downloader.ui.theme.MoriSuccess

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onReanalyzeUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items by viewModel.historyItems.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isEditing by viewModel.isEditing.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetailItem.collectAsStateWithLifecycle()
    val viewerMedia by viewModel.viewerMediaItem.collectAsStateWithLifecycle()

    var showClearAllConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MoriSectionHeader(
                    title = "Riwayat",
                    subtitle = "Unduhan terbaru & tautan yang pernah dianalisis",
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isEditing && items.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showClearAllConfirm = true },
                            modifier = Modifier.testTag("history_clear_all_btn"),
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bersihkan")
                        }
                    }
                    TextButton(
                        onClick = { viewModel.setEditing(!isEditing) },
                        modifier = Modifier.testTag("history_edit_toggle_btn"),
                    ) {
                        Text(if (isEditing) "Selesai" else "Ubah")
                    }
                }
            }

            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stats.totalDownloads.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Total Unduhan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stats.historyCount.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Catatan Tersimpan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearch(it) },
                placeholder = { Text("Cari riwayat…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("history_search_field"),
            )

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Belum ada riwayat.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.cleanUrlKey }) { item ->
                        AlisaCard(
                            onClick = { viewModel.openDetail(item) },
                            modifier = Modifier.fillMaxWidth().testTag("history_card_${item.cleanUrlKey}"),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    if (!item.thumbnail.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.thumbnail,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.small),
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.History, contentDescription = null)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${item.platform} • ${formatDateShort(item.timestamp)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (item.localFiles.isNotEmpty() || !item.localUri.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MoriSuccess.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, MoriSuccess.copy(alpha = 0.35f)),
                                        ) {
                                            Text(
                                                text = "Tersimpan di perangkat",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MoriSuccess,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.toggleFavorite(item.cleanUrlKey) },
                                    modifier = Modifier.testTag("history_fav_btn"),
                                ) {
                                    Icon(
                                        imageVector = if (item.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favorit",
                                    )
                                }
                                if (isEditing) {
                                    IconButton(
                                        onClick = { viewModel.deleteItem(item.cleanUrlKey) },
                                        modifier = Modifier.testTag("history_delete_btn"),
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus item riwayat",
                                            tint = MaterialTheme.colorScheme.error,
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

    selectedDetail?.let { item ->
        val hasLocal = item.localFiles.isNotEmpty() || !item.localUri.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { viewModel.closeDetail() },
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Platform: ${item.platform}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        item.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            confirmButton = {
                if (hasLocal) {
                    Button(
                        onClick = {
                            viewModel.closeDetail()
                            viewModel.openLocalMedia(item)
                        }
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Buka Media")
                    }
                } else {
                    Button(
                        onClick = {
                            viewModel.closeDetail()
                            onReanalyzeUrl(item.url)
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Analisis Ulang")
                    }
                }
            },
            dismissButton = {
                Row {
                    if (hasLocal) {
                        TextButton(
                            onClick = {
                                viewModel.closeDetail()
                                onReanalyzeUrl(item.url)
                            }
                        ) {
                            Text("Unduh Ulang")
                        }
                    }
                    TextButton(onClick = { viewModel.closeDetail() }) { Text("Tutup") }
                }
            },
        )
    }

    viewerMedia?.let { media ->
        StaticMediaViewerModal(
            item = media,
            onDismiss = { viewModel.closeViewer() },
            onToggleFavorite = { viewModel.toggleFavorite(media.id) },
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("Hapus Semua Riwayat") },
            text = { Text("Hapus seluruh catatan riwayat unduhan? Berkas yang sudah tersimpan di perangkat tidak akan terhapus.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllConfirm = false
                        viewModel.clearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text("Batal") }
            },
        )
    }
}
