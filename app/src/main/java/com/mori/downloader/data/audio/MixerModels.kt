package com.mori.downloader.data.audio

import org.json.JSONArray
import org.json.JSONObject

data class Pt(val x: Float, val z: Float)

enum class Movement(val id: String, val label: String) {
    LOOP("loop", "Putar"),
    PINGPONG("pingpong", "Bolak-balik"),
    RANDOM("random", "Acak");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: LOOP
    }
}

data class PanFrame(
    val x: Float = 0f,
    val z: Float = 0f,
    val progress: Float = 0f,
    val bassEnergy: Float = 0f,
    val spectrum: List<Float> = List(24) { 0f },
)

data class TrackAnalysis(
    val bpm: Int = 120,
    val key: String = "C Mayor",
)

data class MixToolsFxState(
    val speedPercent: Int = 100,       // 60..140 (%): <92 Slowed, 92..108 Normal, >108 SpeedUp
    val keepPitch: Boolean = false,    // false = natural slowed/nightcore vinyl feel
    val reverbEnabled: Boolean = false,
    val reverbWet: Float = 0.35f,      // X-axis XY Pad: 0f (Dry) .. 1f (Wet)
    val reverbRoomSize: Float = 0.55f, // Y-axis XY Pad: 0f (Rapat) .. 1f (Luas)
    val sleepTimerMinutes: Int = 0,    // 0 = Mati
    val sleepRemainingSec: Int = 0,
    val sleepEndOfTrack: Boolean = false,
) {
    val modeLabel: String
        get() = when {
            speedPercent <= 90 -> "Slowed"
            speedPercent >= 110 -> "SpeedUp"
            else -> "Normal"
        }
}

