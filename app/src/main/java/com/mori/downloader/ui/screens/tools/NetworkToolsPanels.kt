package com.mori.downloader.ui.screens.tools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mori.downloader.data.tools.UsernameStatus
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.theme.MoriSuccess
import com.mori.downloader.ui.theme.MoriWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebSnifferPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onShowToast: (String) -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val filtered = state.snifferItems.filter {
        state.snifferFilter == "all" || it.type.equals(state.snifferFilter, ignoreCase = true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.snifferUrl,
                onValueChange = { viewModel.updateSnifferUrl(it) },
                label = { Text("URL Halaman Web") },
                placeholder = { Text("https://contoh.com/halaman-video") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("sniffer_url_input"),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.runStaticSniff() },
                    enabled = !state.snifferLoading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("sniffer_scan_btn"),
                ) {
                    if (state.snifferLoading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Pindai Web")
                }
                OutlinedButton(
                    onClick = { viewModel.setLiveBrowserSnifferOpen(true) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("sniffer_live_browser_btn"),
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browser Langsung")
                }
            }
            state.snifferError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        if (state.snifferItems.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "Semua (${state.snifferItems.size})", "video" to "Video", "audio" to "Audio", "image" to "Gambar").forEach { (id, label) ->
                    FilterChip(
                        selected = state.snifferFilter == id,
                        onClick = { viewModel.setSnifferFilter(id) },
                        label = { Text(label) },
                    )
                }
            }
            filtered.forEach { item ->
                AlisaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.type.uppercase()} • ${item.source}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = item.url,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(item.url))
                                onShowToast("URL disalin")
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Salin URL")
                        }
                        IconButton(onClick = { viewModel.downloadSniffedItem(item) }) {
                            Icon(Icons.Default.Download, contentDescription = "Unduh media")
                        }
                    }
                }
            }
        }
    }

    if (state.showLiveBrowserSniffer) {
        LiveWebSnifferDialog(
            initialUrl = state.snifferUrl,
            networkEngine = viewModel.networkEngine,
            capturedCount = state.snifferItems.size,
            onMediaCaptured = { viewModel.addCapturedSnifferItem(it) },
            onDismiss = { viewModel.setLiveBrowserSnifferOpen(false) },
        )
    }
}

@Composable
fun SafelinkuPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onShowToast: (String) -> Unit,
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.sflUrl,
                onValueChange = { viewModel.updateSflUrl(it) },
                label = { Text("URL Safelinku / sfl.gl") },
                placeholder = { Text("https://sfl.gl/...") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("sfl_url_input"),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.resolveSafelinku() },
                enabled = !state.sflLoading,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sfl_resolve_btn"),
            ) {
                Text(if (state.sflLoading) "Membuka tautan…" else "Buka Tautan Tujuan")
            }
            state.sflError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        state.sflResolvedUrl?.let { dest ->
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("URL Tujuan", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(dest, style = MaterialTheme.typography.bodyMedium, color = MoriSuccess)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(dest))
                            onShowToast("Tautan tujuan disalin")
                        },
                        modifier = Modifier.weight(1f).testTag("sfl_copy_btn"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Salin")
                    }
                    Button(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dest))) }
                        },
                        modifier = Modifier.weight(1f).testTag("sfl_open_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka")
                    }
                }
            }
        }
    }
}

