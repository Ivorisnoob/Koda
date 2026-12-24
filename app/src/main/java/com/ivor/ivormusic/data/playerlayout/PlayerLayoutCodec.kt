package com.ivor.ivormusic.data.playerlayout

import org.json.JSONArray
import org.json.JSONObject

/**
 * Saved layouts as JSON.
 *
 * The key names are stored and frozen, like the enum ids they carry. Reading
 * is forgiving on purpose: a block of a kind this build does not know is
 * dropped rather than failing the layout, a missing field takes its default,
 * and a position out of range is pulled back inside the screen. A layout that
 * cannot be read at all is skipped, never thrown.
 */
object PlayerLayoutCodec {

    /** Bumped only if a field changes meaning; new fields need no bump. */
    const val VERSION = 1

    fun encodeAll(layouts: List<PlayerLayout>): String =
        JSONArray().apply { layouts.forEach { put(encode(it)) } }.toString()

    fun decodeAll(json: String?): List<PlayerLayout> {
        if (json.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(::decode)
        }
    }

    fun encodeOne(layout: PlayerLayout): String = encode(layout).toString()

    fun decodeOne(json: String?): PlayerLayout? {
        if (json.isNullOrBlank()) return null
        return runCatching { JSONObject(json) }.getOrNull()?.let(::decode)
    }

    private fun encode(layout: PlayerLayout): JSONObject = JSONObject().apply {
        put("v", VERSION)
        put("id", layout.id)
        put("name", layout.name)
        put("bg", layout.background.id)
        if (layout.paint != BackgroundPaint()) put("paint", encodePaint(layout.paint))
        put("blocks", JSONArray().apply { layout.blocks.forEach { put(encodeBlock(it)) } })
    }

    private fun encodeBlock(block: LayoutBlock): JSONObject = JSONObject().apply {
        put("id", block.id)
        put("kind", block.kind.id)
        put("x", block.x.toDouble())
        put("y", block.y.toDouble())
        put("w", block.width.toDouble())
        put("h", block.height.toDouble())
        put("action", block.action.id)
        put("look", block.look.id)
        put("color", block.color.id)
        block.ownColor?.let { put("own", it) }
        put("shape", block.shape.id)
        put("align", block.align.id)
        put("size", block.textSize.id)
        put("detail", block.showDetail)
        put("motion", block.motion)
        put("fade", block.fade)
        put("swipe", block.swipeToSkip)
        put("skin", block.skin.id)
        if (block.effects != BlockEffects()) put("fx", encodeEffects(block.effects))
        when (block.kind) {
            LayoutBlockKind.TEXT -> put("text", block.text).put("font", block.font.id)
            LayoutBlockKind.PHOTO -> block.photo?.let { put("photo", it) }
            LayoutBlockKind.STICKER -> put("sticker", block.sticker.id)
            LayoutBlockKind.SVG -> {
                block.svg?.let { put("svg", it) }
                block.svgOn?.let { put("svg_on", it) }
                put("tint", block.tinted)
            }
            else -> Unit
        }
    }

    private fun encodePaint(paint: BackgroundPaint): JSONObject = JSONObject().apply {
        put("colors", JSONArray().apply { paint.colors.forEach { put(it) } })
        put("angle", paint.angle.toDouble())
        paint.photo?.let { put("photo", it) }
        put("dim", paint.dim.toDouble())
    }

    private fun decodePaint(json: JSONObject?): BackgroundPaint {
        if (json == null) return BackgroundPaint()
        val defaults = BackgroundPaint()
        val colors = json.optJSONArray("colors") ?: JSONArray()
        return BackgroundPaint(
            colors = (0 until colors.length()).mapNotNull { (colors.opt(it) as? Number)?.toInt() },
            angle = json.fraction("angle", defaults.angle),
            photo = json.optString("photo"),
            dim = json.fraction("dim", defaults.dim),
        ).sane()
    }

    private fun JSONObject.ownColor(): Int? = (opt("own") as? Number)?.toInt()?.let(BackgroundPaint::opaque)

