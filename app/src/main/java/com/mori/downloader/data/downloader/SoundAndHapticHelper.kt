package com.mori.downloader.data.downloader

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.mori.downloader.data.model.SoundPackPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundAndHapticHelper(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.Default)

    fun triggerHaptic(enabled: Boolean, heavy: Boolean = false) {
        if (!enabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        if (heavy) 32L else 14L,
                        if (heavy) 160 else 80,
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (heavy) 30L else 15L)
            }
        }
    }

    fun playCompletionSound(enabled: Boolean, pack: SoundPackPreset) {
        if (!enabled) return
        scope.launch {
            runCatching {
                when (pack) {
                    SoundPackPreset.CHIME -> playNotes(listOf(587.33 to 0.14, 880.0 to 0.24))
                    SoundPackPreset.DROPLET -> playNotes(listOf(660.0 to 0.08, 1046.5 to 0.14))
                    SoundPackPreset.POP -> playNotes(listOf(440.0 to 0.06, 659.25 to 0.09))
                    SoundPackPreset.ZEN -> playNotes(listOf(528.0 to 0.36))
                }
            }
        }
    }

    private fun playNotes(notes: List<Pair<Double, Double>>) {
        val sampleRate = 22050
        val totalSamples = notes.sumOf { (it.second * sampleRate).toInt() }
        val pcm = ShortArray(totalSamples)
        var cursor = 0
        for ((freq, durSec) in notes) {
            val count = (durSec * sampleRate).toInt()
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 8.0) * (if (i < 120) i / 120.0 else 1.0)
                val sample = sin(2.0 * PI * freq * t) * env * 0.35
                pcm[cursor++] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        Thread.sleep((totalSamples * 1000L) / sampleRate + 60L)
        track.release()
    }
}
