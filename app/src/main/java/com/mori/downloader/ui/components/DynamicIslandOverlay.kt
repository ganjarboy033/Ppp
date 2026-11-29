package com.mori.downloader.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.model.DownloadStatus
import com.mori.downloader.data.model.DownloadTask
import com.mori.downloader.service.PlaybackUiState
import com.mori.downloader.ui.theme.AlisaSuccess

@Composable
fun DynamicIslandOverlay(
    tasks: List<DownloadTask>,
    playbackState: PlaybackUiState,
    hideProgress: Boolean,
    onCancelTask: (String) -> Unit,
    onOpenDownloadsManager: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDownloads = tasks.filter {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.RESOLVING ||
            it.status == DownloadStatus.DOWNLOADING
    }
    val showDownloadCapsule = tasks.isNotEmpty() && !hideProgress
    val showMediaCapsule = playbackState.hasMedia && (playbackState.isPlaying || !showDownloadCapsule)
    val shouldShow = showDownloadCapsule || showMediaCapsule

    var expanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp, start = 16.dp, end = 16.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val primaryTask = activeDownloads.firstOrNull() ?: tasks.firstOrNull()
            val avgProgress by animateFloatAsState(
                targetValue = if (activeDownloads.isNotEmpty()) {
                    activeDownloads.map { it.progress }.average().toFloat().coerceIn(0f, 1f)
                } else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "island_progress",
            )

            Surface(
                onClick = { expanded = !expanded },
                shape = RoundedCornerShape(if (expanded) 24.dp else 99.dp),
                color = Color(0xFF141118),
                contentColor = Color(0xFFFFF5F8),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth(if (expanded) 1f else 0.78f)
                    .testTag("dynamic_island_capsule"),
            ) {
                AnimatedContent(targetState = expanded, label = "island_content") { isExpanded ->
                    if (!isExpanded) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            if (showDownloadCapsule && primaryTask != null) {
                                val finishedAll = activeDownloads.isEmpty()
                                Icon(
                                    imageVector = if (finishedAll) Icons.Default.CheckCircle else Icons.Default.Download,
                                    contentDescription = "Status Dynamic Island",
                                    tint = if (finishedAll) AlisaSuccess else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (activeDownloads.isNotEmpty()) {
                                        "${activeDownloads.size} mengunduh • ${(avgProgress * 100).toInt()}%"
                                    } else {
                                        "${tasks.size} unduhan siap"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (activeDownloads.isNotEmpty()) {
                                    Text(
                                        text = formatSpeed(primaryTask.speedBytesPerSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFF9A8D4),
                                    )
                                }
                            } else if (playbackState.hasMedia) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Pemutar aktif",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = playbackState.currentTitle.ifBlank { "Sedang Diputar" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (playbackState.isPlaying) "Putar" else "Jeda",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFF9A8D4),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (showDownloadCapsule) "Dynamic Island • Unduhan" else "Dynamic Island • Pemutar",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFFF9A8D4),
                                    fontWeight = FontWeight.Bold,
                                )
                                IconButton(
                                    onClick = { expanded = false },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Default.ExpandLess, contentDescription = "Perkecil Dynamic Island")
                                }
                            }

                            if (showDownloadCapsule && primaryTask != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = primaryTask.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${primaryTask.platform} • ${(primaryTask.progress * 100).toInt()}% • ${formatBytes(primaryTask.bytesDownloaded)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD1C4CE),
                                        )
                                    }
                                    if (activeDownloads.isNotEmpty()) {
                                        IconButton(onClick = { onCancelTask(primaryTask.id) }) {
                                            Icon(Icons.Default.Close, contentDescription = "Batalkan unduhan")
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { avgProgress },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = {
                                        expanded = false
                                        onOpenDownloadsManager()
                                    }) {
                                        Text("Kelola Semua Unduhan (${tasks.size})", color = Color(0xFFF9A8D4))
                                    }
                                }
                            }

                            if (playbackState.hasMedia) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playbackState.currentTitle.ifBlank { "Media Alisa" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${formatDurationMs(playbackState.positionMs)} / ${formatDurationMs(playbackState.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD1C4CE),
                                        )
                                    }
                                    IconButton(onClick = onTogglePlayPause) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) "Jeda" else "Putar",
                                        )
                                    }
                                    IconButton(onClick = onSkipNext) {
                                        Icon(Icons.Default.SkipNext, contentDescription = "Berikutnya")
                                    }
                                    IconButton(onClick = {
                                        expanded = false
                                        onOpenFullPlayer()
                                    }) {
                                        Icon(Icons.Default.OpenInFull, contentDescription = "Buka Pemutar Penuh")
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
