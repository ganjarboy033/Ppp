package com.mori.downloader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mori.downloader.data.audio.MixerRepository
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixToolsFxSheet(
    onSetSleepTimer: (minutes: Int, endOfTrack: Boolean) -> Unit,
    onCancelSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fx by MixerRepository.mixToolsFx.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Speed FX Card
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Speed FX (Tempo & Pitch)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${fx.speedPercent}% • ${fx.modeLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kunci Nada", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = fx.keepPitch,
                        onCheckedChange = { MixerRepository.updateMixToolsSpeed(fx.speedPercent, it) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Slider(
                value = fx.speedPercent.toFloat(),
                onValueChange = { MixerRepository.updateMixToolsSpeed(it.roundToInt(), fx.keepPitch) },
                valueRange = 60f..140f,
                modifier = Modifier.testTag("mixtools_speed_slider"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(82 to "Slowed (82%)", 100 to "Normal (100%)", 125 to "SpeedUp (125%)").forEach { (pct, lbl) ->
                    FilterChip(
                        selected = kotlin.math.abs(fx.speedPercent - pct) <= 2,
                        onClick = { MixerRepository.updateMixToolsSpeed(pct, fx.keepPitch) },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        // 2. Reverb FX 2D XY Pad
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Reverb FX • Pad XY Interaktif", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (fx.reverbEnabled) {
                            "Aktif • Wet ${(fx.reverbWet * 100).toInt()}% • Ruang ${(fx.reverbRoomSize * 100).toInt()}%"
                        } else {
                            "Nonaktif — ketuk sakelar atau geser pad"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = fx.reverbEnabled,
                    onCheckedChange = { MixerRepository.updateMixToolsReverb(enabled = it) },
                    modifier = Modifier.testTag("mixtools_reverb_switch"),
                )
            }

            Spacer(Modifier.height(10.dp))

            val primaryColor = MaterialTheme.colorScheme.primary
            val secondaryColor = MaterialTheme.colorScheme.tertiary
            val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .testTag("mixtools_xy_pad"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val wet = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val room = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    MixerRepository.updateMixToolsReverb(enabled = true, wet = wet, roomSize = room)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val wet = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val room = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    MixerRepository.updateMixToolsReverb(enabled = true, wet = wet, roomSize = room)
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        drawLine(
                            color = Color.Gray.copy(alpha = 0.35f),
                            start = Offset(w / 2f, 0f),
                            end = Offset(w / 2f, h),
                            pathEffect = dash,
                        )
                        drawLine(
                            color = Color.Gray.copy(alpha = 0.35f),
                            start = Offset(0f, h / 2f),
                            end = Offset(w, h / 2f),
                            pathEffect = dash,
                        )
                        val px = fx.reverbWet.coerceIn(0f, 1f) * w
                        val py = (1f - fx.reverbRoomSize.coerceIn(0f, 1f)) * h
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(primaryColor.copy(alpha = if (fx.reverbEnabled) 0.42f else 0.14f), Color.Transparent),
                                center = Offset(px, py),
                                radius = 72f,
                            ),
                            radius = 72f,
                            center = Offset(px, py),
                        )
                        drawCircle(
                            color = if (fx.reverbEnabled) primaryColor else secondaryColor,
                            radius = 16f,
                            center = Offset(px, py),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 16f,
                            center = Offset(px, py),
                            style = Stroke(width = 3f),
                        )
                    }

                    Text("Luas", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
                    Text("Rapat", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
                    Text("Dry", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterStart).padding(8.dp))
                    Text("Wet", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterEnd).padding(8.dp))
                }
            }
        }

        // 3. Sleep Timer Card
        MoriCard(modifier = Modifier.fillMaxWidth()) {
            val activeLabel = when {
                fx.sleepEndOfTrack -> "Berhenti di Akhir Lagu"
                fx.sleepRemainingSec > 0 -> "Sisa ${fx.sleepRemainingSec / 60}m ${fx.sleepRemainingSec % 60}d (fade-out)"
                else -> "Mati"
            }
            Text("Pengatur Waktu Tidur (Sleep Timer)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(activeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = !fx.sleepEndOfTrack && fx.sleepRemainingSec == 0,
                    onClick = onCancelSleepTimer,
                    label = { Text("Mati") },
                )
                listOf(10, 15, 30, 45).forEach { mins ->
                    FilterChip(
                        selected = !fx.sleepEndOfTrack && fx.sleepTimerMinutes == mins && fx.sleepRemainingSec > 0,
                        onClick = { onSetSleepTimer(mins, false) },
                        label = { Text("$mins Menit") },
                    )
                }
                FilterChip(
                    selected = fx.sleepEndOfTrack,
                    onClick = { onSetSleepTimer(0, true) },
                    label = { Text("Akhir Lagu") },
                )
            }
        }

        OutlinedButton(
            onClick = { MixerRepository.resetAllFx() },
            modifier = Modifier.fillMaxWidth().testTag("mixtools_reset_btn"),
        ) {
            Text("Reset Semua Efek ke Normal")
        }
    }
}
