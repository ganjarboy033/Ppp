package com.mori.downloader.ui.screens.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.audio.ExportAudioFormat
import com.mori.downloader.data.tools.ProcessedToolResult
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.components.formatBytes
import com.mori.downloader.ui.theme.MoriSuccess
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoCompressorPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.onVideoPickedForCompression(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("1. Pilih Video", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                modifier = Modifier.fillMaxWidth().testTag("vc_pick_video_btn"),
            ) {
                Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.vcFile?.name ?: "Pilih Berkas Video")
            }
            state.vcMeta?.let { meta ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${meta.width}×${meta.height} • ${meta.durationSec.toInt()} dtk • ${formatBytes(meta.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.vcFile != null) {
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("2. Preset Kompresi", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low" to "Kualitas Tinggi", "medium" to "Seimbang", "high" to "Ukuran Kecil", "custom" to "Kustom").forEach { (id, label) ->
                        FilterChip(
                            selected = state.vcLevel == id,
                            onClick = { viewModel.updateVcSettings(level = id) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("vc_preset_$id"),
                        )
                    }
                }

                if (state.vcLevel == "custom") {
                    Spacer(Modifier.height(10.dp))
                    Text("Skala Resolusi: ${(state.vcCustomScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = state.vcCustomScale,
                        onValueChange = { viewModel.updateVcSettings(scale = it) },
                        valueRange = 0.25f..1.0f,
                    )
                    Text("Bitrate: ${String.format("%.1f", state.vcCustomBitrate / 1_000_000f)} Mbps", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = state.vcCustomBitrate.toFloat(),
                        onValueChange = { viewModel.updateVcSettings(bitrate = it.roundToInt()) },
                        valueRange = 500_000f..8_000_000f,
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Hapus Trek Audio (Bisu)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.vcMuteAudio,
                        onCheckedChange = { viewModel.updateVcSettings(muteAudio = it) },
                        modifier = Modifier.testTag("vc_mute_switch"),
                    )
                }

                state.currentVideoEstimate(viewModel.mediaEngine)?.let { est ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Perkiraan hasil: ~${formatBytes(est.estimatedBytes)} (${est.percentReduction}% lebih hemat)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.runVideoCompression() },
                    enabled = !state.vcRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vc_compress_btn"),
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.vcRunning) "Mengompres ${state.vcProgress}%…" else "Kompres Video")
                }

                if (state.vcRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.vcProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        state.vcResult?.let { res ->
            ToolOutputResultCard(
                result = res,
                savedPath = state.vcSavedPath,
                onSave = { viewModel.saveVcOutput() },
                testTag = "vc_save_btn",
            )
        }
    }
}

