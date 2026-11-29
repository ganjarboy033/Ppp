package com.mori.downloader.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.model.DownloadStatus
import com.mori.downloader.data.model.DownloadTask
import com.mori.downloader.ui.theme.AlisaSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsManagerSheet(
    tasks: List<DownloadTask>,
    onDismiss: () -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onClearCompleted: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pengelola Unduhan", style = MaterialTheme.typography.titleLarge)
                if (tasks.any { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }) {
                    TextButton(
                        onClick = onClearCompleted,
                        modifier = Modifier.testTag("bubble_clear_finished_btn"),
                    ) {
                        Text("Bersihkan Selesai")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (tasks.isEmpty()) {
                Text(
                    "Belum ada antrean unduhan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(tasks, key = { it.id }) { task ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${task.platform} • ${task.fileName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    when (task.status) {
                                        DownloadStatus.QUEUED, DownloadStatus.RESOLVING, DownloadStatus.DOWNLOADING -> {
                                            IconButton(onClick = { onCancelTask(task.id) }) {
                                                Icon(Icons.Default.Close, contentDescription = "Batalkan unduhan")
                                            }
                                        }
                                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                                            IconButton(onClick = { onRetryTask(task.id) }) {
                                                Icon(Icons.Default.Refresh, contentDescription = "Ulangi unduhan")
                                            }
                                        }
                                        DownloadStatus.COMPLETED -> {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = "Selesai",
                                                tint = AlisaSuccess,
                                                modifier = Modifier.padding(8.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                when (task.status) {
                                    DownloadStatus.DOWNLOADING -> {
                                        if (task.totalBytes > 0) {
                                            LinearProgressIndicator(
                                                progress = { task.progress },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        val speed = formatSpeed(task.speedBytesPerSec)
                                        val pct = (task.progress * 100).toInt()
                                        Text(
                                            text = listOfNotNull(
                                                if (task.totalBytes > 0) "$pct%" else "Mengunduh…",
                                                formatBytes(task.bytesDownloaded),
                                                speed.takeIf { it.isNotBlank() },
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    DownloadStatus.RESOLVING, DownloadStatus.QUEUED -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = task.errorMessage ?: "Menyiapkan tautan media…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    DownloadStatus.FAILED -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = task.errorMessage ?: "Unduhan gagal",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                    DownloadStatus.CANCELLED -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Dibatalkan", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    DownloadStatus.COMPLETED -> {
                                        Text(
                                            text = "Tersimpan • ${formatBytes(task.totalBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AlisaSuccess,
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
