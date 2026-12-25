package com.ivor.ivormusic.data.equalizer

import org.json.JSONArray
import org.json.JSONObject

/** The filter shapes a sound is built from. The [code] is what AutoEq writes and what is stored. */
enum class EqFilterType(val code: String) {
    PEAK("PK"), LOW_SHELF("LSC"), HIGH_SHELF("HSC");

    companion object {
        /** Null for a kind Koda does not run, so an import can say so instead of dropping it. */
        fun fromCode(code: String): EqFilterType? = when (code.uppercase()) {
            "PK", "PEQ", "PEAK" -> PEAK
            "LSC", "LS", "LSQ" -> LOW_SHELF
            "HSC", "HS", "HSQ" -> HIGH_SHELF
            else -> null
        }
    }
}

data class EqFilter(val type: EqFilterType, val frequency: Float, val gain: Float, val q: Float)

/**
 * A measured correction for one headphone model, from AutoEq or pasted in.
 * It sits under the listener's own curve and never replaces it. [preamp] is
 * the profile's own headroom, used only when the level is set by hand.
 */
data class HeadphoneProfile(
    val name: String,
    /** Who measured it; blank for a pasted profile. */
    val source: String,
    val preamp: Float,
    val filters: List<EqFilter>,
)

/** Everything that shapes the sound on one output. */
data class EqSound(
    val enabled: Boolean = false,
    /** What the response should be at each of [EqMath.FREQUENCIES], in dB. */
    val bands: List<Float> = FLAT_BANDS,
    val headphone: HeadphoneProfile? = null,
    /** Turn the whole song down by as much as the curve lifts it, so nothing clips. */
    val autoLevel: Boolean = true,
    /** The level by hand, in dB, while [autoLevel] is off. */
    val level: Float = 0f,
) {
    val isFlat: Boolean get() = bands.all { it == 0f }

    companion object {
        val FLAT_BANDS: List<Float> = List(EqMath.BAND_COUNT) { 0f }
        const val MAX_GAIN = 12f
        val LEVEL_RANGE = -12f..6f
    }
}

/** A curve the listener named and kept. */
data class SavedEqCurve(val id: String, val name: String, val bands: List<Float>)

data class EqConfig(
    /** The sound for every output, or for any output without its own. */
    val shared: EqSound = EqSound(),
    val perOutput: Boolean = false,
    /** By output key; read only while [perOutput] is on, kept when it goes off. */
    val outputs: Map<String, EqSound> = emptyMap(),
    val saved: List<SavedEqCurve> = emptyList(),
    val videos: Boolean = false,
) {
    fun soundFor(output: String): EqSound = if (perOutput) outputs[output] ?: shared else shared

    fun withSound(output: String, sound: EqSound): EqConfig =
        if (perOutput) copy(outputs = outputs + (output to sound)) else copy(shared = sound)

    fun encode(): String = JSONObject()
        .put("shared", shared.toJson())
        .put("perOutput", perOutput)
        .put("outputs", JSONObject().also { o -> outputs.forEach { (key, sound) -> o.put(key, sound.toJson()) } })
        .put("saved", JSONArray().also { a ->
            saved.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("bands", it.bands.toJson())) }
        })
        .put("videos", videos)
        .toString()

    companion object {
        /** Whatever cannot be read falls back to its default; a bad value never costs the rest. */
        fun decode(raw: String?): EqConfig {
            val json = raw?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return EqConfig()
            val outputs = json.optJSONObject("outputs")
            val saved = json.optJSONArray("saved")
            return EqConfig(
                shared = json.optJSONObject("shared").toSound(),
                perOutput = json.optBoolean("perOutput", false),
                outputs = outputs?.keys()?.asSequence()?.associateWith { outputs.optJSONObject(it).toSound() }.orEmpty(),
                saved = (0 until (saved?.length() ?: 0)).mapNotNull { i ->
                    val item = saved?.optJSONObject(i) ?: return@mapNotNull null
                    SavedEqCurve(
                        id = item.optString("id").ifBlank { return@mapNotNull null },
                        name = item.optString("name"),
                        bands = item.optJSONArray("bands").toBands(),
                    )
                },
                videos = json.optBoolean("videos", false),
            )
        }

        private fun List<Float>.toJson() = JSONArray().also { a -> forEach { a.put(it.toDouble()) } }

        private fun JSONArray?.toBands(): List<Float> = List(EqMath.BAND_COUNT) { i ->
            finite(this?.optDouble(i, 0.0) ?: 0.0).coerceIn(-EqSound.MAX_GAIN, EqSound.MAX_GAIN)
        }

        private fun finite(value: Double): Float = if (value.isFinite()) value.toFloat() else 0f

        private fun EqSound.toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("bands", bands.toJson())
            .put("autoLevel", autoLevel)
            .put("level", level.toDouble())
            .also { json ->
                headphone?.let { h ->
                    json.put("headphone", JSONObject()
                        .put("name", h.name).put("source", h.source).put("preamp", h.preamp.toDouble())
                        .put("filters", JSONArray().also { a ->
                            h.filters.forEach {
                                a.put(JSONObject().put("type", it.type.code).put("fc", it.frequency.toDouble())
                                    .put("gain", it.gain.toDouble()).put("q", it.q.toDouble()))
                            }
                        }))
                }
            }

        private fun JSONObject?.toSound(): EqSound {
            if (this == null) return EqSound()
            return EqSound(
                enabled = optBoolean("enabled", false),
                bands = optJSONArray("bands").toBands(),
                headphone = optJSONObject("headphone")?.toHeadphone(),
                autoLevel = optBoolean("autoLevel", true),
                level = finite(optDouble("level", 0.0))
                    .coerceIn(EqSound.LEVEL_RANGE.start, EqSound.LEVEL_RANGE.endInclusive),
            )
        }

        private fun JSONObject.toHeadphone(): HeadphoneProfile? {
            val rows = optJSONArray("filters") ?: return null
            val filters = (0 until rows.length()).mapNotNull { i ->
                val row = rows.optJSONObject(i) ?: return@mapNotNull null
                AutoEqText.filter(
                    row.optString("type"), finite(row.optDouble("fc")), finite(row.optDouble("gain")), finite(row.optDouble("q"))
                )
            }.take(AutoEqText.MAX_FILTERS)
            if (filters.isEmpty()) return null
            return HeadphoneProfile(
                optString("name"), optString("source"),
                finite(optDouble("preamp", 0.0)).coerceIn(-30f, 12f), filters
            )
        }
    }
}