data class MixerSettings(
    val enabled: Boolean = false,
    // Jalur 8D
    val pathId: String = "lingkaran",
    val customRaw: List<Pt> = emptyList(),
    val smoothLevel: Int = 4,
    val lissajousFreqX: Int = 3,
    val lissajousFreqZ: Int = 2,
    val lissajousPhase: Int = 90,
    val movement: Movement = Movement.LOOP,
    val clockwise: Boolean = true,
    val intervalMs: Float = 3000f,
    val rotationSeconds: Float = 10f,
    val orbitSpeedHz: Float = 0.1f,
    // Ruang & posisi
    val width: Float = 1f,
    val room: Float = 1f,
    val offsetX: Float = 0f,
    val offsetZ: Float = 0f,
    val transitionSeconds: Float = 0.8f,
    // Equalizer 10-Band & Remixer
    val eq: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val subBassPunch: Float = 0f,
    val vocalExciter: Float = 0f,
    val highpassHz: Float = 20f,
    val lowpassHz: Float = 20000f,
    val channelBalance: Float = 0f,
    val softLimiter: Boolean = true,
    val vocalIsolatorMode: Int = 0,
    // Karakter
    val drive: Float = 0f,
    val compressor: Float = 0f,
    // Gema, Room IR & Echo
    val roomPresetId: String = "custom",
    val customIrUri: String? = null,
    val customIrName: String? = null,
    val reverbMix: Float = 0.25f,
    val reverbDecay: Float = 2.5f,
    val echoMs: Float = 350f,
    val echoFeedback: Float = 0.3f,
    val echoMix: Float = 0f,
    // Tempo & nada
    val tempo: Float = 1f,
    val keepPitch: Boolean = true,
    val pitchSemitones: Float = 0f,
    // Efek fun
    val chorusOn: Boolean = false,
    val chorusRate: Float = 1.5f,
    val chorusDepth: Float = 0.5f,
    val tremoloOn: Boolean = false,
    val tremoloRate: Float = 4f,
    val tremoloDepth: Float = 0.6f,
    val wahOn: Boolean = false,
    val wahRate: Float = 1.2f,
    val wahDepth: Float = 0.7f,
    val phoneOn: Boolean = false,
    val volume: Float = 0.95f,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("pathId", pathId)
        put("customRaw", JSONArray().also { a ->
            customRaw.forEach { a.put(JSONArray().put(it.x.toDouble()).put(it.z.toDouble())) }
        })
        put("smoothLevel", smoothLevel)
        put("lissajousFreqX", lissajousFreqX)
        put("lissajousFreqZ", lissajousFreqZ)
        put("lissajousPhase", lissajousPhase)
        put("movement", movement.id)
        put("clockwise", clockwise)
        put("intervalMs", intervalMs.toDouble())
        put("rotationSeconds", rotationSeconds.toDouble())
        put("orbitSpeedHz", orbitSpeedHz.toDouble())
        put("width", width.toDouble())
        put("room", room.toDouble())
        put("offsetX", offsetX.toDouble())
        put("offsetZ", offsetZ.toDouble())
        put("transitionSeconds", transitionSeconds.toDouble())
        put("eq", JSONArray().also { a -> eq.forEach { a.put(it.toDouble()) } })
        put("preampDb", preampDb.toDouble())
        put("bassDb", bassDb.toDouble())
        put("subBassPunch", subBassPunch.toDouble())
        put("vocalExciter", vocalExciter.toDouble())
        put("highpassHz", highpassHz.toDouble())
        put("lowpassHz", lowpassHz.toDouble())
        put("channelBalance", channelBalance.toDouble())
        put("softLimiter", softLimiter)
        put("vocalIsolatorMode", vocalIsolatorMode)
        put("drive", drive.toDouble())
        put("compressor", compressor.toDouble())
        put("roomPresetId", roomPresetId)
        put("customIrUri", customIrUri ?: JSONObject.NULL)
        put("customIrName", customIrName ?: JSONObject.NULL)
        put("reverbMix", reverbMix.toDouble())
        put("reverbDecay", reverbDecay.toDouble())
        put("echoMs", echoMs.toDouble())
        put("echoFeedback", echoFeedback.toDouble())
        put("echoMix", echoMix.toDouble())
        put("tempo", tempo.toDouble())
        put("keepPitch", keepPitch)
        put("pitchSemitones", pitchSemitones.toDouble())
        put("chorusOn", chorusOn)
        put("chorusRate", chorusRate.toDouble())
        put("chorusDepth", chorusDepth.toDouble())
        put("tremoloOn", tremoloOn)
        put("tremoloRate", tremoloRate.toDouble())
        put("tremoloDepth", tremoloDepth.toDouble())
        put("wahOn", wahOn)
        put("wahRate", wahRate.toDouble())
        put("wahDepth", wahDepth.toDouble())
        put("phoneOn", phoneOn)
        put("volume", volume.toDouble())
    }

    companion object {
        fun fromJson(j: JSONObject): MixerSettings {
            val d = MixerSettings()
            fun f(k: String, def: Float) = if (j.has(k) && !j.isNull(k)) j.optDouble(k, def.toDouble()).toFloat() else def
            fun i(k: String, def: Int) = if (j.has(k) && !j.isNull(k)) j.optInt(k, def) else def
            fun b(k: String, def: Boolean) = if (j.has(k) && !j.isNull(k)) j.optBoolean(k, def) else def
            fun s(k: String): String? = if (j.has(k) && !j.isNull(k)) j.optString(k).takeIf { it.isNotBlank() } else null
            val eqArr = j.optJSONArray("eq")
            val eq = if (eqArr != null && eqArr.length() == 10) {
                List(10) { eqArr.optDouble(it, 0.0).toFloat().coerceIn(-15f, 15f) }
            } else d.eq
            val rawArr = j.optJSONArray("customRaw")
            val raw = if (rawArr != null) {
                List(rawArr.length()) { n ->
                    val p = rawArr.getJSONArray(n)
                    Pt(p.optDouble(0).toFloat(), p.optDouble(1).toFloat())
                }
            } else emptyList()
            val rotSec = f("rotationSeconds", d.rotationSeconds).coerceIn(0.66f, 60f)
            val hz = f("orbitSpeedHz", (1f / rotSec).coerceIn(0.02f, 1.5f))
            return MixerSettings(
                enabled = b("enabled", d.enabled),
                pathId = j.optString("pathId", d.pathId),
                customRaw = raw,
                smoothLevel = i("smoothLevel", d.smoothLevel),
                lissajousFreqX = i("lissajousFreqX", d.lissajousFreqX),
                lissajousFreqZ = i("lissajousFreqZ", d.lissajousFreqZ),
                lissajousPhase = i("lissajousPhase", d.lissajousPhase),
                movement = Movement.of(j.optString("movement", "loop")),
                clockwise = b("clockwise", d.clockwise),
                intervalMs = f("intervalMs", d.intervalMs),
                rotationSeconds = rotSec,
                orbitSpeedHz = hz,
                width = f("width", d.width).coerceIn(0f, 2f),
                room = f("room", d.room).coerceIn(0.2f, 3f),
                offsetX = f("offsetX", d.offsetX),
                offsetZ = f("offsetZ", d.offsetZ),
                transitionSeconds = f("transitionSeconds", d.transitionSeconds),
                eq = eq,
                preampDb = f("preampDb", d.preampDb).coerceIn(-12f, 12f),
                bassDb = f("bassDb", d.bassDb).coerceIn(0f, 15f),
                subBassPunch = f("subBassPunch", d.subBassPunch).coerceIn(0f, 1f),
                vocalExciter = f("vocalExciter", d.vocalExciter).coerceIn(0f, 1f),
                highpassHz = f("highpassHz", d.highpassHz),
                lowpassHz = f("lowpassHz", d.lowpassHz),
                channelBalance = f("channelBalance", d.channelBalance).coerceIn(-1f, 1f),
                softLimiter = b("softLimiter", d.softLimiter),
                vocalIsolatorMode = i("vocalIsolatorMode", d.vocalIsolatorMode).coerceIn(0, 3),
                drive = f("drive", d.drive),
                compressor = f("compressor", d.compressor),
                roomPresetId = j.optString("roomPresetId", d.roomPresetId),
                customIrUri = s("customIrUri"),
                customIrName = s("customIrName"),
                reverbMix = f("reverbMix", d.reverbMix),
                reverbDecay = f("reverbDecay", d.reverbDecay),
                echoMs = f("echoMs", d.echoMs),
                echoFeedback = f("echoFeedback", d.echoFeedback),
                echoMix = f("echoMix", d.echoMix),
                tempo = f("tempo", d.tempo).coerceIn(0.5f, 2.0f),
                keepPitch = b("keepPitch", d.keepPitch),
                pitchSemitones = f("pitchSemitones", d.pitchSemitones).coerceIn(-12f, 12f),
                chorusOn = b("chorusOn", d.chorusOn),
                chorusRate = f("chorusRate", d.chorusRate),
                chorusDepth = f("chorusDepth", d.chorusDepth),
                tremoloOn = b("tremoloOn", d.tremoloOn),
                tremoloRate = f("tremoloRate", d.tremoloRate),
                tremoloDepth = f("tremoloDepth", d.tremoloDepth),
                wahOn = b("wahOn", d.wahOn),
                wahRate = f("wahRate", d.wahRate),
                wahDepth = f("wahDepth", d.wahDepth),
                phoneOn = b("phoneOn", d.phoneOn),
                volume = f("volume", d.volume),
            )
        }
    }
}

