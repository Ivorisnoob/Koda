package com.ivor.ivormusic.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.UUID

/**
 * A fragment shader the user wrote or imported, kept under a name.
 *
 * What draws and what is being written are two fields, so an edit that does
 * not compile never takes the working picture away: [source] is the last text
 * that built and the only one a player is given, [draft] a newer one that has
 * not, kept so nothing typed is lost.
 */
data class CustomVideoShader(
    /** Stable across renames. Layers and saved looks refer to it, so it is frozen once stored. */
    val id: String,
    /**
     * What the user called it. Blank only for the single custom shader of an
     * install from before there were several, which goes on reading "Custom".
     */
    val name: String,
    /** The last text that compiled; blank for one that never has. */
    val source: String,
    /** Newer text that has not compiled, or was left before it was checked. */
    val draft: String? = null
) {
    /** Whether a player can be given it. */
    val isUsable: Boolean get() = source.isNotBlank()

    /** The text to edit or hand to someone: the newest there is. */
    val latestText: String get() = draft ?: source

    /** Strength reaches a custom shader only if it reads the uniform itself. */
    val readsStrength: Boolean get() = STRENGTH_UNIFORM.containsMatchIn(source)

    companion object {
        /**
         * The one custom shader an install had before there were several. Fixed
         * rather than random, because the old value is read afresh by every
         * reader until something is stored, and they have to agree on its id.
         */
        const val LEGACY_ID = "custom"

        const val MAX_NAME_LENGTH = 32

        /** Characters. A long shader is a few thousand; the settings file holds all of them. */
        const val MAX_SOURCE_LENGTH = 32 * 1024

        const val MAX_COUNT = 50

        private val STRENGTH_UNIFORM = Regex("""\buStrength\b""")

        fun newId(): String = UUID.randomUUID().toString()

        /**
         * [raw] as a name that fits on one line: control and invisible
         * formatting characters out (a right-to-left override in an imported
         * name would reorder the text around it), white space collapsed, and
         * cut to length without splitting a character in two.
         */
        fun cleanName(raw: String): String {
            val kept = StringBuilder()
            var index = 0
            while (index < raw.length) {
                val point = raw.codePointAt(index)
                index += Character.charCount(point)
                when {
                    Character.isWhitespace(point) || Character.isSpaceChar(point) -> kept.append(' ')
                    // Joiners are spelling in several scripts, not formatting.
                    point == 0x200C || point == 0x200D -> kept.appendCodePoint(point)
                    Character.getType(point) in DROPPED_TYPES -> Unit
                    else -> kept.appendCodePoint(point)
                }
            }
            return cut(kept.replace(Regex(" +"), " ").trim(), MAX_NAME_LENGTH).trim()
        }

        /** [wanted], or the first of "wanted 2", "wanted 3"... nobody in [taken] has. */
        fun uniqueName(wanted: String, taken: Collection<String>): String {
            fun free(name: String) = taken.none { it.equals(name, ignoreCase = true) }
            if (free(wanted)) return wanted
            val base = wanted.replace(Regex(""" \d{1,3}$"""), "")
            var number = 2
            while (true) {
                val suffix = " $number"
                val name = cut(base, MAX_NAME_LENGTH - suffix.length).trimEnd() + suffix
                if (free(name)) return name
                number++
            }
        }

        private fun cut(text: String, length: Int): String = when {
            text.length <= length -> text
            Character.isHighSurrogate(text[length - 1]) -> text.take(length - 1)
            else -> text.take(length)
        }

        private val DROPPED_TYPES = setOf(
            Character.CONTROL.toInt(), Character.FORMAT.toInt(),
            Character.SURROGATE.toInt(), Character.UNASSIGNED.toInt()
        )
    }
}

/** Custom shaders as a JSON array, the way the preference stores them. */
internal fun encodeCustomShaders(shaders: List<CustomVideoShader>): String {
    val array = org.json.JSONArray()
    shaders.forEach { shader ->
        val item = org.json.JSONObject()
            .put("id", shader.id)
            .put("name", shader.name)
            .put("source", shader.source)
        shader.draft?.let { item.put("draft", it) }
        array.put(item)
    }
    return array.toString()
}

