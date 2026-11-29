package com.mori.downloader.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.LiveBgShape
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private class BgParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var angle: Float,
    var spin: Float,
    var alpha: Float,
)

@Composable
fun LiveBackgroundCanvas(
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val activeSkin = LocalActiveSkin.current
    val bgPath = activeSkin.localBackgroundPath?.takeIf { File(it).exists() }

    Box(modifier = modifier.fillMaxSize()) {
        if (bgPath != null) {
            AsyncImage(
                model = File(bgPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = if (settings.darkMode) 0.72f else 0.78f))
            )
        }

        if (!settings.liveBgEnabled || settings.animSpeed.multiplier <= 0f) return@Box

        val isDark = settings.darkMode
        val baseInk = MaterialTheme.colorScheme.primary
        val secondaryInk = MaterialTheme.colorScheme.onBackground
        val brightness = settings.liveBgBrightness.coerceIn(0.2f, 2.0f)
        val speedFactor = settings.liveBgSpeed * settings.animSpeed.multiplier

        var pointerPos by remember { mutableStateOf<Offset?>(null) }
        var frameTick by remember { mutableLongStateOf(0L) }

        val particles = remember(settings.liveBgShape) {
            val count = when (settings.liveBgShape) {
                LiveBgShape.STARS -> 44
                LiveBgShape.WAVES -> 5
                LiveBgShape.BUBBLES -> 28
                LiveBgShape.PARTICLES -> 36
                LiveBgShape.SAKURA -> 26
                LiveBgShape.RAIN -> 55
                LiveBgShape.SNOW -> 42
                LiveBgShape.FIREFLIES -> 32
            }
            List(count) {
                BgParticle(
                    x = Random.nextFloat(),
                    y = Random.nextFloat(),
                    vx = (Random.nextFloat() - 0.5f) * 0.0012f,
                    vy = when (settings.liveBgShape) {
                        LiveBgShape.BUBBLES -> -(0.0005f + Random.nextFloat() * 0.0012f)
                        LiveBgShape.SAKURA -> 0.0007f + Random.nextFloat() * 0.001f
                        LiveBgShape.RAIN -> 0.005f + Random.nextFloat() * 0.004f
                        LiveBgShape.SNOW -> 0.0006f + Random.nextFloat() * 0.001f
                        else -> (Random.nextFloat() - 0.5f) * 0.0012f
                    },
                    radius = 2f + Random.nextFloat() * 6f,
                    angle = Random.nextFloat() * 360f,
                    spin = (Random.nextFloat() - 0.5f) * 1.8f,
                    alpha = 0.25f + Random.nextFloat() * 0.55f,
                )
            }
        }

        LaunchedEffect(settings.liveBgShape, speedFactor) {
            while (true) {
                withFrameNanos { time ->
                    frameTick = time
                    val dt = speedFactor.coerceIn(0.1f, 3f)
                    for (p in particles) {
                        p.x += p.vx * dt
                        p.y += p.vy * dt
                        p.angle += p.spin * dt
                        if (p.x < -0.05f) p.x = 1.05f
                        if (p.x > 1.05f) p.x = -0.05f
                        if (p.y < -0.05f) p.y = 1.05f
                        if (p.y > 1.05f) p.y = -0.05f
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull()
                            pointerPos = if (change != null && change.pressed) change.position else null
                        }
                    }
                }
        ) {
            val touch = frameTick
            if (touch == Long.MIN_VALUE) return@Canvas
            val w = size.width
            val h = size.height
            val ptr = pointerPos
            val baseAlpha = (if (isDark) 0.18f else 0.14f) * brightness

            when (settings.liveBgShape) {
                LiveBgShape.STARS -> {
                    val points = particles.map { p ->
                        var px = p.x * w
                        var py = p.y * h
                        ptr?.let { t ->
                            val dx = px - t.x
                            val dy = py - t.y
                            val dist = sqrt(dx * dx + dy * dy)
                            if (dist in 1f..180f) {
                                px += (dx / dist) * (180f - dist) * 0.22f
                                py += (dy / dist) * (180f - dist) * 0.22f
                            }
                        }
                        Offset(px, py) to p
                    }
                    for (i in points.indices) {
                        val (posA, pA) = points[i]
                        drawCircle(
                            color = baseInk.copy(alpha = (pA.alpha * baseAlpha * 1.4f).coerceIn(0.02f, 0.55f)),
                            radius = pA.radius * 0.55f,
                            center = posA,
                        )
                        for (j in i + 1 until points.size) {
                            val posB = points[j].first
                            val dx = posA.x - posB.x
                            val dy = posA.y - posB.y
                            val distSq = dx * dx + dy * dy
                            if (distSq < 155f * 155f) {
                                val lineAlpha = (1f - sqrt(distSq) / 155f) * baseAlpha * 0.85f
                                drawLine(
                                    color = secondaryInk.copy(alpha = lineAlpha.coerceIn(0.01f, 0.30f)),
                                    start = posA,
                                    end = posB,
                                    strokeWidth = 1.1f,
                                )
                            }
                        }
                    }
                }

                LiveBgShape.WAVES -> {
                    val tSec = (frameTick / 1_000_000_000.0) * speedFactor
                    for (waveIdx in 0 until 4) {
                        val path = Path()
                        val yBase = h * (0.28f + waveIdx * 0.18f)
                        val amp = 26f + waveIdx * 10f
                        path.moveTo(0f, yBase)
                        var x = 0f
                        while (x <= w + 24f) {
                            val y = yBase + sin(x * 0.008f + tSec.toFloat() * (0.9f + waveIdx * 0.2f) + waveIdx) * amp
                            path.lineTo(x, y)
                            x += 24f
                        }
                        drawPath(
                            path = path,
                            color = baseInk.copy(alpha = (baseAlpha * 0.9f).coerceIn(0.02f, 0.35f)),
                            style = Stroke(width = 2.2f),
                        )
                    }
                }

                LiveBgShape.BUBBLES -> {
                    particles.forEach { p ->
                        val center = Offset(p.x * w, p.y * h)
                        drawCircle(
                            color = baseInk.copy(alpha = (p.alpha * baseAlpha).coerceIn(0.02f, 0.4f)),
                            radius = p.radius * 3.0f,
                            center = center,
                            style = Stroke(width = 1.6f),
                        )
                    }
                }

                LiveBgShape.PARTICLES -> {
                    particles.forEach { p ->
                        drawCircle(
                            color = baseInk.copy(alpha = (p.alpha * baseAlpha * 1.2f).coerceIn(0.02f, 0.45f)),
                            radius = p.radius * 1.1f,
                            center = Offset(p.x * w, p.y * h),
                        )
                    }
                }

                LiveBgShape.SAKURA -> {
                    val petalColor = if (isDark) Color(0xFFF9A8D4) else Color(0xFFEC4899)
                    particles.forEach { p ->
                        val cx = p.x * w
                        val cy = p.y * h
                        rotate(p.angle, pivot = Offset(cx, cy)) {
                            drawOval(
                                color = petalColor.copy(alpha = (p.alpha * baseAlpha * 1.6f).coerceIn(0.05f, 0.52f)),
                                topLeft = Offset(cx - p.radius, cy - p.radius * 0.55f),
                                size = androidx.compose.ui.geometry.Size(p.radius * 2f, p.radius * 1.1f),
                            )
                        }
                    }
                }

                LiveBgShape.RAIN -> {
                    particles.forEach { p ->
                        val sx = p.x * w
                        val sy = p.y * h
                        drawLine(
                            color = secondaryInk.copy(alpha = (p.alpha * baseAlpha).coerceIn(0.03f, 0.38f)),
                            start = Offset(sx, sy),
                            end = Offset(sx - 5f, sy + 18f + p.radius * 2f),
                            strokeWidth = 1.4f,
                        )
                    }
                }

                LiveBgShape.SNOW -> {
                    particles.forEach { p ->
                        val sway = sin((p.angle * PI / 180.0)).toFloat() * 14f
                        drawCircle(
                            color = secondaryInk.copy(alpha = (p.alpha * baseAlpha * 1.4f).coerceIn(0.03f, 0.5f)),
                            radius = p.radius * 0.7f,
                            center = Offset(p.x * w + sway, p.y * h),
                        )
                    }
                }

                LiveBgShape.FIREFLIES -> {
                    val glow = if (isDark) Color(0xFFFDE047) else Color(0xFFD97706)
                    val tSec = (frameTick / 1_000_000_000.0).toFloat()
                    particles.forEachIndexed { idx, p ->
                        val pulse = 0.5f + 0.5f * cos(tSec * 2.2f + idx)
                        val cx = p.x * w
                        val cy = p.y * h
                        drawCircle(
                            color = glow.copy(alpha = (pulse * baseAlpha * 0.8f).coerceIn(0.02f, 0.3f)),
                            radius = p.radius * 3.2f,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = glow.copy(alpha = (pulse * baseAlpha * 1.8f).coerceIn(0.05f, 0.7f)),
                            radius = p.radius * 0.75f,
                            center = Offset(cx, cy),
                        )
                    }
                }
            }
        }
    }
}