val EQ_FREQUENCIES = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
val EQ_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

class EqPreset(val label: String, val gains: List<Float>)

val EQ_PRESETS = listOf(
    EqPreset("Datar", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    EqPreset("Bass", listOf(9f, 8f, 6f, 3f, 1f, 0f, 0f, 0f, 0f, 0f)),
    EqPreset("Elektro", listOf(7f, 6f, 2f, 0f, -2f, -1f, 2f, 4f, 6f, 6f)),
    EqPreset("Rock", listOf(6f, 5f, 2f, -1f, -2f, 0f, 3f, 4f, 5f, 5f)),
    EqPreset("Pop", listOf(-1f, 2f, 4f, 5f, 3f, 0f, -1f, -1f, 2f, 3f)),
    EqPreset("Vokal", listOf(-3f, -2f, -1f, 0f, 3f, 5f, 5f, 3f, 1f, -1f)),
    EqPreset("Jazz", listOf(3f, 2f, 1f, 2f, -2f, -2f, 0f, 2f, 3f, 4f)),
    EqPreset("Cerah", listOf(-4f, -3f, -2f, -1f, 0f, 2f, 4f, 6f, 7f, 7f)),
    EqPreset("Klasik", listOf(4f, 3f, 2f, 1f, 0f, 0f, -1f, -2f, -2f, -3f)),
)

data class RoomPreset(val id: String, val label: String, val decay: Float, val mix: Float, val dampingHz: Float)

val ROOM_PRESETS = listOf(
    RoomPreset("custom", "Standar", 2.5f, 0.25f, 18000f),
    RoomPreset("studio", "Studio", 0.9f, 0.16f, 14000f),
    RoomPreset("car", "Audio Mobil", 0.6f, 0.22f, 9500f),
    RoomPreset("hall", "Aula Konser", 3.4f, 0.36f, 12000f),
    RoomPreset("field", "Lapangan", 1.8f, 0.28f, 16000f),
    RoomPreset("cathedral", "Katedral", 6.2f, 0.48f, 8000f),
)

class BuiltinPreset(val id: String, val name: String, val description: String, val build: () -> MixerSettings)

val BUILTIN_PRESETS = listOf(
    BuiltinPreset("klasik", "Klasik 8D", "Lingkaran pelan dengan ruang gema lembut") {
        MixerSettings(enabled = true, pathId = "lingkaran", rotationSeconds = 10f, orbitSpeedHz = 0.1f, reverbMix = 0.25f, reverbDecay = 2.5f)
    },
    BuiltinPreset("bolak-balik", "Bolak-balik Kiri Kanan", "Arah berubah setiap 2 detik di jalur kiri ke kanan") {
        MixerSettings(enabled = true, pathId = "kiri-kanan", movement = Movement.PINGPONG, intervalMs = 2000f, rotationSeconds = 6f, orbitSpeedHz = 0.167f, reverbMix = 0.15f)
    },
    BuiltinPreset("angka-8", "Angka 8 Melayang", "Jalur angka 8 dengan gema panjang dan bass hangat") {
        MixerSettings(
            enabled = true, pathId = "angka-8", rotationSeconds = 14f, orbitSpeedHz = 0.071f,
            reverbMix = 0.4f, reverbDecay = 4.5f, roomPresetId = "hall", bassDb = 6f, subBassPunch = 0.35f,
            eq = listOf(5f, 4f, 2f, 0f, 0f, 0f, 0f, 1f, 2f, 2f)
        )
    },
    BuiltinPreset("slowed-reverb", "Slowed + Reverb", "Tempo santai 0.85x, nada hangat, dan gema Katedral luas") {
        MixerSettings(
            enabled = true, pathId = "lingkaran", rotationSeconds = 16f, orbitSpeedHz = 0.0625f,
            tempo = 0.85f, keepPitch = false, roomPresetId = "cathedral",
            reverbMix = 0.48f, reverbDecay = 6.0f, bassDb = 4f, lowpassHz = 12000f
        )
    },
    BuiltinPreset("nightcore", "Nightcore Boost", "Tempo cepat 1.25x dengan vokal jernih dan bass punch") {
        MixerSettings(
            enabled = true, pathId = "spiral", rotationSeconds = 6f, orbitSpeedHz = 0.167f,
            tempo = 1.25f, keepPitch = false, vocalExciter = 0.4f, subBassPunch = 0.4f,
            reverbMix = 0.15f, eq = listOf(4f, 3f, 1f, 0f, 1f, 2f, 3f, 4f, 5f, 4f)
        )
    },
    BuiltinPreset("lorong", "Lorong Gema", "Depan ke belakang dengan echo dan ruang luas") {
        MixerSettings(
            enabled = true, pathId = "depan-belakang", movement = Movement.PINGPONG, intervalMs = 4000f, rotationSeconds = 8f,
            reverbMix = 0.5f, reverbDecay = 6f, echoMs = 420f, echoFeedback = 0.45f, echoMix = 0.3f
        )
    },
    BuiltinPreset("malam", "Malam Hangat", "Elips pelan, bass tebal, nada lembut untuk TWS/Headset") {
        MixerSettings(
            enabled = true, pathId = "elips", rotationSeconds = 18f, bassDb = 7f, subBassPunch = 0.4f, lowpassHz = 9000f,
            eq = listOf(5f, 4f, 2f, 1f, 0f, -1f, -1f, -2f, -3f, -4f),
            reverbMix = 0.35f, reverbDecay = 3.5f, compressor = 0.3f
        )
    },
    BuiltinPreset("speaker-boost", "Kejernihan Speaker", "Khusus speaker HP: suara kencang, vokal tegas, bebas pecah") {
        MixerSettings(
            enabled = true, pathId = "pendulum", width = 0.4f, preampDb = 4f, vocalExciter = 0.55f,
            reverbMix = 0.08f, compressor = 0.45f, softLimiter = true,
            eq = listOf(-2f, 0f, 2f, 3f, 3f, 4f, 4f, 3f, 2f, 1f)
        )
    },
)
