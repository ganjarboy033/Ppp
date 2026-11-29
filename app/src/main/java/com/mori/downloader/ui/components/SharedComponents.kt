package com.mori.downloader.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.downloader.R
import com.mori.downloader.ui.theme.LocalAppSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MoriCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val settings = LocalAppSettings.current
    val surfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = settings.glassmorphism.alpha)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = surfaceColor,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(if (settings.compactMode) 12.dp else 16.dp),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = surfaceColor,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(if (settings.compactMode) 12.dp else 16.dp),
                content = content,
            )
        }
    }
}

@Composable
fun AlisaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = MoriCard(modifier = modifier, onClick = onClick, content = content)

@Composable
fun MoriSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return if (idx == 0) "${value.toInt()} ${units[idx]}" else "%.1f %s".format(Locale.US, value, units[idx])
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    return "${formatBytes(bytesPerSec)}/dtk"
}

fun formatDateShort(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(millis))
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}

@Composable
fun UserGuideDialog(
    onDismiss: (dontShowAgain: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var dontShow by remember { mutableStateOf(false) }

    val steps = listOf(
        "Salin tautan media dari TikTok, Instagram, YouTube, SoundCloud, Spotify, X, Douyin & 17+ platform.",
        "Ketuk Tempel (atau Mode Massal) lalu pilih Server 1, Server 2, atau Server Aixi lewat tombol Ganti Server.",
        "Putar langsung lewat Mode Pratinjau Media Langsung atau simpan ke perangkat dengan Dynamic Island beranimasi.",
        "Jelajahi Galeri multi-tab (Semua, Unduhan Alisa, Folder Perangkat SAF, Playlist) serta MixTools FX & Audio 8D di latar belakang.",
    )

    AlertDialog(
        onDismissRequest = { onDismiss(dontShow) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.img_alisa_brand),
                    contentDescription = "Logo Alisa",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Selamat Datang di Alisa", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Panduan Singkat Penggunaan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                steps.forEachIndexed { idx, step ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp).size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029VbDXoqs6mYPSVp4UcT2A"))
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("guide_whatsapp_button"),
                ) {
                    Text("Gabung Saluran Komunitas")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Buka tautan", modifier = Modifier.size(16.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Checkbox(
                        checked = dontShow,
                        onCheckedChange = { dontShow = it },
                        modifier = Modifier.testTag("guide_dont_show_checkbox"),
                    )
                    Text("Jangan tampilkan lagi", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDismiss(dontShow) },
                modifier = Modifier.testTag("guide_close_button"),
            ) {
                Text("Mengerti", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
