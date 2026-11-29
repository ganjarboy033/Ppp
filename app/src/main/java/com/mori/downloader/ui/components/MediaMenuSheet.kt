package com.mori.downloader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.model.GalleryMediaItem
import com.mori.downloader.data.model.MediaCategory
import com.mori.downloader.data.model.MediaMenuAction
import com.mori.downloader.data.model.PlaylistUiItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaMenuSheet(
    item: GalleryMediaItem,
    playlists: List<PlaylistUiItem>,
    onDismiss: () -> Unit,
    onAction: (MediaMenuAction) -> Unit,
    onAddToPlaylist: (playlistId: Long) -> Unit,
    onCreateAndAddPlaylist: (name: String) -> Unit,
    onRenameConfirmed: (newName: String) -> Unit,
) {
    var pendingConfirm by remember { mutableStateOf<MediaMenuAction?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.category.labelId} • ${formatBytes(item.sizeBytes)} • ${item.sourceTag}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            val isAudioOrVideo = item.category == MediaCategory.AUDIO || item.category == MediaCategory.VIDEO
            val rows = buildList<Triple<MediaMenuAction, ImageVector, Boolean>> {
                add(Triple(MediaMenuAction.PLAY_NOW, Icons.Default.PlayArrow, false))
                if (isAudioOrVideo) {
                    add(Triple(MediaMenuAction.PLAY_BACKGROUND, Icons.Default.Headphones, false))
                    add(Triple(MediaMenuAction.PLAY_NEXT, Icons.AutoMirrored.Filled.PlaylistPlay, false))
                    add(Triple(MediaMenuAction.ADD_TO_QUEUE, Icons.Default.QueueMusic, false))
                    add(Triple(MediaMenuAction.ADD_TO_PLAYLIST, Icons.AutoMirrored.Filled.PlaylistAdd, false))
                    add(Triple(MediaMenuAction.SEND_TO_MIXTOOLS, Icons.Default.Equalizer, false))
                }
                if (item.category == MediaCategory.VIDEO) {
                    add(Triple(MediaMenuAction.EXTRACT_MP3, Icons.Default.AudioFile, true))
                }
                add(Triple(MediaMenuAction.TOGGLE_FAVORITE, if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, false))
                add(Triple(MediaMenuAction.RENAME, Icons.Default.DriveFileRenameOutline, true))
                add(Triple(MediaMenuAction.SHARE, Icons.Default.Share, false))
                add(Triple(MediaMenuAction.OPEN_WITH, Icons.AutoMirrored.Filled.OpenInNew, false))
                add(Triple(MediaMenuAction.DETAILS, Icons.Default.Info, false))
                add(Triple(MediaMenuAction.DELETE, Icons.Default.Delete, true))
            }

            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(rows) { (action, icon, needsConfirm) ->
                    val isDelete = action == MediaMenuAction.DELETE
                    val label = if (action == MediaMenuAction.TOGGLE_FAVORITE) {
                        if (item.isFavorite) "Hapus dari Favorit" else "Tandai sebagai Favorit"
                    } else action.label

                    ListItem(
                        headlineContent = {
                            Text(
                                text = label,
                                color = if (isDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (isDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        },
                        modifier = Modifier.clickable {
                            when {
                                action == MediaMenuAction.ADD_TO_PLAYLIST -> showPlaylistDialog = true
                                action == MediaMenuAction.RENAME -> showRenameDialog = true
                                action == MediaMenuAction.DETAILS -> showDetailsDialog = true
                                needsConfirm -> pendingConfirm = action
                                else -> {
                                    onAction(action)
                                    onDismiss()
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    pendingConfirm?.let { action ->
        val (title, message, btnText, isDanger) = when (action) {
            MediaMenuAction.DELETE -> listOf(
                "Konfirmasi Hapus Berkas",
                "Apakah Anda yakin ingin menghapus permanen \"${item.name}\" dari perangkat?",
                "Hapus Permanen",
                true,
            )
            MediaMenuAction.EXTRACT_MP3 -> listOf(
                "Ekstrak Audio M4A/MP3",
                "Ekstrak trek audio dari video \"${item.name}\" ke folder Music/Alisa?",
                "Ekstrak Sekarang",
                false,
            )
            else -> listOf("Konfirmasi Tindakan", "Lanjutkan tindakan ${action.label}?", "Ya, Lanjutkan", false)
        }
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(title as String) },
            text = { Text(message as String) },
            confirmButton = {
                Button(
                    onClick = {
                        val confirmed = action
                        pendingConfirm = null
                        onAction(confirmed)
                        onDismiss()
                    },
                    colors = if (isDanger == true) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else ButtonDefaults.buttonColors(),
                ) {
                    Text(btnText as String)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) { Text("Batal") }
            },
        )
    }

    if (showRenameDialog) {
        var newName by remember { mutableStateOf(item.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Ganti Nama Berkas") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nama berkas baru") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenameConfirmed(newName.trim())
                            showRenameDialog = false
                            onDismiss()
                        }
                    }
                ) {
                    Text("Simpan Nama")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Batal") }
            },
        )
    }

    if (showPlaylistDialog) {
        var newPlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Tambah ke Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playlists.isEmpty()) {
                        Text("Belum ada playlist. Buat playlist baru di bawah:", style = MaterialTheme.typography.bodySmall)
                    } else {
                        playlists.forEach { pl ->
                            OutlinedButton(
                                onClick = {
                                    onAddToPlaylist(pl.id)
                                    showPlaylistDialog = false
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(pl.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.trackCount} lagu", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Buat Playlist Baru") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreateAndAddPlaylist(newPlaylistName.trim())
                            showPlaylistDialog = false
                            onDismiss()
                        }
                    },
                    enabled = newPlaylistName.isNotBlank(),
                ) {
                    Text("Buat & Tambahkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPlaylistDialog = false }) { Text("Tutup") }
            },
        )
    }

    if (showDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showDetailsDialog = false },
            title = { Text("Info & Detail Berkas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nama: ${item.name}", style = MaterialTheme.typography.bodySmall)
                    Text("Kategori: ${item.category.labelId}", style = MaterialTheme.typography.bodySmall)
                    Text("Ukuran: ${formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("MIME: ${item.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Sumber: ${item.sourceTag}", style = MaterialTheme.typography.bodySmall)
                    Text("Lokasi: ${item.displayPath}", style = MaterialTheme.typography.bodySmall)
                    Text("Diubah: ${formatDateShort(item.dateModifiedMillis)}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { showDetailsDialog = false }) { Text("Tutup") }
            },
        )
    }
}
