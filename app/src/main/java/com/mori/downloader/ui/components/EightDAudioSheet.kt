package com.mori.downloader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mori.downloader.data.audio.BUILTIN_PRESETS
import com.mori.downloader.data.audio.EQ_PRESETS
import com.mori.downloader.data.audio.MixerRepository
import com.mori.downloader.data.audio.Movement
import com.mori.downloader.data.audio.PathLib

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EightDAudioSheet(
    modifier: Modifier = Modifier,
) {
    val mixer by MixerRepository.settings.collectAsStateWithLifecycle()
    val frame by MixerRepository.frame.collectAsStateWithLifecycle()
    val activePreset by MixerRepository.activePresetId.collectAsStateWithLifecycle()

    val orbitPoints = remember(
        mixer.pathId,
        mixer.customRaw,
        mixer.smoothLevel,
        mixer.lissajousFreqX,
        mixer.lissajousFreqZ,
        mixer.lissajousPhase,
    ) {
        PathLib.resolve(
            pathId = mixer.pathId,
            customRaw = mixer.customRaw,
            smoothLevel = mixer.smoothLevel,
            fx = mixer.lissajousFreqX,
            fz = mixer.lissajousFreqZ,
            phase = mixer.lissajousPhase,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Live 8D Orbit Radar
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Studio Orbit Audio 8D", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (mixer.enabled) "Pemrosesan 8D Aktif • ${mixer.rotationSeconds.toInt()} dtk/putaran" else "Audio 8D Nonaktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Switch(
                    checked = mixer.enabled,
                    onCheckedChange = { MixerRepository.setEightDEnabled(it) },
                    modifier = Modifier.testTag("eightd_enable_switch"),
                )
            }

            Spacer(Modifier.height(10.dp))

            val primary = MaterialTheme.colorScheme.primary
            val accent = MaterialTheme.colorScheme.tertiary
            val outlineColor = MaterialTheme.colorScheme.outline
            val onSurfaceColor = MaterialTheme.colorScheme.onSurface

            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, outlineColor),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = { MixerRepository.override = null },
                                    onDragCancel = { MixerRepository.override = null },
                                ) { change, _ ->
                                    change.consume()
                                    val nx = ((change.position.x / size.width.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1.2f, 1.2f)
                                    val nz = ((change.position.y / size.height.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1.2f, 1.2f)
                                    MixerRepository.override = floatArrayOf(nx, nz)
                                }
                            }
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = minOf(cx, cy) * 0.78f

                        drawCircle(color = outlineColor, radius = r, center = Offset(cx, cy), style = Stroke(width = 2f))
                        drawCircle(color = outlineColor, radius = r * 0.5f, center = Offset(cx, cy), style = Stroke(width = 1.5f))

                        // Orbit path
                        if (orbitPoints.size >= 4) {
                            val p = Path()
                            val n = orbitPoints.size / 2
                            for (i in 0 until n) {
                                val px = cx + orbitPoints[2 * i] * r
                                val py = cy + orbitPoints[2 * i + 1] * r
                                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                            }
                            p.close()
                            drawPath(path = p, color = accent.copy(alpha = 0.45f), style = Stroke(width = 3f))
                        }

                        // Center listener head
                        drawCircle(
                            color = onSurfaceColor.copy(alpha = 0.85f),
                            radius = 12f + frame.bassEnergy * 8f,
                            center = Offset(cx, cy),
                        )

                        // Moving spatial audio source dot
                        val dotX = cx + frame.x * r
                        val dotY = cy + frame.z * r
                        drawCircle(
                            color = primary.copy(alpha = 0.25f),
                            radius = 28f,
                            center = Offset(dotX, dotY),
                        )
                        drawCircle(
                            color = primary,
                            radius = 13f,
                            center = Offset(dotX, dotY),
                        )
                    }

                    Text(
                        text = "Seret bebas titik orbit di atas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
                    )
                }
            }
        }

        // 2. Preset Cepat
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Text("Preset Cepat 8D & Efek", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BUILTIN_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset.id && mixer.enabled,
                        onClick = { MixerRepository.applyPresetById(preset.id) },
                        label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        // 3. Jalur Orbit & Parameter Spasial
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Text("Jalur Gerak Spasial", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PathLib.builtin.forEach { b ->
                    FilterChip(
                        selected = mixer.pathId == b.id,
                        onClick = { MixerRepository.updateMixer { it.copy(enabled = true, pathId = b.id) } },
                        label = { Text(b.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Arah Gerakan", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Movement.entries.forEach { m ->
                    FilterChip(
                        selected = mixer.movement == m,
                        onClick = { MixerRepository.updateMixer { it.copy(movement = m) } },
                        label = { Text(m.label) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Kecepatan Putaran: ${"%.1f".format(mixer.rotationSeconds)} detik", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = mixer.rotationSeconds,
                onValueChange = { sec ->
                    val safe = sec.coerceIn(2f, 30f)
                    MixerRepository.updateMixer { it.copy(rotationSeconds = safe, orbitSpeedHz = 1f / safe) }
                },
                valueRange = 2f..30f,
            )

            Text("Lebar Stereo 8D: ${(mixer.width * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = mixer.width,
                onValueChange = { w -> MixerRepository.updateMixer { it.copy(width = w) } },
                valueRange = 0f..1.8f,
            )

            Text("Dorongan Sub-Bass: ${(mixer.bassDb).toInt()} dB", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = mixer.bassDb,
                onValueChange = { b -> MixerRepository.updateMixer { it.copy(bassDb = b, enabled = true) } },
                valueRange = 0f..14f,
            )
        }

        // 4. Equalizer 10-Band Presets
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Text("Equalizer 10-Band", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EQ_PRESETS.forEach { eqPreset ->
                    FilterChip(
                        selected = mixer.eq == eqPreset.gains,
                        onClick = {
                            MixerRepository.updateMixer { it.copy(enabled = true, eq = eqPreset.gains) }
                        },
                        label = { Text(eqPreset.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
    }
}
