package com.mori.downloader.data.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

object MixerRepository {
    private const val PREF_NAME = "alisa_mixer_prefs"
    private const val KEY_MIXER = "mixer_settings_json"
    private const val KEY_PRESET = "active_preset_id"

    val settings = MutableStateFlow(MixerSettings())
    val mixToolsFx = MutableStateFlow(MixToolsFxState())
    val activePresetId = MutableStateFlow("normal")
    val frame = MutableStateFlow(PanFrame())
    val sleepVolumeMultiplier = MutableStateFlow(1f)
    val replayGainEnabled = MutableStateFlow(false)

    @Volatile
    var override: FloatArray? = null

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs = sp
        sp.getString(KEY_MIXER, null)?.let { raw ->
            runCatching {
                val parsed = MixerSettings.fromJson(JSONObject(raw))
                settings.value = parsed
                mixToolsFx.value = mixToolsFx.value.copy(
                    speedPercent = (parsed.tempo * 100f).toInt().coerceIn(60, 140),
                    keepPitch = parsed.keepPitch,
                    reverbEnabled = parsed.enabled && parsed.reverbMix > 0.02f,
                    reverbWet = (parsed.reverbMix / 0.72f).coerceIn(0f, 1f),
                    reverbRoomSize = ((parsed.reverbDecay - 0.5f) / 6.0f).coerceIn(0f, 1f),
                )
            }
        }
        sp.getString(KEY_PRESET, null)?.let { activePresetId.value = it }
    }

    fun updateMixer(transform: (MixerSettings) -> MixerSettings) {
        val next = transform(settings.value)
        settings.value = next
        persist(next, activePresetId.value)
    }

    fun applyPresetById(id: String) {
        val preset = BUILTIN_PRESETS.firstOrNull { it.id == id } ?: return
        val built = preset.build()
        settings.value = built
        activePresetId.value = id
        mixToolsFx.value = mixToolsFx.value.copy(
            speedPercent = (built.tempo * 100f).toInt().coerceIn(60, 140),
            keepPitch = built.keepPitch,
            reverbEnabled = built.reverbMix > 0.02f,
            reverbWet = (built.reverbMix / 0.72f).coerceIn(0f, 1f),
            reverbRoomSize = ((built.reverbDecay - 0.5f) / 6.0f).coerceIn(0f, 1f),
        )
        persist(built, id)
    }

    fun setEightDEnabled(enabled: Boolean) {
        updateMixer { cur ->
            val fx = mixToolsFx.value
            val minReverb = if (fx.reverbEnabled) (0.08f + fx.reverbWet * 0.64f) else 0f
            cur.copy(
                enabled = enabled || fx.reverbEnabled,
                width = if (enabled) cur.width.coerceAtLeast(1f) else if (fx.reverbEnabled) 0f else cur.width,
                reverbMix = if (fx.reverbEnabled) minReverb else if (enabled) cur.reverbMix else 0f,
            )
        }
    }

    fun updateMixToolsSpeed(percent: Int, keepPitch: Boolean = mixToolsFx.value.keepPitch) {
        val clamped = percent.coerceIn(60, 140)
        mixToolsFx.value = mixToolsFx.value.copy(speedPercent = clamped, keepPitch = keepPitch)
        updateMixer { it.copy(tempo = clamped / 100f, keepPitch = keepPitch) }
    }

    fun updateMixToolsReverb(
        enabled: Boolean = mixToolsFx.value.reverbEnabled,
        wet: Float = mixToolsFx.value.reverbWet,
        roomSize: Float = mixToolsFx.value.reverbRoomSize,
    ) {
        val cWet = wet.coerceIn(0f, 1f)
        val cRoom = roomSize.coerceIn(0f, 1f)
        mixToolsFx.value = mixToolsFx.value.copy(
            reverbEnabled = enabled,
            reverbWet = cWet,
            reverbRoomSize = cRoom,
        )
        val decay = 0.5f + cRoom * 6.0f
        val mix = if (enabled) (0.08f + cWet * 0.64f) else 0f
        val roomPreset = when {
            cRoom < 0.25f -> "studio"
            cRoom < 0.55f -> "custom"
            cRoom < 0.80f -> "hall"
            else -> "cathedral"
        }
        val current8d = settings.value.enabled && settings.value.width > 0.05f
        updateMixer { cur ->
            cur.copy(
                enabled = enabled || current8d,
                width = if (current8d) cur.width else 0f,
                reverbMix = mix,
                reverbDecay = decay,
                roomPresetId = roomPreset,
            )
        }
    }

    fun resetAllFx() {
        mixToolsFx.value = MixToolsFxState()
        val clean = MixerSettings(enabled = false)
        settings.value = clean
        activePresetId.value = "normal"
        persist(clean, "normal")
    }

    private fun persist(mixer: MixerSettings, presetId: String) {
        prefs?.edit()
            ?.putString(KEY_MIXER, mixer.toJson().toString())
            ?.putString(KEY_PRESET, presetId)
            ?.apply()
    }
}