@Composable
fun TikTokFinderPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onShowToast: (String) -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.ttHandle,
                onValueChange = { viewModel.updateTtHandle(it) },
                label = { Text("Username atau Tautan Profil TikTok") },
                placeholder = { Text("@username atau https://tiktok.com/@username") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("tt_handle_input"),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.lookupTikTokUser() },
                enabled = !state.ttLoading,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tt_lookup_btn"),
            ) {
                Text(if (state.ttLoading) "Mencari akun…" else "Cari Akun TikTok")
            }
            state.ttError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        state.ttProfile?.let { p ->
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (p.avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = p.avatarUrl,
                            contentDescription = p.nickname,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.nickname, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.verified) {
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.Verified, contentDescription = "Terverifikasi", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text("@${p.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.isPrivate) {
                            Text("Akun Privat", style = MaterialTheme.typography.labelSmall, color = MoriWarning)
                        }
                    }
                    if (p.avatarUrl.isNotBlank()) {
                        IconButton(onClick = { viewModel.downloadTikTokAvatar() }) {
                            Icon(Icons.Default.Download, contentDescription = "Unduh avatar HD")
                        }
                    }
                }
                if (p.bio.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(p.bio, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatCell("Pengikut", p.followers)
                    StatCell("Mengikuti", p.following)
                    StatCell("Suka", p.likes)
                    StatCell("Video", p.videos)
                }
                Spacer(Modifier.height(10.dp))
                Text("Wilayah: ${p.region} • Bahasa: ${p.language}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Dibuat: ${p.createdAt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(p.uid))
                            onShowToast("UID disalin")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Salin UID")
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(p.secUid))
                            onShowToast("SecUID disalin")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Salin SecUID")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AnimeSearchPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.searchAnimeByPickedUri(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.animeImageUrl,
                onValueChange = { viewModel.updateAnimeUrl(it) },
                label = { Text("URL Tangkapan Layar") },
                placeholder = { Text("https://...") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("anime_url_input"),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.searchAnimeByUrl() },
                    enabled = !state.animeLoading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("anime_search_url_btn"),
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cari URL")
                }
                OutlinedButton(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !state.animeLoading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("anime_upload_btn"),
                ) {
                    Icon(Icons.Default.ImageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unggah Foto")
                }
            }
            if (state.animeLoading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            state.animeError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        state.animeMatches.forEach { match ->
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (match.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = match.imageUrl,
                            contentDescription = match.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(80.dp, 54.dp).clip(MaterialTheme.shapes.small),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(match.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (match.nativeTitle.isNotBlank()) {
                            Text(match.nativeTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = "Ep ${match.episode} • ${match.timestamp} • Cocok ${match.similarityPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MoriSuccess,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (match.videoUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { viewModel.previewAnimeClip(match) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Putar Klip")
                        }
                        Button(
                            onClick = { viewModel.downloadAnimeClip(match) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Simpan Klip")
                        }
                    }
                    if (match.anilistUrl.isNotBlank()) {
                        IconButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(match.anilistUrl))) }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Buka AniList")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UsernameCheckerPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val context = LocalContext.current
    val availableCount = state.usernameResults.count { it.status == UsernameStatus.AVAILABLE }
    val takenCount = state.usernameResults.count { it.status == UsernameStatus.TAKEN }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.usernameInput,
                onValueChange = { viewModel.updateUsernameInput(it) },
                label = { Text("Nama Pengguna (Handle)") },
                placeholder = { Text("mis. alisa_id") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("username_check_input"),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.runUsernameCheck() },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("username_check_btn"),
            ) {
                Text(if (state.usernameRunning) "Memindai Platform…" else "Periksa Ketersediaan")
            }
            if (state.usernameResults.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tersedia: $availableCount • Terpakai: $takenCount • Total: ${state.usernameResults.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.usernameResults.forEach { res ->
            val (badgeText, badgeColor) = when (res.status) {
                UsernameStatus.CHECKING -> "Memeriksa…" to MaterialTheme.colorScheme.onSurfaceVariant
                UsernameStatus.AVAILABLE -> "Tersedia" to MoriSuccess
                UsernameStatus.TAKEN -> "Terpakai" to MaterialTheme.colorScheme.error
                UsernameStatus.UNKNOWN -> "Tidak diketahui" to MoriWarning
            }
            AlisaCard(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.profileUrl))) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(res.spec.name, style = MaterialTheme.typography.titleMedium)
                        Text(res.spec.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