@Composable
fun AudioExtractorPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.onVideoPickedForAudio(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Ekstrak Audio dari Video", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                modifier = Modifier.fillMaxWidth().testTag("ae_pick_video_btn"),
            ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.aeFile?.name ?: "Pilih Berkas Video")
            }
            state.aeFile?.let { f ->
                Spacer(Modifier.height(8.dp))
                Text("Ukuran sumber: ${formatBytes(f.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.runAudioExtraction() },
                    enabled = !state.aeRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ae_extract_btn"),
                ) {
                    Text(if (state.aeRunning) "Mengekstrak ${state.aeProgress}%…" else "Ekstrak Audio M4A")
                }
                if (state.aeRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { state.aeProgress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        state.aeResult?.let { res ->
            ToolOutputResultCard(
                result = res,
                savedPath = state.aeSavedPath,
                onSave = { viewModel.saveAeOutput() },
                testTag = "ae_save_btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FpsConverterPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.onVideoPickedForFps(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Pilih Video Sumber", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                modifier = Modifier.fillMaxWidth().testTag("fps_pick_video_btn"),
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.fpsFile?.name ?: "Pilih Berkas Video")
            }
            state.fpsMeta?.let { m ->
                Spacer(Modifier.height(6.dp))
                Text("${m.width}×${m.height} • ${m.durationSec.toInt()} dtk • ${formatBytes(m.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (state.fpsFile != null) {
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Target Laju Bingkai: ${state.fpsTarget} FPS", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 24, 30, 60).forEach { fps ->
                        FilterChip(
                            selected = state.fpsTarget == fps,
                            onClick = { viewModel.setTargetFps(fps) },
                            label = { Text("$fps FPS") },
                            modifier = Modifier.testTag("fps_preset_$fps"),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Slider(
                    value = state.fpsTarget.toFloat(),
                    onValueChange = { viewModel.setTargetFps(it.roundToInt()) },
                    valueRange = 1f..120f,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.runFpsConversion() },
                    enabled = !state.fpsRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fps_convert_btn"),
                ) {
                    Text(if (state.fpsRunning) "Mengonversi ${state.fpsProgress}%…" else "Konversi Frame Rate")
                }
                if (state.fpsRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { state.fpsProgress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        state.fpsResult?.let { res ->
            ToolOutputResultCard(
                result = res,
                savedPath = state.fpsSavedPath,
                onSave = { viewModel.saveFpsOutput() },
                testTag = "fps_save_btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageConverterPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.onImagePickedForConversion(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Pilih Gambar", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth().testTag("ic_pick_image_btn"),
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.icFile?.name ?: "Pilih Berkas Gambar")
            }
            state.icFile?.let {
                Spacer(Modifier.height(6.dp))
                Text("Ukuran asli: ${formatBytes(it.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (state.icFile != null) {
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Format Keluaran", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("jpeg" to "JPEG", "png" to "PNG", "webp" to "WebP").forEach { (id, label) ->
                        FilterChip(
                            selected = state.icFormat == id,
                            onClick = { viewModel.updateIcSettings(format = id) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("ic_format_$id"),
                        )
                    }
                }
                if (state.icFormat != "png") {
                    Spacer(Modifier.height(8.dp))
                    Text("Kualitas: ${state.icQuality}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = state.icQuality.toFloat(),
                        onValueChange = { viewModel.updateIcSettings(quality = it.roundToInt()) },
                        valueRange = 10f..100f,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Skala Dimensi", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.25f to "25%", 0.5f to "50%", 0.75f to "75%", 1.0f to "100%").forEach { (sc, label) ->
                        FilterChip(
                            selected = state.icScale == sc,
                            onClick = { viewModel.updateIcSettings(scale = sc) },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.runImageConversion() },
                    enabled = !state.icRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ic_convert_btn"),
                ) {
                    Text(if (state.icRunning) "Mengonversi…" else "Konversi Gambar")
                }
                if (state.icRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        state.icResult?.let { res ->
            ToolOutputResultCard(
                result = res,
                savedPath = state.icSavedPath,
                onSave = { viewModel.saveIcOutput() },
                testTag = "ic_save_btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfCompressorPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.onPdfPicked(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("Pilih Dokumen PDF", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth().testTag("pdf_pick_btn"),
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.pdfFile?.name ?: "Pilih Berkas PDF")
            }
            state.pdfFile?.let {
                Spacer(Modifier.height(6.dp))
                Text("Ukuran asli: ${formatBytes(it.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (state.pdfFile != null) {
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Tingkat Kompresi", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low" to "Ringan", "medium" to "Seimbang", "high" to "Maksimal").forEach { (id, label) ->
                        FilterChip(
                            selected = state.pdfLevel == id,
                            onClick = { viewModel.setPdfLevel(id) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("pdf_level_$id"),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.runPdfCompression() },
                    enabled = !state.pdfRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pdf_compress_btn"),
                ) {
                    Text(if (state.pdfRunning) state.pdfProgressText.ifBlank { "Mengompres…" } else "Kompres PDF")
                }
                if (state.pdfRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        state.pdfResult?.let { res ->
            ToolOutputResultCard(
                result = res,
                savedPath = state.pdfSavedPath,
                onSave = { viewModel.savePdfOutput() },
                testTag = "pdf_save_btn",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixToolsStudioPanel(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.onAudioPickedForMixTools(uri) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AlisaCard(modifier = Modifier.fillMaxWidth()) {
            Text("1. Pilih Lagu / Berkas Audio", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                modifier = Modifier.fillMaxWidth().testTag("mx_pick_audio_btn"),
            ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.mxFile?.name ?: "Pilih Audio (MP3 / M4A / WAV)")
            }
            state.mxFile?.let { f ->
                Spacer(Modifier.height(6.dp))
                Text("Ukuran berkas: ${formatBytes(f.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.mxAnalyzing) {
                Spacer(Modifier.height(8.dp))
                Text("Mendeteksi BPM & tangga nada…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            } else state.mxAnalysis?.let { info ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                ) {
                    Text(
                        text = "Analisis Musik: ${info.bpm} BPM • Nada ${info.key}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (state.mxFile != null) {
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Text("2. Preset Efek MixTools & 8D", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "slowed_reverb" to "Slowed + Reverb",
                        "8d_klasik" to "8D Klasik",
                        "nightcore" to "Nightcore",
                        "custom" to "Kustom",
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = state.mxPreset == id,
                            onClick = { viewModel.applyMixToolsPreset(id) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("mx_preset_$id"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Kecepatan Tempo: ${state.mxSpeedPercent}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = state.mxSpeedPercent.toFloat(),
                    onValueChange = { viewModel.updateMixToolsConfig(speedPercent = it.roundToInt()) },
                    valueRange = 60f..140f,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pertahankan Nada Asli (Keep Pitch)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.mxKeepPitch,
                        onCheckedChange = { viewModel.updateMixToolsConfig(keepPitch = it) },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Aktifkan Reverb Ruang", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.mxReverbEnabled,
                        onCheckedChange = { viewModel.updateMixToolsConfig(reverbEnabled = it) },
                    )
                }

                if (state.mxReverbEnabled) {
                    Text("Intensitas Reverb (Wet): ${(state.mxReverbWet * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.mxReverbWet,
                        onValueChange = { viewModel.updateMixToolsConfig(reverbWet = it) },
                        valueRange = 0f..1f,
                    )
                    Text("Ukuran Ruangan: ${(state.mxReverbRoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.mxReverbRoom,
                        onValueChange = { viewModel.updateMixToolsConfig(reverbRoom = it) },
                        valueRange = 0f..1f,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Orbit Spasial 8D (Headset)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.mx8dEnabled,
                        onCheckedChange = { viewModel.updateMixToolsConfig(is8dEnabled = it) },
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text("Format Ekspor", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportAudioFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = state.mxFormat == fmt,
                            onClick = { viewModel.updateMixToolsConfig(format = fmt) },
                            label = { Text(fmt.label) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.runMixToolsExport() },
                    enabled = !state.mxRunning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mx_render_btn"),
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.mxRunning) "Merender DSP ${state.mxProgress}%…" else "Render & Simpan ke Music/Alisa")
                }

                if (state.mxRunning) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (state.mxProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        state.mxResult?.let { res ->
            AlisaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MoriSuccess)
                    Spacer(Modifier.width(8.dp))
                    Text("Hasil Remix Siap!", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(res.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("${res.displayPath} • ${formatBytes(res.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.playMixToolsResult() },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mx_play_result_btn"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Putar di Pemutar Penuh")
                }
            }
        }
    }
}

@Composable
private fun ToolOutputResultCard(
    result: ProcessedToolResult,
    savedPath: String?,
    onSave: () -> Unit,
    testTag: String,
) {
    val diffPct = if (result.originalSize > 0L) {
        (((result.originalSize - result.outputSize) * 100) / result.originalSize).toInt()
    } else 0
    AlisaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MoriSuccess)
            Spacer(Modifier.width(8.dp))
            Text("Siap Disimpan", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = result.summaryText,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "${formatBytes(result.originalSize)} → ${formatBytes(result.outputSize)} (${if (diffPct >= 0) "-$diffPct%" else "+${-diffPct}%"})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (savedPath != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FileOpen, contentDescription = null, tint = MoriSuccess, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tersimpan: $savedPath", style = MaterialTheme.typography.bodySmall, color = MoriSuccess)
            }
        } else {
            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag(testTag),
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Simpan ke Perangkat")
            }
        }
    }
}