/** The stored array back; an entry that cannot be read is left out rather than failing the rest. */
internal fun decodeCustomShaders(stored: String?): List<CustomVideoShader> {
    if (stored.isNullOrBlank()) return emptyList()
    lastDecoded?.let { (text, shaders) -> if (text == stored) return shaders }
    val array = try {
        org.json.JSONArray(stored)
    } catch (e: org.json.JSONException) {
        return emptyList()
    }
    val shaders = (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val source = item.optString("source")
        val draft = item.optString("draft").takeIf { it.isNotBlank() && it != source }
        if (source.isBlank() && draft == null) return@mapNotNull null
        CustomVideoShader(id, CustomVideoShader.cleanName(item.optString("name")), source, draft)
    }.distinctBy { it.id }
    lastDecoded = stored to shaders
    return shaders
}

/**
 * The last array parsed. Every shader setting is read back together, so moving
 * a slider would otherwise parse every shader's text again in each reader. It
 * is keyed by the text itself, so it cannot go stale.
 */
@Volatile
private var lastDecoded: Pair<String, List<CustomVideoShader>>? = null

/** What [resolveCustomShaders] settled: the shaders, and the layers and looks that name them. */
internal data class ResolvedCustomShaders(
    val shaders: List<CustomVideoShader>,
    val layers: List<ShaderLayer>,
    val looks: List<SavedShaderLook>
)

/**
 * The stored custom shaders, with the single one older versions kept taken in.
 *
 * Before there were several, the shader lived alone under its own key and a
 * layer named it only as `custom`. That text becomes the first entry of an
 * install that has no list yet, as long as the user wrote it or was using it:
 * the untouched example is what every install has stored and is nobody's work.
 *
 * A layer without an id can also turn up later, written by an older version
 * the user went back to for a while. It means whatever the old key holds, so
 * it is matched by its text and added if none of the shaders has it.
 */
internal fun resolveCustomShaders(
    storedList: String?,
    legacySource: String?,
    layers: List<ShaderLayer>,
    looks: List<SavedShaderLook>
): ResolvedCustomShaders {
    val stored = decodeCustomShaders(storedList)
    fun unnamed(layer: ShaderLayer) = layer.preset == VideoShaderPreset.CUSTOM && layer.customId == null
    val referenced = layers.any(::unnamed) || looks.any { it.layers.any(::unnamed) }
    val text = legacySource ?: VideoShaderCustomization.DEFAULT_CUSTOM_SHADER
    val wrote = storedList == null && text != VideoShaderCustomization.DEFAULT_CUSTOM_SHADER

    var shaders = stored
    var legacyId = CustomVideoShader.LEGACY_ID
    if (text.isNotBlank() && (referenced || wrote)) {
        val same = stored.firstOrNull { it.source == text }
        if (same != null) {
            legacyId = same.id
        } else {
            if (stored.any { it.id == legacyId }) {
                legacyId = UUID.nameUUIDFromBytes(text.toByteArray(Charsets.UTF_8)).toString()
            }
            shaders = listOf(CustomVideoShader(legacyId, "", text)) + stored
        }
    }

    fun List<ShaderLayer>.named() = map { if (unnamed(it)) it.copy(customId = legacyId) else it }
    val usable = shaders.filter { it.isUsable }.mapTo(HashSet()) { it.id }
    return ResolvedCustomShaders(
        shaders = shaders,
        layers = layers.named()
            .filter { it.preset != VideoShaderPreset.CUSTOM || it.customId in usable }
            .distinctBy { it.key },
        looks = looks.map { it.copy(layers = it.layers.named()) }
    )
}

/**
 * A custom shader as plain text: its GLSL under a comment that names it, so a
 * file, a chat message and the editor all hold the same thing, and it is still
 * a shader to anything else that reads one.
 *
 * ```
 * // Name: Warm vignette
 * // Koda video shader (GLSL ES fragment shader)
 * precision highp float;
 * ...
 * ```
 */
object CustomShaderText {
    const val FILE_EXTENSION = "glsl"

    /** Room for the longest shader in UTF-16, and far below anything that is not text. */
    const val MAX_FILE_BYTES = 2 * CustomVideoShader.MAX_SOURCE_LENGTH + 1024

