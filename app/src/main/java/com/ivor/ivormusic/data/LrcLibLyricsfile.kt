package com.ivor.ivormusic.data

/**
 * LRCLIB's word-timed lyrics: the `lyricsfile` field next to `syncedLyrics`
 * (with `hasWordSync`), a small YAML document [verified December 2026]:
 *
 * ```
 * lines:
 * - text: "That's that me espresso "
 *   start_ms: 16774
 *   end_ms: 18890
 *   words:
 *   - text: "That's "
 *     start_ms: 16774
 *     end_ms: 17049
 *   - text: es
 *     start_ms: 17585
 *     end_ms: 17883
 * ```
 *
 * A word carries its own trailing space where it ends, and syllables of one
 * word carry none, as YouLyPlus's syllables do. Background vocals are lines of
 * their own in parentheses that overlap the line before them ("(Yes)" over
 * "I know I Mountain Dew it for ya"), so they are put under that line, as
 * Apple's TTML marks them.
 *
 * Only the shapes above are read, not YAML at large: anything else returns
 * null and LRCLIB's line-synced lyrics are used as before.
 */
internal object LrcLibLyricsfile {

    fun parse(content: String): ParsedLyrics? {
        val entries = readEntries(content) ?: return null
        val lines = mutableListOf<LrcLine>()
        var previousEnd = -1L
        for (entry in entries) {
            val spans = entry.words.mapIndexedNotNull { index, word ->
                // The last word's trailing space ends the line, not a word inside it.
                val text = if (index == entry.words.lastIndex) word.text.trimEnd() else word.text
                if (text.isBlank()) null
                else LrcContentSpan(word.startMs, text, (word.endMs - word.startMs).coerceAtLeast(0L))
            }
            val text = entry.text.trim().ifBlank { spans.joinToString("") { it.text }.trim() }
            if (text.isBlank()) continue

            val previous = lines.lastOrNull()
            val isBackground = previous != null && previous.background.isEmpty() &&
                text.startsWith("(") && text.endsWith(")") &&
                entry.startMs < previousEnd && spans.isNotEmpty()
            if (isBackground) {
                lines[lines.lastIndex] = previous!!.copy(background = spans, backgroundText = text)
                continue
            }
            lines += LrcLine(timeMs = entry.startMs, text = text, contentSpans = spans)
            previousEnd = entry.endMs
        }
        if (lines.isEmpty() || lines.none { it.contentSpans.isNotEmpty() }) return null
        return ParsedLyrics(lines, LyricsSyncType.WORD)
    }

    private class Timed(var text: String = "", var startMs: Long = -1L, var endMs: Long = -1L)

    private class Entry(val timed: Timed = Timed(), val words: MutableList<Timed> = mutableListOf()) {
        val text get() = timed.text
        val startMs get() = timed.startMs
        val endMs get() = timed.endMs
    }

    private val Entry.wordsComplete get() = words.all { it.startMs >= 0L && it.endMs >= it.startMs }

    /**
     * The `lines` list as entries. Indentation tells a line's `- ` from a
     * word's: the first item under `lines:` sets the line indent, and items
     * further in belong to the line's `words`.
     */
    private fun readEntries(content: String): List<Entry>? {
        val entries = mutableListOf<Entry>()
        var inLines = false
        var lineIndent = -1
        var current: Timed? = null

        for (raw in content.lineSequence()) {
            if (raw.isBlank()) continue
            val indent = raw.length - raw.trimStart().length
            var body = raw.trimStart()
            if (indent == 0 && !body.startsWith("- ")) {
                inLines = body.startsWith("lines:")
                current = null
                continue
            }
            if (!inLines) continue

            if (body.startsWith("- ")) {
                if (lineIndent < 0) lineIndent = indent
                current = if (indent <= lineIndent) {
                    Entry().also { entries += it }.timed
                } else {
                    val entry = entries.lastOrNull() ?: return null
                    Timed().also { entry.words += it }
                }
                body = body.removePrefix("- ").trimStart()
            }
            val timed = current ?: continue
            val colon = body.indexOf(':')
            if (colon <= 0) continue
            val key = body.substring(0, colon).trim()
            val value = body.substring(colon + 1).trim()
            when (key) {
                "text" -> timed.text = unquote(value) ?: return null
                "start_ms" -> timed.startMs = value.toLongOrNull() ?: return null
                "end_ms" -> timed.endMs = value.toLongOrNull() ?: return null
            }
        }
        if (entries.isEmpty()) return null
        if (entries.any { it.startMs < 0L || !it.wordsComplete }) return null
        return entries
    }

    /** A YAML scalar on one line: double-quoted, single-quoted or plain. */
    private fun unquote(value: String): String? {
        if (value.startsWith("\"")) {
            if (value.length < 2 || !value.endsWith("\"")) return null
            val inner = value.substring(1, value.length - 1)
            val out = StringBuilder()
            var index = 0
            while (index < inner.length) {
                val char = inner[index]
                if (char != '\\') {
                    out.append(char)
                    index++
                    continue
                }
                val next = inner.getOrNull(index + 1) ?: return null
                when (next) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    '"', '\\', '/' -> out.append(next)
                    'u' -> {
                        val hex = inner.substring(index + 2, (index + 6).coerceAtMost(inner.length))
                        out.append(hex.toIntOrNull(16)?.toChar() ?: return null)
                        index += 4
                    }
                    else -> out.append(next)
                }
                index += 2
            }
            return out.toString()
        }
        if (value.startsWith("'")) {
            if (value.length < 2 || !value.endsWith("'")) return null
            return value.substring(1, value.length - 1).replace("''", "'")
        }
        return value
    }
}
