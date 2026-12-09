package com.ivor.ivormusic.data

import androidx.annotation.StringRes
import com.ivor.ivormusic.R

/**
 * The looks the video player can draw a frame in.
 *
 * [id] is what is stored, so it is frozen; the constant names are free to
 * change. [titleRes] is one or two short words on purpose: the same name is a
 * cell a quarter of the playback panel wide, and a long one breaks mid-word
 * there.
 */
enum class VideoShaderPreset(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    /**
     * Whether the Sharpen slider reaches this look. The ones that rebuild the
     * picture out of blocks, noise or shifted colour channels would only
     * sharpen what they are about to destroy, so they skip it.
     */
    val sharpens: Boolean = true
) {
    NONE("none", R.string.vsp_preset_none, R.string.vsp_preset_none_sub),

    // Grades: the same picture, better or moodier. Listed in the order they
    // are shown, four to a row in the playback panel.
    VIVID("vivid", R.string.vsp_preset_vivid, R.string.vsp_preset_vivid_sub),
    CLARITY("clarity", R.string.vsp_preset_clarity, R.string.vsp_preset_clarity_sub),
    FILM("film", R.string.vsp_preset_film, R.string.vsp_preset_film_sub),
    NOIR("noir", R.string.vsp_preset_noir, R.string.vsp_preset_noir_sub),
    ANIME("anime", R.string.vsp_preset_anime, R.string.vsp_preset_anime_sub),
    NEON("neon", R.string.vsp_preset_neon, R.string.vsp_preset_neon_sub),
    DREAM("dream", R.string.vsp_preset_dream, R.string.vsp_preset_dream_sub),

    // Another medium altogether.
    VINTAGE("vintage", R.string.vsp_preset_vintage, R.string.vsp_preset_vintage_sub, sharpens = false),
    VHS("vhs", R.string.vsp_preset_vhs, R.string.vsp_preset_vhs_sub, sharpens = false),
    CRT("crt", R.string.vsp_preset_crt, R.string.vsp_preset_crt_sub, sharpens = false),
    PIXEL("pixel", R.string.vsp_preset_pixel, R.string.vsp_preset_pixel_sub, sharpens = false),
    COMIC("comic", R.string.vsp_preset_comic, R.string.vsp_preset_comic_sub),
    SKETCH("sketch", R.string.vsp_preset_sketch, R.string.vsp_preset_sketch_sub, sharpens = false),
    NIGHT_VISION(
        "night_vision", R.string.vsp_preset_night, R.string.vsp_preset_night_sub, sharpens = false
    ),

    /** The user's own fragment shader, which is the whole picture: no slider reaches it. */
    CUSTOM("custom", R.string.vsp_preset_custom, R.string.vsp_preset_custom_sub, sharpens = false);

    companion object {
        fun fromId(id: String?): VideoShaderPreset = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** Saved looks as a JSON array, the way the preference stores them. */
internal fun encodeSavedShaderLooks(looks: List<SavedShaderLook>): String {
    val array = org.json.JSONArray()
    looks.forEach { look ->
        array.put(
            org.json.JSONObject()
                .put("id", look.id)
                .put("name", look.name)
                .put("layers", ShaderLayer.encode(look.layers))
                .put("sharpness", look.sharpness.toDouble())
                .put("contrast", look.contrast.toDouble())
                .put("brightness", look.brightness.toDouble())
                .put("highlights", look.highlights.toDouble())
                .put("saturation", look.saturation.toDouble())
        )
    }
    return array.toString()
}

/** The stored array back; anything unreadable is left out rather than failing the rest. */
internal fun decodeSavedShaderLooks(stored: String?): List<SavedShaderLook> {
    if (stored.isNullOrBlank()) return emptyList()
    val array = try {
        org.json.JSONArray(stored)
    } catch (e: org.json.JSONException) {
        return emptyList()
    }
    return (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val layers = ShaderLayer.decode(item.optString("layers"))
        SavedShaderLook(
            id = id,
            name = item.optString("name").take(SavedShaderLook.MAX_NAME_LENGTH),
            layers = layers,
            sharpness = item.optDouble("sharpness", 0.0).toFloat()
                .coerceIn(VideoShaderCustomization.SHARPNESS_RANGE),
            contrast = item.optDouble("contrast", 1.0).toFloat()
                .coerceIn(VideoShaderCustomization.CONTRAST_RANGE),
            brightness = item.optDouble("brightness", 0.0).toFloat()
                .coerceIn(VideoShaderCustomization.BRIGHTNESS_RANGE),
            // Absent from looks saved before the slider existed, which left
            // the highlights alone.
            highlights = item.optDouble("highlights", 0.0).toFloat()
                .coerceIn(VideoShaderCustomization.HIGHLIGHTS_RANGE),
            saturation = item.optDouble("saturation", 1.0).toFloat()
                .coerceIn(VideoShaderCustomization.SATURATION_RANGE)
        )
    }.take(VideoShaderCustomization.MAX_SAVED_LOOKS)
}

/** A shader to start a custom one from. */
class VideoShaderTemplate(@StringRes val titleRes: Int, val source: String)

/**
 * One look in the stack: drawn over what the looks before it made, blended
 * with that picture by [strength] (1 is the look in full).
 */
data class ShaderLayer(
    val preset: VideoShaderPreset,
    val strength: Float = FULL_STRENGTH
) {
    companion object {
        const val FULL_STRENGTH = 1f

        /** Below a tenth a look is invisible, and the slider would look broken. */
        val STRENGTH_RANGE = 0.1f..1f

        /**
         * Stored as `vintage@1.0;vhs@0.7`. Unknown ids are dropped, so a look
         * removed in a later version leaves the rest of a stack standing.
         */
        fun encode(layers: List<ShaderLayer>): String =
            layers.joinToString(";") { "${it.preset.id}@${it.strength}" }

        fun decode(stored: String?): List<ShaderLayer> {
            if (stored.isNullOrBlank()) return emptyList()
            return stored.split(';').mapNotNull { part ->
                val id = part.substringBefore('@')
                val preset = VideoShaderPreset.entries.firstOrNull { it.id == id }
                    ?.takeIf { it != VideoShaderPreset.NONE }
                    ?: return@mapNotNull null
                val strength = part.substringAfter('@', "").toFloatOrNull() ?: FULL_STRENGTH
                ShaderLayer(preset, strength.coerceIn(STRENGTH_RANGE))
            }.distinctBy { it.preset }.take(VideoShaderCustomization.MAX_LAYERS)
        }
    }
}

/**
 * A look the listener named and kept: the stack and the picture sliders as
 * they were when it was saved. Applying one puts both back.
 */
data class SavedShaderLook(
    /** Stable across renames, so a delete never takes the wrong one. */
    val id: String,
    val name: String,
    val layers: List<ShaderLayer>,
    val sharpness: Float,
    val contrast: Float,
    val brightness: Float,
    val saturation: Float,
    val highlights: Float = VideoShaderCustomization.NEUTRAL_HIGHLIGHTS
) {
    companion object {
        const val MAX_NAME_LENGTH = 32
    }
}

/**
 * Everything the video shader stage draws from: whether it is installed at
 * all, the looks, and the picture sliders that tune every built-in look.
 */
data class VideoShaderCustomization(
    /**
     * Whether players are built with the shader stage. It joins the effect
     * graph when a player is built, so a change waits for the next one.
     */
    val masterEnabled: Boolean = false,
    /**
     * The looks, drawn in order, each over the last; empty is the original
     * picture. [VideoShaderPreset.CUSTOM] is always alone: it is the user's
     * whole shader, with no strength or sliders reaching it.
     */
    val layers: List<ShaderLayer> = emptyList(),
    /** Contrast-adaptive sharpening, 0 (off) to 1. */
    val sharpness: Float = SHARPNESS_OFF,
    /** Multiplier around mid grey, [CONTRAST_RANGE]. */
    val contrast: Float = NEUTRAL_CONTRAST,
    /** Added to every channel, [BRIGHTNESS_RANGE]. */
    val brightness: Float = NEUTRAL_BRIGHTNESS,
    /**
     * The bright part of the picture alone, [HIGHLIGHTS_RANGE]: below 0 it is
     * pulled down, so a blown-out sky or window gets some shape back; above 0
     * it is lifted, so it glows. Mid-tones and shadows are left where they are.
     */
    val highlights: Float = NEUTRAL_HIGHLIGHTS,
    /** 0 is black and white, 1 the video's own colour, [SATURATION_RANGE]. */
    val saturation: Float = NEUTRAL_SATURATION,
    /** The fragment shader [VideoShaderPreset.CUSTOM] runs. */
    val customShaderSource: String = DEFAULT_CUSTOM_SHADER,
    /** Looks the listener saved, newest last. */
    val savedLooks: List<SavedShaderLook> = emptyList()
) {
    /** The first look, or [VideoShaderPreset.NONE] when there is none. */
    val activePreset: VideoShaderPreset
        get() = layers.firstOrNull()?.preset ?: VideoShaderPreset.NONE

    /** More than one look, drawn one over another. */
    val isCombined: Boolean get() = layers.size > 1

    /**
     * Whether Sharpen reaches the picture: it is applied to the first look
     * that sharpens, or to the frame itself when there is no look.
     */
    val sharpenUsed: Boolean
        get() = layers.isEmpty() || layers.any { it.preset.sharpens }

    /** [preset] alone, at full strength; [VideoShaderPreset.NONE] clears the stack. */
    fun withOnly(preset: VideoShaderPreset): VideoShaderCustomization =
        copy(layers = if (preset == VideoShaderPreset.NONE) emptyList() else listOf(ShaderLayer(preset)))

    /**
     * [preset] added on top of the stack, or taken out of it when it is already
     * there. Original and Custom do not stack, so they replace it. Unchanged
     * when the stack is full: the caller says so.
     */
    fun withToggled(preset: VideoShaderPreset): VideoShaderCustomization {
        if (preset == VideoShaderPreset.NONE || preset == VideoShaderPreset.CUSTOM) return withOnly(preset)
        val stack = layers.filter { it.preset != VideoShaderPreset.CUSTOM }
        return when {
            stack.any { it.preset == preset } -> copy(layers = stack.filterNot { it.preset == preset })
            stack.size >= MAX_LAYERS -> this
            else -> copy(layers = stack + ShaderLayer(preset))
        }
    }

    fun canAdd(preset: VideoShaderPreset): Boolean =
        layers.any { it.preset == preset } ||
            layers.count { it.preset != VideoShaderPreset.CUSTOM } < MAX_LAYERS

    fun withStrength(preset: VideoShaderPreset, strength: Float): VideoShaderCustomization =
        copy(layers = layers.map { if (it.preset == preset) it.copy(strength = strength) else it })

    /** The saved look whose stack and sliders this is, if any. */
    val matchingLook: SavedShaderLook?
        get() = savedLooks.firstOrNull { look ->
            look.layers == layers &&
                look.sharpness == sharpness &&
                look.contrast == contrast &&
                look.brightness == brightness &&
                look.highlights == highlights &&
                look.saturation == saturation
        }

    fun applying(look: SavedShaderLook): VideoShaderCustomization = copy(
        layers = look.layers,
        sharpness = look.sharpness,
        contrast = look.contrast,
        brightness = look.brightness,
        highlights = look.highlights,
        saturation = look.saturation
    )

    fun savingAs(name: String): VideoShaderCustomization = copy(
        savedLooks = savedLooks + SavedShaderLook(
            id = java.util.UUID.randomUUID().toString(),
            name = name.trim().take(SavedShaderLook.MAX_NAME_LENGTH),
            layers = layers,
            sharpness = sharpness,
            contrast = contrast,
            brightness = brightness,
            saturation = saturation,
            highlights = highlights
        )
    )

    fun withoutLook(id: String): VideoShaderCustomization =
        copy(savedLooks = savedLooks.filterNot { it.id == id })

    /** Every slider where it leaves the picture alone. */
    val isPictureNeutral: Boolean
        get() = sharpness == SHARPNESS_OFF &&
            contrast == NEUTRAL_CONTRAST &&
            brightness == NEUTRAL_BRIGHTNESS &&
            highlights == NEUTRAL_HIGHLIGHTS &&
            saturation == NEUTRAL_SATURATION

    /** Whether a frame comes out different from how it went in. */
    val isEffectActive: Boolean
        get() = masterEnabled && (activePreset != VideoShaderPreset.NONE || !isPictureNeutral)

    fun withNeutralPicture(): VideoShaderCustomization = copy(
        sharpness = SHARPNESS_OFF,
        contrast = NEUTRAL_CONTRAST,
        brightness = NEUTRAL_BRIGHTNESS,
        highlights = NEUTRAL_HIGHLIGHTS,
        saturation = NEUTRAL_SATURATION
    )

    companion object {
        /**
         * Each look is another full-frame pass, and the heavier ones read
         * thirteen taps a pixel: three is as many as a mid-range phone draws
         * at 1080p without dropping frames, and more than reads as a look.
         */
        const val MAX_LAYERS = 3

        /** Saved looks are a short shelf of chips, not a library. */
        const val MAX_SAVED_LOOKS = 12

        const val SHARPNESS_OFF = 0f
        const val NEUTRAL_CONTRAST = 1f
        const val NEUTRAL_BRIGHTNESS = 0f
        const val NEUTRAL_HIGHLIGHTS = 0f
        const val NEUTRAL_SATURATION = 1f

        // Each range is centred on its neutral value, so the slider's middle
        // is "untouched" and a detent can sit there.
        val SHARPNESS_RANGE = 0f..1f
        val CONTRAST_RANGE = 0.5f..1.5f
        val BRIGHTNESS_RANGE = -0.4f..0.4f
        val HIGHLIGHTS_RANGE = -1f..1f
        val SATURATION_RANGE = 0f..2f

        val DEFAULT_CUSTOM_SHADER: String = """
// uTex         the video frame
// vTexCoord    where this pixel is in it, 0.0 to 1.0
// uResolution  the frame's size in pixels
// uTime        a clock in seconds, for anything that moves

precision highp float;
uniform sampler2D uTex;
uniform vec2 uResolution;
uniform float uTime;
varying vec2 vTexCoord;

void main() {
    vec4 color = texture2D(uTex, vTexCoord);

    // Darken toward the corners.
    vec2 fromCentre = vTexCoord - 0.5;
    color.rgb *= 1.0 - dot(fromCentre, fromCentre) * 0.45;

    gl_FragColor = color;
}
""".trimIndent()

        val STARTER_TEMPLATES: List<VideoShaderTemplate> = listOf(
            VideoShaderTemplate(
                R.string.vst_vignette,
                """
precision highp float;
uniform sampler2D uTex;
varying vec2 vTexCoord;

void main() {
    vec4 color = texture2D(uTex, vTexCoord);
    vec2 fromCentre = vTexCoord - 0.5;
    color.rgb *= clamp(1.0 - dot(fromCentre, fromCentre) * 0.7, 0.0, 1.0);
    color.r *= 1.08;
    color.b *= 0.94;
    gl_FragColor = color;
}
""".trimIndent()
            ),
            VideoShaderTemplate(
                R.string.vst_invert,
                """
precision highp float;
uniform sampler2D uTex;
varying vec2 vTexCoord;

void main() {
    vec4 color = texture2D(uTex, vTexCoord);
    gl_FragColor = vec4(1.0 - color.rgb, color.a);
}
""".trimIndent()
            ),
            VideoShaderTemplate(
                R.string.vst_sepia,
                """
precision highp float;
uniform sampler2D uTex;
varying vec2 vTexCoord;

void main() {
    vec4 color = texture2D(uTex, vTexCoord);
    float luma = dot(color.rgb, vec3(0.299, 0.587, 0.114));
    vec3 sepia = vec3(luma * 1.2, luma, luma * 0.8);
    gl_FragColor = vec4(clamp(sepia, 0.0, 1.0), color.a);
}
""".trimIndent()
            ),
            VideoShaderTemplate(
                R.string.vst_edge_glow,
                """
precision highp float;
uniform sampler2D uTex;
uniform vec2 uResolution;
varying vec2 vTexCoord;

void main() {
    vec2 texel = 1.5 / uResolution;
    vec3 here = texture2D(uTex, vTexCoord).rgb;
    vec3 right = texture2D(uTex, vTexCoord + vec2(texel.x, 0.0)).rgb;
    vec3 below = texture2D(uTex, vTexCoord + vec2(0.0, texel.y)).rgb;
    float edge = length(abs(here - right) + abs(here - below));
    gl_FragColor = vec4(mix(here, vec3(0.2, 0.9, 1.0), clamp(edge * 2.0, 0.0, 1.0)), 1.0);
}
""".trimIndent()
            ),
            VideoShaderTemplate(
                R.string.vst_wobble,
                """
precision highp float;
uniform sampler2D uTex;
uniform float uTime;
varying vec2 vTexCoord;

void main() {
    vec2 uv = vTexCoord;
    uv.x += sin(uv.y * 20.0 + uTime * 4.0) * 0.01;
    gl_FragColor = texture2D(uTex, uv);
}
""".trimIndent()
            )
        )
    }
}