/**
 * The parametric text AutoEq, Equalizer APO and Wavelet share:
 * `Preamp: -6.1 dB`, then `Filter 1: ON PK Fc 143 Hz Gain -5.2 dB Q 1.10`.
 */
object AutoEqText {
    const val MAX_FILTERS = 20

    private const val NUMBER = """([-+]?\d+(?:\.\d+)?)"""
    private val PREAMP = Regex("""Preamp:\s*$NUMBER\s*dB""", RegexOption.IGNORE_CASE)
    private val FILTER = Regex(
        """Filter\s*\d*:\s*ON\s+(\w+)\s+Fc\s+$NUMBER\s*Hz\s+Gain\s+$NUMBER\s*dB(?:\s+Q\s+$NUMBER)?""",
        RegexOption.IGNORE_CASE
    )

    /** Null when the text holds no filter Koda can run, or one it cannot: half a correction is a wrong one. */
    fun parse(text: String, name: String, source: String): HeadphoneProfile? {
        val filters = FILTER.findAll(text).map { match ->
            val (type, fc, gain, q) = match.destructured
            filter(type, fc.toFloatOrNull() ?: 0f, gain.toFloatOrNull() ?: 0f, q.toFloatOrNull() ?: 0.7071f)
        }.toList()
        if (filters.isEmpty() || filters.size > MAX_FILTERS || filters.any { it == null }) return null
        val preamp = PREAMP.find(text)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        return HeadphoneProfile(name, source, preamp.coerceIn(-30f, 12f), filters.filterNotNull())
    }

    fun filter(type: String, frequency: Float, gain: Float, q: Float): EqFilter? {
        val kind = EqFilterType.fromCode(type) ?: return null
        if (frequency !in 10f..24_000f || gain !in -30f..30f || q !in 0.05f..30f) return null
        return EqFilter(kind, frequency, gain, q)
    }
}

/** The curves Koda offers. The [id]s are only list keys; a chosen curve is stored as its bands. */
enum class EqPreset(val id: String, val bands: List<Float>) {
    FLAT("flat", EqSound.FLAT_BANDS),
    BASS("bass", listOf(6f, 6f, 4.5f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)),
    PUNCH("punch", listOf(3f, 5f, 5.5f, 1f, -2f, -1.5f, 1f, 2.5f, 2f, 1f)),
    WARM("warm", listOf(2f, 2.5f, 3f, 2.5f, 1f, 0f, -1f, -2f, -2.5f, -3f)),
    VOCAL("vocal", listOf(-3f, -2.5f, -1.5f, 0f, 2f, 3.5f, 4f, 3f, 1f, 0f)),
    BRIGHT("bright", listOf(0f, 0f, 0f, -0.5f, 0f, 1f, 2f, 3.5f, 4.5f, 5f)),
    ELECTRONIC("electronic", listOf(5f, 4.5f, 2f, 0f, -2f, 0f, 1f, 2f, 4f, 4.5f)),
    ROCK("rock", listOf(4f, 3f, 1.5f, -0.5f, -1.5f, 0f, 2f, 3f, 3.5f, 3f)),
    ACOUSTIC("acoustic", listOf(1.5f, 2.5f, 2.5f, 1f, 1f, 1f, 2f, 2.5f, 2f, 1f)),
    QUIET("quiet", listOf(7f, 5.5f, 3f, 1f, 0f, 0f, 0.5f, 2f, 4f, 5f)),
    SPOKEN("spoken", listOf(-8f, -6f, -3f, 0f, 1f, 3f, 4f, 3f, 0f, -2f)),
}