    private const val MARKER = "// Koda video shader"
    private const val MARKER_LINE = "$MARKER (GLSL ES fragment shader)"
    private val NAME_LINE = Regex("""^\s*//\s*(?:name|title)\s*:\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val KNOWN_EXTENSIONS = setOf("glsl", "frag", "fs", "fsh", "txt", "shader")

    /** What a text turned out to hold. */
    data class Parsed(
        /** From the leading comment; null when it has none. */
        val name: String?,
        val source: String
    )

    sealed interface Import {
        data class Shader(val name: String?, val source: String) : Import
        data object TooLarge : Import
        /** A picture, an archive, an empty file. */
        data object NotText : Import
    }

    fun format(name: String, source: String): String =
        "// Name: ${CustomVideoShader.cleanName(name)}\n$MARKER_LINE\n$source"

    /** Whether [text] starts with the two lines [format] writes. */
    fun hasHeader(text: String): Boolean {
        val lines = text.trimStart().lineSequence().take(2).toList()
        return lines.size == 2 && NAME_LINE.matches(lines[0]) && lines[1].trim().startsWith(MARKER)
    }

    /**
     * The name out of [text]'s leading comment, and the shader. Koda's own two
     * lines are taken off, so a shader survives the trip unchanged; a name in
     * somebody else's opening comment is read and left where it is.
     */
    fun parse(text: String): Parsed {
        val clean = text.replace("\r\n", "\n").replace('\r', '\n')
        if (hasHeader(clean)) {
            val lines = clean.trimStart().split("\n", limit = 3)
            return Parsed(nameIn(lines[0]), lines.getOrElse(2) { "" })
        }
        val name = clean.lineSequence()
            .map { it.trim() }
            .dropWhile { it.isEmpty() }
            .takeWhile { it.startsWith("//") }
            .take(20)
            .firstNotNullOfOrNull(::nameIn)
        return Parsed(name, clean)
    }

    /**
     * A file's [bytes], which may be anything at all. [bytes] is read up to one
     * past [MAX_FILE_BYTES], which is how a larger file shows itself. The name
     * is the one in the file, or [fileName] without its extension.
     */
    fun parseFile(bytes: ByteArray, fileName: String?): Import {
        if (bytes.size > MAX_FILE_BYTES) return Import.TooLarge
        val text = decode(bytes)
        // Text has no control characters but white space; a binary file always does.
        if (text.isBlank() || text.any { it < ' ' && it !in "\t\n\r\u000B\u000C" }) return Import.NotText
        val parsed = parse(text)
        if (parsed.source.isBlank()) return Import.NotText
        if (parsed.source.length > CustomVideoShader.MAX_SOURCE_LENGTH) return Import.TooLarge
        return Import.Shader(parsed.name ?: nameFromFile(fileName), parsed.source)
    }

    /** A file name for [name] that every file system takes. */
    fun fileName(name: String): String {
        val safe = CustomVideoShader.cleanName(name)
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim(' ', '.')
        return "${safe.ifEmpty { "shader" }}.$FILE_EXTENSION"
    }

    private fun nameIn(line: String): String? =
        NAME_LINE.find(line)?.groupValues?.get(1)
            ?.let(CustomVideoShader::cleanName)
            ?.takeIf { it.isNotEmpty() }

    private fun nameFromFile(fileName: String?): String? {
        val file = fileName?.substringAfterLast('/')?.trim().orEmpty()
        val base = if (file.substringAfterLast('.', "").lowercase() in KNOWN_EXTENSIONS) {
            file.substringBeforeLast('.')
        } else {
            file
        }
        return CustomVideoShader.cleanName(base).takeIf { it.isNotEmpty() }
    }

    /**
     * UTF-8, or UTF-16 where the file says so. Anything else is read as
     * Latin-1, which cannot fail: GLSL itself is ASCII, so at worst a comment
     * reads oddly.
     */
    private fun decode(bytes: ByteArray): String {
        fun startsWith(vararg mark: Int) =
            bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        return when {
            startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
                    .removePrefix("\uFEFF")
            } catch (e: CharacterCodingException) {
                String(bytes, Charsets.ISO_8859_1)
            }
        }
    }
}
