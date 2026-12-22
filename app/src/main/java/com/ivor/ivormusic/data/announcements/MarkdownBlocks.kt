package com.ivor.ivormusic.data.announcements

/**
 * The small Markdown an announcement body is written in, read into blocks a
 * screen can draw: headings, paragraphs, bullet and numbered lists, quotes,
 * pictures, dividers and fenced code; and inside them bold, italic, strike,
 * `code` and links.
 *
 * Not a full CommonMark parser, and it does not try to be: it covers what a
 * note to listeners uses, and anything it does not understand (a table, raw
 * HTML) comes through as the plain text that was written, never dropped.
 * Pure Kotlin, so it is tested on the JVM; the drawing is in
 * `ui/announcements/MarkdownContent.kt`.
 */
object MarkdownBlocks {

    sealed interface Block {
        data class Heading(val level: Int, val text: List<Span>) : Block
        data class Paragraph(val text: List<Span>) : Block

        /** A list item. [marker] is "1." for a numbered one, null for a bullet; [depth] is 0 or 1. */
        data class Item(val text: List<Span>, val marker: String?, val depth: Int) : Block
        data class Quote(val text: List<Span>) : Block
        data class Image(val url: String, val alt: String) : Block
        data class Code(val text: String) : Block
        data object Divider : Block
    }

    data class Span(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
        val link: String? = null,
    )

