package com.mori.downloader.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.downloader.BuildConfig
import com.mori.downloader.R
import com.mori.downloader.data.model.AnimSpeedPreset
import com.mori.downloader.data.model.AppFontPreset
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.CornerPreset
import com.mori.downloader.data.model.GlassPreset
import com.mori.downloader.data.model.LiveBgShape
import com.mori.downloader.data.model.LockTypePreset
import com.mori.downloader.data.model.SkinManifest
import com.mori.downloader.data.model.SoundPackPreset
import com.mori.downloader.data.model.TextSizePreset
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.components.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookAndFeelSubPage(
    settings: AppSettings,
    remoteSkins: List<SkinManifest>,
    isLoadingSkins: Boolean,
    isInstallingSkin: Boolean,
    vm: SettingsViewModel,
) {
    val context = LocalContext.current
    var repoUrlDraft by remember(settings.skinRepoUrl) { mutableStateOf(settings.skinRepoUrl) }
    var showTemplateAlgoDialog by remember { mutableStateOf(false) }
    var showOverlayExplainDialog by remember { mutableStateOf(false) }

    val skinFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> vm.importSkinFromUri(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Mode Gelap", "Palet obsidian hangat ramah mata", settings.darkMode, "set_dark_mode") { vm.setDarkMode(it) }
            SettingSwitchRow("Splash Screen Pembuka", "Tampilkan animasi pembuka Alisa saat aplikasi dibuka", settings.splashScreenEnabled, "set_splash_enabled") { vm.setSplashScreenEnabled(it) }
            SettingSwitchRow("Mode Pratinjau Media Langsung", "Tampilkan pemutar mini & pratinjau langsung saat menganalisis tautan", settings.livePreviewEnabled, "set_live_preview") { vm.setLivePreviewEnabled(it) }
            SettingSwitchRow("Dynamic Island Lintas Aplikasi", "Tampilkan kapsul status melayang di atas aplikasi lain (opsional)", settings.dynamicIslandOverlayEnabled, "set_island_overlay") { wantEnable ->
                if (!wantEnable) {
                    vm.setDynamicIslandOverlayEnabled(false)
                } else if (Settings.canDrawOverlays(context)) {
                    vm.setDynamicIslandOverlayEnabled(true)
                } else {
                    showOverlayExplainDialog = true
                }
            }
            SettingSwitchRow("Mode Padat", "Jarak kartu & komponen lebih rapat", settings.compactMode, "set_compact") { vm.setCompactMode(it) }
            SettingSwitchRow("Tampilkan Tab Galeri", "Tampilkan galeri media & folder perangkat", settings.showGalleryTab, "set_show_gallery") { vm.setShowGalleryTab(it) }
            SettingSwitchRow("Tampilkan Tab Alat", "Tampilkan 11 alat media lokal & jaringan", settings.showToolsTab, "set_show_tools") { vm.setShowToolsTab(it) }
        }

        // Sistem Tema & Skin Multi-Format GitHub
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Sistem Tema & Skin (GitHub / Lokal)", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Pilih skin bawaan atau pasang skin multi-format (.json, .alisa-skin, .zip) dari repositori GitHub / penyimpanan perangkat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.skinEngine.builtinSkins.forEach { skin ->
                    FilterChip(
                        selected = settings.activeSkinId == skin.id,
                        onClick = { vm.applyBuiltinSkin(skin.id) },
                        label = { Text(skin.name) },
                        modifier = Modifier.testTag("skin_chip_${skin.id}"),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SettingSwitchRow(
                "Unduh Skin Otomatis dari Katalog",
                "Jika aktif, skin pertama di katalog GitHub otomatis dipasang saat dimuat (Default: Nonaktif / Manual)",
                settings.autoDownloadSkinEnabled,
                "set_auto_skin_dl",
            ) { vm.setAutoDownloadSkinEnabled(it) }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = repoUrlDraft,
                onValueChange = { repoUrlDraft = it },
                label = { Text("URL Katalog Skin GitHub / skin.json") },
                placeholder = { Text("https://raw.githubusercontent.com/.../skins-index.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("skin_repo_url_input"),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.fetchGithubSkinCatalog(repoUrlDraft) },
                    enabled = !isLoadingSkins && !isInstallingSkin,
                    modifier = Modifier.weight(1f).testTag("skin_fetch_github_btn"),
                ) {
                    if (isLoadingSkins) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Muat GitHub")
                }
                OutlinedButton(
                    onClick = { skinFilePicker.launch(arrayOf("application/json", "application/zip", "application/octet-stream", "*/*")) },
                    enabled = !isInstallingSkin,
                    modifier = Modifier.weight(1f).testTag("skin_import_file_btn"),
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Impor File")
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = { showTemplateAlgoDialog = true },
                modifier = Modifier.testTag("skin_algo_spec_btn"),
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Lihat Algoritma & Spesifikasi Template Skin")
            }

            if (remoteSkins.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Daftar Skin Katalog:", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    remoteSkins.forEach { skin ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(skin.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "v${skin.version} oleh ${skin.author} • ${skin.bundleType.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = { vm.installRemoteSkin(skin) },
                                    enabled = !isInstallingSkin,
                                ) {
                                    Text(if (settings.activeSkinId == skin.id) "Terpasang" else "Pasang")
                                }
                            }
                        }
                    }
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Latar Belakang Hidup", "Kanvas partikel animasi dinamis", settings.liveBgEnabled, "set_live_bg") { vm.setLiveBgEnabled(it) }
            if (settings.liveBgEnabled) {
                Spacer(Modifier.height(8.dp))
                Text("Gaya Partikel", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveBgShape.entries.forEach { shape ->
                        FilterChip(
                            selected = settings.liveBgShape == shape,
                            onClick = { vm.setLiveBgShape(shape) },
                            label = { Text(shape.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Kecerahan (${String.format("%.1fx", settings.liveBgBrightness)})", style = MaterialTheme.typography.labelLarge)
                Slider(value = settings.liveBgBrightness, onValueChange = { vm.setLiveBgBrightness(it) }, valueRange = 0.2f..2.0f)
                Text("Kecepatan (${String.format("%.1fx", settings.liveBgSpeed)})", style = MaterialTheme.typography.labelLarge)
                Slider(value = settings.liveBgSpeed, onValueChange = { vm.setLiveBgSpeed(it) }, valueRange = 0.3f..2.0f)
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Tipografi & Bentuk Antarmuka", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text("Jenis Huruf", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppFontPreset.entries.forEach { font ->
                    FilterChip(
                        selected = settings.appFont == font,
                        onClick = { vm.setAppFont(font) },
                        label = { Text(font.label) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Ukuran Teks", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextSizePreset.entries.forEach { sz ->
                    FilterChip(selected = settings.textSize == sz, onClick = { vm.setTextSize(sz) }, label = { Text(sz.label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Kelengkungan Sudut", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CornerPreset.entries.forEach { c ->
                    FilterChip(selected = settings.cornerStyle == c, onClick = { vm.setCornerStyle(c) }, label = { Text(c.label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Permukaan Kartu", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassPreset.entries.forEach { g ->
                    FilterChip(selected = settings.glassmorphism == g, onClick = { vm.setGlassmorphism(g) }, label = { Text(g.label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Kecepatan Animasi", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnimSpeedPreset.entries.forEach { a ->
                    FilterChip(selected = settings.animSpeed == a, onClick = { vm.setAnimSpeed(a) }, label = { Text(a.label) })
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            SettingSwitchRow("Umpan Balik Getar (Haptik)", "Bergetar lembut saat aksi & unduhan selesai", settings.hapticsEnabled, "set_haptics") { vm.setHapticsEnabled(it) }
            SettingSwitchRow("Suara Notifikasi Selesai", "Bunyi lonceng saat unduhan berhasil", settings.soundEnabled, "set_sound") { vm.setSoundEnabled(it) }
            if (settings.soundEnabled) {
                Spacer(Modifier.height(6.dp))
                Text("Paket Suara (ketuk untuk uji coba)", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SoundPackPreset.entries.forEach { pack ->
                        FilterChip(selected = settings.soundPack == pack, onClick = { vm.setSoundPack(pack) }, label = { Text(pack.label) })
                    }
                }
            }
        }
    }

    if (showTemplateAlgoDialog) {
        AlertDialog(
            onDismissRequest = { showTemplateAlgoDialog = false },
            title = { Text("Spesifikasi Template Skin Alisa") },
            text = {
                Text(
                    text = vm.skinEngine.getTemplateAlgorithmDocumentation(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { showTemplateAlgoDialog = false }) { Text("Tutup") }
            },
        )
    }

    if (showOverlayExplainDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayExplainDialog = false },
            title = { Text("Izin Tampilan di Atas Aplikasi") },
            text = {
                Text(
                    "Untuk menampilkan Dynamic Island melayang di atas aplikasi lain, izinkan opsi \"Tampilkan di atas aplikasi lain\" untuk Alisa lalu aktifkan kembali sakelar ini.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverlayExplainDialog = false
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                            context.startActivity(intent)
                        }
                    }
                ) { Text("Buka Pengaturan Izin") }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayExplainDialog = false }) { Text("Batal") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageSubPage(
    settings: AppSettings,
    cacheSizeBytes: Long,
    vm: SettingsViewModel,
) {
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> vm.onCustomTreeUriPicked(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Lokasi Penyimpanan", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (settings.customTreeUri.isNotBlank()) "Folder SAF Khusus aktif" else "MediaStore Bawaan (${settings.downloadSubfolder})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier.weight(1f).testTag("set_saf_folder_btn"),
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih Folder")
                }
                if (settings.customTreeUri.isNotBlank()) {
                    OutlinedButton(onClick = { vm.clearCustomTreeUri() }) { Text("Reset") }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Folder Video & Berkas", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Download/Alisa", "Movies/Alisa", "DCIM/Alisa").forEach { path ->
                    FilterChip(selected = settings.downloadSubfolder == path, onClick = { vm.setDownloadSubfolder(path) }, label = { Text(path) })
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Folder Musik & Audio", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Music/Alisa", "Download/Alisa/Musik").forEach { path ->
                    FilterChip(selected = settings.musicSubfolder == path, onClick = { vm.setMusicSubfolder(path) }, label = { Text(path) })
                }
            }

            Spacer(Modifier.height(6.dp))
            SettingSwitchRow("Subfolder per Platform", "Kelompokkan berkas dalam folder sesuai platform", settings.autoFolderPerPlatform, "set_auto_folder") {
                vm.setAutoFolderPerPlatform(it)
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Format Nama & Duplikat", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text("Template Nama Berkas", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "title" to "Judul",
                    "title-date" to "Judul + Tanggal",
                    "title-platform" to "Judul + Platform",
                    "platform_date_number" to "Platform_Tanggal_#",
                    "custom" to "Kustom",
                ).forEach { (id, label) ->
                    FilterChip(selected = settings.filenameTemplate == id, onClick = { vm.setFilenameTemplate(id) }, label = { Text(label) })
                }
            }
            if (settings.filenameTemplate == "custom") {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = settings.customFilenamePattern,
                    onValueChange = { vm.setCustomFilenamePattern(it) },
                    label = { Text("Pola ({title}, {platform}, {date}, {num}, {quality})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(8.dp))
            Text("Penanganan Berkas Duplikat", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("rename" to "Ubah Nama Otomatis", "skip" to "Lewati", "overwrite" to "Timpa").forEach { (id, label) ->
                    FilterChip(selected = settings.overwriteMode == id, onClick = { vm.setOverwriteMode(id) }, label = { Text(label) })
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Antrean & Unduhan Massal", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text("Batas Unduhan Serentak: ${settings.concurrentLimit}", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { limit ->
                    FilterChip(selected = settings.concurrentLimit == limit, onClick = { vm.setConcurrentLimit(limit) }, label = { Text("$limit") })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Format Unduhan Massal", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("video" to "Video", "audio" to "Audio Saja").forEach { (id, label) ->
                    FilterChip(selected = settings.batchFormat == id, onClick = { vm.setBatchFormat(id) }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Mode Galeri Slide / Carousel", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("all" to "Semua Foto", "first" to "Foto Pertama", "pdf" to "Simpan PDF").forEach { (id, label) ->
                    FilterChip(selected = settings.batchPhotoMode == id, onClick = { vm.setBatchPhotoMode(id) }, label = { Text(label) })
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Tembolok Sementara (Cache)", style = MaterialTheme.typography.titleMedium)
                    Text(formatBytes(cacheSizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { vm.clearCache() }, modifier = Modifier.testTag("set_clear_cache_btn")) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bersihkan")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneralAndPrivacySubPage(
    settings: AppSettings,
    vm: SettingsViewModel,
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var showWipeDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Kunci Privasi", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Lindungi tab Riwayat, Galeri, dan Pengaturan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !settings.privacyLockEnabled || settings.lockType == LockTypePreset.NONE,
                    onClick = { vm.setLockConfig(LockTypePreset.NONE, false) },
                    label = { Text("Nonaktif") },
                )
                FilterChip(
                    selected = settings.privacyLockEnabled && settings.lockType == LockTypePreset.PIN,
                    onClick = {
                        pinInput = ""
                        showPinDialog = true
                    },
                    label = { Text("PIN 4-Digit") },
                )
                FilterChip(
                    selected = settings.privacyLockEnabled && settings.lockType == LockTypePreset.BIOMETRIC,
                    onClick = { vm.setLockConfig(LockTypePreset.BIOMETRIC, true) },
                    label = { Text("Biometrik") },
                )
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Perilaku & Pemutaran Media", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow("Tempel Otomatis Papan Klip", "Deteksi tautan yang disalin saat aplikasi dibuka", settings.autoPaste, "set_auto_paste") { vm.setAutoPaste(it) }
            SettingSwitchRow("Analisis Tautan Otomatis", "Langsung analisis begitu tautan ditempel", settings.autoAnalyze, "set_auto_analyze") { vm.setAutoAnalyze(it) }
            SettingSwitchRow("Unduh Otomatis", "Otomatis antrekan kualitas utama setelah analisis", settings.autoDownload, "set_auto_dl") { vm.setAutoDownload(it) }
            SettingSwitchRow("Kosongkan Kolom URL Otomatis", "Bersihkan kolom tautan seusai analisis", settings.autoClearInput, "set_auto_clear") { vm.setAutoClearInput(it) }
            SettingSwitchRow("Mode Penyamaran (Incognito)", "Jangan simpan riwayat analisis atau unduhan", settings.incognitoMode, "set_incognito") { vm.setIncognitoMode(it) }
            SettingSwitchRow("Jaga Layar Tetap Menyala", "Cegah layar mati selama Alisa terbuka", settings.keepScreenAwake, "set_keep_awake") { vm.setKeepScreenAwake(it) }
            SettingSwitchRow("Putar Media Otomatis", "Langsung putar saat membuka pemutar media", settings.autoPlay, "set_auto_play") { vm.setAutoPlay(it) }
            SettingSwitchRow("Ulangi Pemutaran (Loop)", "Putar ulang otomatis di pemutar penuh", settings.autoLoop, "set_auto_loop") { vm.setAutoLoop(it) }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Retensi Riwayat", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Batas Maksimum Catatan Tersimpan", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-1 to "Tak Terbatas", 20 to "20", 50 to "50", 100 to "100", 250 to "250").forEach { (lim, label) ->
                    FilterChip(selected = settings.historyLimit == lim, onClick = { vm.setHistoryLimit(lim) }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Hapus Otomatis Jika Lebih Lama Dari", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Nonaktif", 7 to "7 hari", 30 to "30 hari", 90 to "90 hari").forEach { (days, label) ->
                    FilterChip(selected = settings.autoClearHistoryDays == days, onClick = { vm.setAutoClearHistoryDays(days) }, label = { Text(label) })
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Zona Berbahaya", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showWipeDialog = true },
                    modifier = Modifier.weight(1f).testTag("set_wipe_history_btn"),
                ) {
                    Text("Hapus Riwayat", color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.weight(1f).testTag("set_reset_defaults_btn"),
                ) {
                    Text("Reset Setelan")
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Atur PIN 4-Digit") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text("Masukkan 4 angka") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("set_pin_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPinDialog = false
                        vm.setLockConfig(LockTypePreset.PIN, true, pinInput)
                    },
                    enabled = pinInput.length == 4,
                ) { Text("Simpan PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Batal") } },
        )
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Hapus Semua Riwayat?") },
            text = { Text("Tindakan ini menghapus seluruh daftar riwayat secara permanen. Berkas media di perangkat tetap aman.") },
            confirmButton = {
                Button(
                    onClick = { showWipeDialog = false; vm.wipeAllHistory() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { showWipeDialog = false }) { Text("Batal") } },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Pengaturan?") },
            text = { Text("Kembalikan tampilan, penyimpanan, dan setelan jaringan ke bawaan awal?") },
            confirmButton = {
                Button(onClick = { showResetDialog = false; vm.resetSettings() }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Batal") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkSubPage(
    settings: AppSettings,
    latencyText: String?,
    isCheckingLatency: Boolean,
    isCheckingScraper: Boolean,
    vm: SettingsViewModel,
) {
    var manifestUrlDraft by remember(settings.scraperManifestUrl) { mutableStateOf(settings.scraperManifestUrl) }
    var aixiUrlDraft by remember(settings.aixiRepoUrl) { mutableStateOf(settings.aixiRepoUrl) }
    var scraprUrlDraft by remember(settings.scraprRepoUrl) { mutableStateOf(settings.scraprRepoUrl) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Server Scraper Bawaan", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ask" to "Tanya Setiap Kali",
                    "4" to "Server 4 (Scrapr)",
                    "3" to "Server 3 (Aixi)",
                    "1" to "Server 1",
                    "2" to "Server 2",
                ).forEach { (id, label) ->
                    FilterChip(selected = settings.preferredServer == id, onClick = { vm.setPreferredServer(id) }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Preset User-Agent", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("default" to "Bawaan", "chrome" to "Chrome Seluler", "desktop" to "Desktop", "safari" to "Safari iOS").forEach { (id, label) ->
                    FilterChip(selected = settings.userAgentPreset == id, onClick = { vm.setUserAgentPreset(id) }, label = { Text(label) })
                }
            }
        }

        // Pembaruan 3 Server Scraper (Manifest Bawaan + Aixi GitHub + Scrapr coflyn/scrapr)
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Pembaruan 3 Server Scraper", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append("• Bawaan: v${settings.scraperManifestVersion}")
                    if (settings.scraperManifestSignature.isNotBlank()) append(" (${settings.scraperManifestSignature.take(14)})")
                    append("\n• Aixi: ${settings.aixiInstalledVersion}")
                    if (settings.aixiInstalledSignature.isNotBlank()) append(" (${settings.aixiInstalledSignature})")
                    append("\n• Scrapr: ${settings.scraprInstalledVersion}")
                    if (settings.scraprInstalledSignature.isNotBlank()) append(" (${settings.scraprInstalledSignature})")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            SettingSwitchRow(
                "Cek Pembaruan Scraper saat Mulai",
                "Periksa Manifest, Aixi & Scrapr saat Alisa dibuka (tersimpan permanen jika sudah diperbarui/ditunda)",
                settings.autoUpdateCheck,
                "set_auto_scraper_check",
            ) { vm.setAutoUpdateCheck(it) }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = manifestUrlDraft,
                onValueChange = {
                    manifestUrlDraft = it
                    vm.setScraperManifestUrl(it)
                },
                label = { Text("Server 1/2: URL Manifest (JSON)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("scraper_manifest_url_input"),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = aixiUrlDraft,
                onValueChange = {
                    aixiUrlDraft = it
                    vm.setAixiRepoUrl(it)
                },
                label = { Text("Server 3 (Aixi): URL GitHub API / JSON") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("aixi_repo_url_input"),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = scraprUrlDraft,
                onValueChange = {
                    scraprUrlDraft = it
                    vm.setScraprRepoUrl(it)
                },
                label = { Text("Server 4 (Scrapr): URL package.json coflyn/scrapr") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("scrapr_repo_url_input"),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    vm.setScraperManifestUrl(manifestUrlDraft)
                    vm.setAixiRepoUrl(aixiUrlDraft)
                    vm.setScraprRepoUrl(scraprUrlDraft)
                    vm.checkScraperUpdates()
                },
                enabled = !isCheckingScraper,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("check_scraper_updates_btn"),
            ) {
                if (isCheckingScraper) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isCheckingScraper) "Memeriksa 3 Server Scraper…" else "Periksa Semua Server Scraper Sekarang")
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Keandalan & Batas Jaringan", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow("Coba Ulang Otomatis", "Ulangi otomatis bila koneksi terputus sementara", settings.autoRetry, "set_auto_retry") { vm.setAutoRetry(it) }
            if (settings.autoRetry) {
                Text("Maksimal Percobaan Ulang: ${settings.maxRetries}", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { r ->
                        FilterChip(selected = settings.maxRetries == r, onClick = { vm.setMaxRetries(r) }, label = { Text("$r") })
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Text("Batas Waktu Permintaan (Timeout)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 60, 90).forEach { sec ->
                    FilterChip(selected = settings.requestTimeoutSec == sec, onClick = { vm.setRequestTimeoutSec(sec) }, label = { Text("${sec}d") })
                }
            }
            SettingSwitchRow("Pelindung Header Anti-403", "Samarkan Referer/Origin agar tautan tidak diblokir", settings.headerSpoofing, "set_anti403") { vm.setHeaderSpoofing(it) }
            SettingSwitchRow("Paksa DNS IPv4", "Hindari timeout IPv6 pada jaringan seluler tertentu", settings.forceIpv4, "set_ipv4") { vm.setForceIpv4(it) }
            SettingSwitchRow("Unduh Hanya lewat Wi-Fi", "Blokir unduhan saat memakai data seluler", settings.wifiOnly, "set_wifi_only") { vm.setWifiOnly(it) }
            SettingSwitchRow("Peringatan Data Seluler", "Konfirmasi sebelum mengunduh lewat kuota seluler", settings.cellularWarning, "set_cell_warn") { vm.setCellularWarning(it) }
            SettingSwitchRow("Sembunyikan Kapsul Dynamic Island", "Sembunyikan kapsul progres unduhan di bagian atas", settings.hideProgress, "set_hide_bubble") { vm.setHideProgress(it) }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Diagnostik Koneksi", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = latencyText ?: "Ukur latensi jaringan ke server GitHub",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { vm.checkServerLatency() },
                    enabled = !isCheckingLatency,
                    modifier = Modifier.testTag("set_ping_btn"),
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isCheckingLatency) "Menguji…" else "Uji")
                }
            }
        }
    }
}

@Composable
fun AboutSubPage(
    isCheckingUpdate: Boolean,
    vm: SettingsViewModel,
    onOpenGuide: () -> Unit,
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.img_alisa_brand),
                    contentDescription = "Emblem Alisa",
                    modifier = Modifier.size(56.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Alisa", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Versi ${BuildConfig.VERSION_NAME} • KruzenLab", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Unduh media, remix 8D & putar di latar belakang.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.checkForUpdates() },
                    enabled = !isCheckingUpdate,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("set_check_updates_btn"),
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isCheckingUpdate) "Memeriksa Rilis…" else "Periksa Pembaruan Aplikasi")
                }
                OutlinedButton(
                    onClick = onOpenGuide,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("set_open_guide_btn"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Panduan Pengguna")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Coba Alisa oleh KruzenLab — pengunduh media multi-server, Studio MixTools 8D & pemutar latar belakang!")
                            }
                            context.startActivity(Intent.createChooser(share, "Bagikan Alisa"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("set_share_app_btn"),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Bagikan Alisa")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://whatsapp.com/channel/0029VbDXoqs6mYPSVp4UcT2A")))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Saluran Komunitas WhatsApp")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