    private fun encodeEffects(effects: BlockEffects): JSONObject = JSONObject().apply {
        put("rot", effects.rotation.toDouble())
        put("opacity", effects.opacity.toDouble())
        put("outline", effects.outline.toDouble())
        put("shadow", effects.shadow.toDouble())
        put("glow", effects.glow.toDouble())
        put("color", effects.color.id)
        effects.ownColor?.let { put("own", it) }
        put("move", effects.move.id)
        put("amount", effects.moveAmount.toDouble())
    }

    private fun decodeEffects(json: JSONObject?): BlockEffects {
        if (json == null) return BlockEffects()
        return BlockEffects(
            rotation = json.fraction("rot", 0f),
            opacity = json.fraction("opacity", 1f),
            outline = json.fraction("outline", 0f),
            shadow = json.fraction("shadow", 0f),
            glow = json.fraction("glow", 0f),
            color = LayoutColor.entries.firstOrNull { it.id == json.optString("color") } ?: LayoutColor.NEUTRAL,
            ownColor = json.ownColor(),
            move = BlockMove.entries.firstOrNull { it.id == json.optString("move") } ?: BlockMove.NONE,
            moveAmount = json.fraction("amount", 0.5f),
        ).sane()
    }

    private fun decode(json: JSONObject): PlayerLayout? {
        val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
        val blocksJson = json.optJSONArray("blocks") ?: JSONArray()
        val blocks = (0 until blocksJson.length()).mapNotNull { index ->
            blocksJson.optJSONObject(index)?.let(::decodeBlock)
        }
        return PlayerLayout(
            id = id,
            name = json.optString("name"),
            background = LayoutBackground.fromId(json.optString("bg")),
            blocks = blocks,
            paint = decodePaint(json.optJSONObject("paint")),
        )
    }

    private fun decodeBlock(json: JSONObject): LayoutBlock? {
        val kind = LayoutBlockKind.fromId(json.optString("kind")) ?: return null
        val defaults = LayoutBlock(id = "", kind = kind, x = 0f, y = 0f, width = 0f, height = 0f)
        return LayoutBlock(
            id = json.optString("id").takeIf { it.isNotBlank() } ?: PlayerLayout.newId(),
            kind = kind,
            x = json.fraction("x", 0f),
            y = json.fraction("y", 0f),
            width = json.fraction("w", 0.25f),
            height = json.fraction("h", 0.1f),
            action = LayoutAction.fromId(json.optString("action"), defaults.action),
            look = ButtonLook.fromId(json.optString("look")),
            color = LayoutColor.fromId(json.optString("color")),
            ownColor = json.ownColor(),
            shape = BlockShape.fromId(json.optString("shape"), defaults.shape),
            align = LayoutTextAlign.fromId(json.optString("align")),
            textSize = LayoutTextSize.fromId(json.optString("size")),
            showDetail = json.optBoolean("detail", defaults.showDetail),
            motion = json.optBoolean("motion", defaults.motion),
            fade = json.optBoolean("fade", defaults.fade),
            swipeToSkip = json.optBoolean("swipe", defaults.swipeToSkip),
            skin = LayoutSkin.fromId(json.optString("skin")),
            effects = decodeEffects(json.optJSONObject("fx")),
            text = json.optString("text").take(LayoutText.MAX_LENGTH),
            font = LayoutFont.fromId(json.optString("font")),
            photo = json.optString("photo").takeIf(LayoutPhotos::isName),
            sticker = LayoutSticker.fromId(json.optString("sticker")),
            svg = json.optString("svg").takeIf(LayoutDrawings::isName),
            svgOn = json.optString("svg_on").takeIf(LayoutDrawings::isName),
            tinted = json.optBoolean("tint", defaults.tinted),
        ).clampedToArea()
    }

    private fun JSONObject.fraction(key: String, fallback: Float): Float {
        val value = optDouble(key, fallback.toDouble()).toFloat()
        return if (value.isNaN() || value.isInfinite()) fallback else value
    }
}