    private val HEADING = Regex("^(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val DIVIDER = Regex("^([-*_])(\\s*\\1){2,}$")
    private val IMAGE = Regex("^!\\[([^\\]]*)]\\(\\s*(\\S+?)(?:\\s+\"[^\"]*\")?\\s*\\)$")
    private val BULLET = Regex("^( *)[-*+]\\s+(.*)$")
    private val NUMBERED = Regex("^( *)(\\d{1,3})[.)]\\s+(.*)$")
    private val QUOTE = Regex("^>\\s?(.*)$")

    fun parse(markdown: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val lines = markdown.replace("\r\n", "\n").split('\n')
        val paragraph = StringBuilder()
        val quote = StringBuilder()
        // The item being built, so an indented line under it continues it.
        var item: Triple<StringBuilder, String?, Int>? = null

        fun flush() {
            if (paragraph.isNotBlank()) blocks += Block.Paragraph(inline(paragraph.toString().trim()))
            paragraph.clear()
            if (quote.isNotBlank()) blocks += Block.Quote(inline(quote.toString().trim()))
            quote.clear()
            item?.let { (text, marker, depth) -> blocks += Block.Item(inline(text.toString().trim()), marker, depth) }
            item = null
        }

        var index = 0
        while (index < lines.size) {
            val raw = lines[index]
            val line = raw.trim()
            index++

            if (line.startsWith("```")) {
                flush()
                val code = StringBuilder()
                while (index < lines.size && !lines[index].trim().startsWith("```")) {
                    if (code.isNotEmpty()) code.append('\n')
                    code.append(lines[index])
                    index++
                }
                index++ // the closing fence, or past the end
                blocks += Block.Code(code.toString().trimEnd())
                continue
            }
            if (line.isEmpty()) {
                flush()
                continue
            }
            val heading = HEADING.matchEntire(line)
            if (heading != null) {
                flush()
                blocks += Block.Heading(heading.groupValues[1].length, inline(heading.groupValues[2]))
                continue
            }
            if (DIVIDER.matches(line)) {
                flush()
                blocks += Block.Divider
                continue
            }
            val image = IMAGE.matchEntire(line)
            if (image != null) {
                flush()
                blocks += Block.Image(url = image.groupValues[2], alt = image.groupValues[1])
                continue
            }
            val bullet = BULLET.matchEntire(raw.trimEnd())
            val numbered = NUMBERED.matchEntire(raw.trimEnd())
            if (bullet != null || numbered != null) {
                flush()
                val indent = (bullet?.groupValues?.get(1) ?: numbered!!.groupValues[1]).length
                val marker = numbered?.let { "${it.groupValues[2]}." }
                val text = bullet?.groupValues?.get(2) ?: numbered!!.groupValues[3]
                item = Triple(StringBuilder(text), marker, if (indent >= 2) 1 else 0)
                continue
            }
            val quoted = QUOTE.matchEntire(line)
            if (quoted != null) {
                if (paragraph.isNotBlank() || item != null) flush()
                if (quote.isNotEmpty()) quote.append(' ')
                quote.append(quoted.groupValues[1])
                continue
            }

            val current = item
            if (current != null && raw.startsWith("  ")) {
                // An indented line continues the list item above it.
                current.first.append(' ').append(line)
                continue
            }
            if (current != null || quote.isNotEmpty()) flush()
            if (paragraph.isNotEmpty()) paragraph.append(' ')
            paragraph.append(line)
        }
        flush()
        return blocks
    }

    /** The inline styles of one block's text. */
    fun inline(text: String): List<Span> {
        val spans = mutableListOf<Span>()
        appendInline(text, spans, Span(""))
        return merge(spans)
    }

    private fun appendInline(text: String, out: MutableList<Span>, base: Span) {
        var bold = base.bold
        var italic = base.italic
        var strike = base.strike
        val buffer = StringBuilder()

        fun emit() {
            if (buffer.isNotEmpty()) {
                out += base.copy(text = buffer.toString(), bold = bold, italic = italic, strike = strike)
                buffer.clear()
            }
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length && text[i + 1] in ESCAPABLE -> {
                    buffer.append(text[i + 1])
                    i += 2
                }
                c == '`' -> {
                    val close = text.indexOf('`', i + 1)
                    if (close > i + 1) {
                        emit()
                        out += base.copy(text = text.substring(i + 1, close), bold = bold, italic = italic, strike = strike, code = true)
                        i = close + 1
                    } else {
                        buffer.append(c)
                        i++
                    }
                }
                c == '[' -> {
                    val link = linkAt(text, i)
                    if (link != null) {
                        emit()
                        appendInline(
                            link.label, out,
                            base.copy(bold = bold, italic = italic, strike = strike, link = link.url)
                        )
                        i = link.end
                    } else {
                        buffer.append(c)
                        i++
                    }
                }
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val marker = text.substring(i, i + 2)
                    if (bold || text.indexOf(marker, i + 2) > i + 2) {
                        emit()
                        bold = !bold
                    } else {
                        buffer.append(marker)
                    }
                    i += 2
                }
                text.startsWith("~~", i) -> {
                    if (strike || text.indexOf("~~", i + 2) > i + 2) {
                        emit()
                        strike = !strike
                    } else {
                        buffer.append("~~")
                    }
                    i += 2
                }
                c == '*' || c == '_' -> {
                    // An underscore inside a word (snake_case) is just a character.
                    val inWord = c == '_' &&
                        (i > 0 && text[i - 1].isLetterOrDigit()) && (i + 1 < text.length && text[i + 1].isLetterOrDigit())
                    if (!inWord && (italic || text.indexOf(c, i + 1) > i + 1)) {
                        emit()
                        italic = !italic
                    } else {
                        buffer.append(c)
                    }
                    i++
                }
                else -> {
                    buffer.append(c)
                    i++
                }
            }
        }
        emit()
    }

    private data class Link(val label: String, val url: String, val end: Int)

    /** `[label](url)` starting at [start], or null when the brackets do not close as a link. */
    private fun linkAt(text: String, start: Int): Link? {
        var depth = 0
        var close = -1
        for (j in start until text.length) {
            when (text[j]) {
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) {
                        close = j
                        break
                    }
                }
            }
        }
        if (close < 0 || close + 1 >= text.length || text[close + 1] != '(') return null
        val end = text.indexOf(')', close + 2)
        if (end < 0) return null
        val url = text.substring(close + 2, end).trim().substringBefore(' ')
        if (url.isEmpty()) return null
        return Link(text.substring(start + 1, close), url, end + 1)
    }

    /** Neighbouring spans with the same style become one, so a screen reader reads whole words. */
    private fun merge(spans: List<Span>): List<Span> {
        val merged = mutableListOf<Span>()
        for (span in spans) {
            if (span.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null && last.copy(text = "") == span.copy(text = "")) {
                merged[merged.lastIndex] = last.copy(text = last.text + span.text)
            } else {
                merged += span
            }
        }
        return merged
    }

    /** The text of [spans] with every style dropped: for a title or a screen reader. */
    fun plain(spans: List<Span>): String = spans.joinToString("") { it.text }

    private const val ESCAPABLE = "\\`*_{}[]()#+-.!~>"
}
