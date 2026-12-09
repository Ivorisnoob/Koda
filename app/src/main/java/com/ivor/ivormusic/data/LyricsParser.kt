package com.ivor.ivormusic.data

import org.w3c.dom.Element
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import kotlin.math.roundToLong

/** Converts every supported provider format into the one model consumed by the player. */
internal object LyricsParser {
    private val lrcLineTag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val enhancedWordTag = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val qrcLine = Regex("""^\[(\d{1,9}),(\d{1,9})](.*)$""")
    private val qrcWord = Regex("""(.*?)\((\d{1,9}),(\d{1,9})(?:,\d{1,9})?\)""")
    private val metadataLine = Regex("""^\[[A-Za-z]{1,12}:.*]$""")
    private val whitespace = Regex("""\s+""")

    fun parse(content: String): ParsedLyrics? {
        val normalized = normalize(content)
        if (normalized.isBlank()) return null

        return when {
            isTtml(normalized) -> parseTtml(normalized)
            isQrc(normalized) -> parseQrc(normalized)
            lrcLineTag.containsMatchIn(normalized) -> parseLrc(normalized)
            normalized.startsWith("<") || normalized.startsWith("{") || normalized.startsWith("[") -> null
            else -> parsePlain(normalized)
        }?.takeIf { parsed -> parsed.lines.any { it.text.isNotBlank() } }
    }

    private fun normalize(content: String): String =
        content
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("&apos;", "'")
            .trim()

    private fun isTtml(content: String): Boolean =
        content.startsWith("<", ignoreCase = true) &&
            (content.contains("<tt", ignoreCase = true) ||
                content.contains("http://www.w3.org/ns/ttml", ignoreCase = true))

    private fun isQrc(content: String): Boolean =
        content.contains("<QrcInfos", ignoreCase = true) ||
            content.contains("LyricContent=", ignoreCase = true) ||
            content.lineSequence().any { line ->
                qrcLine.matchEntire(line.trim())?.groupValues?.getOrNull(3)?.let(qrcWord::containsMatchIn) == true
            }

    fun parseLrc(content: String): ParsedLyrics? {
        val lines = mutableListOf<LrcLine>()
        var hasWordTiming = false

        normalize(content).lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || metadataLine.matches(line)) return@forEach

            val occurrenceTimes = mutableListOf<Long>()
            var contentStart = 0
            while (true) {
                val match = lrcLineTag.matchAt(line, contentStart) ?: break
                occurrenceTimes += lrcTime(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                contentStart = match.range.last + 1
                while (contentStart < line.length && line[contentStart].isWhitespace()) contentStart++
            }
            if (occurrenceTimes.isEmpty() || contentStart >= line.length) return@forEach

            val lyricText = line.substring(contentStart)
            val wordMatches = enhancedWordTag.findAll(lyricText).toList()
            if (wordMatches.isEmpty()) {
                val text = lyricText.trim()
                if (text.isNotEmpty()) occurrenceTimes.forEach { lines += LrcLine(it, text) }
                return@forEach
            }

            val primaryTime = occurrenceTimes.first()
            val spans = mutableListOf<LrcContentSpan>()
            val firstTag = wordMatches.first()
            if (firstTag.range.first > 0) {
                val prefix = lyricText.substring(0, firstTag.range.first)
                if (prefix.isNotBlank()) {
                    spans += LrcContentSpan(
                        timeMs = primaryTime,
                        text = prefix,
                        durationMs = (wordTime(firstTag) - primaryTime).coerceAtLeast(0L)
                    )
                }
            }

            wordMatches.forEachIndexed { index, match ->
                val textStart = match.range.last + 1
                val textEnd = wordMatches.getOrNull(index + 1)?.range?.first ?: lyricText.length
                if (textStart >= textEnd) return@forEachIndexed
                val segment = lyricText.substring(textStart, textEnd)
                if (segment.isEmpty()) return@forEachIndexed
                val startMs = wordTime(match)
                val endMs = wordMatches.getOrNull(index + 1)?.let(::wordTime)
                spans += LrcContentSpan(
                    timeMs = startMs,
                    text = segment,
                    durationMs = endMs?.minus(startMs)?.coerceAtLeast(0L) ?: 0L
                )
            }

            val displayText = enhancedWordTag.replace(lyricText, "").trim()
            if (displayText.isBlank()) return@forEach
            hasWordTiming = hasWordTiming || spans.isNotEmpty()
            lines += LrcLine(primaryTime, displayText, spans)
            occurrenceTimes.drop(1).forEach { lines += LrcLine(it, displayText) }
        }

        if (lines.isEmpty()) return null
        val completed = completeDurations(lines)
        return ParsedLyrics(
            lines = completed,
            syncType = if (hasWordTiming) LyricsSyncType.WORD else LyricsSyncType.LINE
        )
    }

    private fun parseQrc(content: String): ParsedLyrics? {
        val lyricContent = extractQrcContent(content)
        val parsed = mutableListOf<LrcLine>()

        lyricContent.lineSequence().forEach { rawLine ->
            val match = qrcLine.matchEntire(rawLine.trim()) ?: return@forEach
            val lineStart = match.groupValues[1].toLongOrNull() ?: return@forEach
            val body = match.groupValues[3]
            val spans = qrcWord.findAll(body).mapNotNull { wordMatch ->
                val text = wordMatch.groupValues[1]
                if (text.isEmpty()) return@mapNotNull null
                val start = wordMatch.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val duration = wordMatch.groupValues[3].toLongOrNull() ?: 0L
                LrcContentSpan(start, text, duration)
            }.toList()
            if (spans.isEmpty()) return@forEach
            parsed += LrcLine(
                timeMs = lineStart,
                text = spans.joinToString(separator = "") { it.text }.trim(),
                contentSpans = spans
            )
        }

        if (parsed.isEmpty()) return null
        return ParsedLyrics(completeDurations(parsed), LyricsSyncType.WORD)
    }

    private fun extractQrcContent(content: String): String {
        val marker = Regex("""LyricContent\s*=\s*\"""", RegexOption.IGNORE_CASE).find(content) ?: return content
        val start = marker.range.last + 1
        val end = content.indexOf('"', start)
        if (end < 0) return content
        return content.substring(start, end)
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }

    private fun parseTtml(content: String): ParsedLyrics? {
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { isXIncludeAware = false }
                runCatching { setExpandEntityReferences(false) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
                runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
            }
            val document = factory.newDocumentBuilder().parse(InputSource(StringReader(content)))
            val root = document.documentElement
            val baseFrameRate = attributeEndingWith(root, "frameRate")
                ?.toDoubleOrNull()
                ?.takeIf { it > 0 }
                ?: 30.0
            val frameRateMultiplier = attributeEndingWith(root, "frameRateMultiplier")
                ?.split(whitespace)
                ?.mapNotNull { it.toDoubleOrNull() }
                ?.takeIf { it.size == 2 && it[1] != 0.0 }
                ?.let { it[0] / it[1] }
                ?: 1.0
            val frameRate = (baseFrameRate * frameRateMultiplier).coerceAtLeast(1.0)
            val tickRate = attributeEndingWith(root, "tickRate")
                ?.toDoubleOrNull()
                ?.takeIf { it > 0 }
                ?: frameRate
            val parsed = mutableListOf<LrcLine>()
            val lineAgents = mutableListOf<String?>()
            val elements = document.getElementsByTagName("*")

            // Who sings: `<ttm:agent type="person|group" xml:id="v1"/>` in the
            // head, and `ttm:agent="v1"` on each line.
            val groupAgents = mutableSetOf<String>()
            for (index in 0 until elements.length) {
                val agent = elements.item(index) as? Element ?: continue
                if (!agent.tagName.substringAfter(':').equals("agent", ignoreCase = true)) continue
                val id = attributeEndingWith(agent, "id") ?: continue
                if (attributeEndingWith(agent, "type").equals("group", ignoreCase = true)) groupAgents += id
            }

            // Each line's timed words, read first for the whole document so
            // the spacing rule below can be chosen once for all of it.
            val paragraphs = mutableListOf<Pair<Element, List<TtmlWord>>>()
            for (index in 0 until elements.length) {
                val paragraph = elements.item(index) as? Element ?: continue
                if (!paragraph.tagName.endsWith("p", ignoreCase = true)) continue
                val words = mutableListOf<TtmlWord>()
                collectTtmlWords(paragraph, inBackground = false, words)
                paragraphs += paragraph to words
            }
            // [scar December 2026, #369] Apple's TTML puts a space between two
            // words and none between the syllables of one ("es|press|o"), and
            // that space is the only sign of where a word ends. Spacing was
            // guessed instead, between any two letters, which split every
            // syllable-timed word apart and lost the space after a comma. The
            // guess is kept only for a document with no space between any two
            // spans, where it is all there is.
            val marksWordBreaks = paragraphs.any { (_, words) -> words.any { it.spaceAfter } }

            for ((paragraph, words) in paragraphs) {
                val begin = attributeEndingWith(paragraph, "begin") ?: continue
                val lineStart = parseTtmlTime(begin, tickRate, frameRate) ?: continue
                val lineEnd = resolveElementEnd(paragraph, lineStart, tickRate, frameRate)
                    .takeIf { it > lineStart }
                    ?: lineStart + 5_000L

                fun spansOf(background: Boolean): List<LrcContentSpan> {
                    val voiceWords = words.filter { it.background == background && it.text.isNotBlank() }
                    val spans = voiceWords.mapIndexed { wordIndex, word ->
                        val rawSpanStart = attributeEndingWith(word.element, "begin")
                            ?.let { parseTtmlTime(it, tickRate, frameRate) }
                            ?: lineStart
                        val spanStart = normalizeChildTime(rawSpanStart, lineStart, lineEnd, lineStart)
                        val rawSpanEnd = resolveElementEnd(word.element, rawSpanStart, tickRate, frameRate)
                        val spanEnd = normalizeChildTime(rawSpanEnd, lineStart, lineEnd, lineEnd)
                            .coerceAtLeast(spanStart)
                        val spaced = marksWordBreaks && word.spaceAfter && wordIndex < voiceWords.lastIndex
                        LrcContentSpan(
                            timeMs = spanStart,
                            text = if (spaced) "${word.text} " else word.text,
                            durationMs = (spanEnd - spanStart).coerceAtLeast(0L)
                        )
                    }
                    return if (marksWordBreaks) spans else repairWordSpacing(spans)
                }

                var wordSpans = spansOf(background = false)
                var backgroundSpans = spansOf(background = true)
                // A line sung only in the background is the line.
                if (wordSpans.isEmpty()) {
                    wordSpans = backgroundSpans
                    backgroundSpans = emptyList()
                }
                val text = if (wordSpans.isNotEmpty()) {
                    joinSpanText(wordSpans)
                } else {
                    paragraph.textContent.replace(whitespace, " ").trim()
                }
                if (text.isBlank()) continue
                parsed += LrcLine(
                    timeMs = lineStart,
                    text = text,
                    contentSpans = wordSpans,
                    background = backgroundSpans,
                    backgroundText = joinSpanText(backgroundSpans)
                )
                lineAgents += attributeEndingWith(paragraph, "agent")
            }

            if (parsed.isEmpty()) null else {
                val voices = assignLyricVoices(lineAgents, groupAgents)
                val voiced = parsed.mapIndexed { i, line -> line.copy(voice = voices[i]) }
                val completed = completeDurations(voiced)
                ParsedLyrics(
                    lines = completed,
                    syncType = if (completed.any { it.contentSpans.isNotEmpty() }) LyricsSyncType.WORD else LyricsSyncType.LINE
                )
            }
        }.getOrNull()
    }

    /**
     * A timed leaf span of a TTML line: its text with the edges trimmed,
     * whether it is a background vocal, and whether the document puts
     * whitespace between it and the next word of the same voice.
     */
    private class TtmlWord(val element: Element, val text: String, val background: Boolean) {
        var spaceAfter = false
    }

    /**
     * The timed words under [parent] in document order. Whitespace only counts
     * between two words of the same voice: indentation before a line's first
     * word or after its last says nothing, and the space around a background
     * group belongs to the main words either side of it.
     */
    private fun collectTtmlWords(
        parent: Element,
        inBackground: Boolean,
        words: MutableList<TtmlWord>,
        pendingSpace: MutableMap<Boolean, Boolean> = mutableMapOf()
    ) {
        fun add(word: TtmlWord, leadingSpace: Boolean) {
            val previous = words.lastOrNull { it.background == word.background }
            if (previous != null && (pendingSpace[word.background] == true || leadingSpace)) previous.spaceAfter = true
            pendingSpace[word.background] = false
            words += word
        }

        val children = parent.childNodes
        for (index in 0 until children.length) {
            when (val child = children.item(index)) {
                is Element -> {
                    val background = inBackground ||
                        attributeEndingWith(child, "role").equals("x-bg", ignoreCase = true)
                    val isSpan = child.tagName.endsWith("span", ignoreCase = true)
                    val hasTiming = attributeEndingWith(child, "begin") != null
                    if (isSpan && hasTiming && !hasTimedSpanDescendant(child)) {
                        val raw = child.textContent.orEmpty()
                        val text = raw.replace(whitespace, " ").trim()
                        if (text.isEmpty()) {
                            if (raw.isNotEmpty()) pendingSpace[background] = true
                            continue
                        }
                        add(TtmlWord(child, text, background), leadingSpace = raw.first().isWhitespace())
                        if (raw.last().isWhitespace()) pendingSpace[background] = true
                    } else {
                        collectTtmlWords(child, background, words, pendingSpace)
                    }
                }
                is org.w3c.dom.Text -> {
                    val raw = child.data.orEmpty()
                    if (raw.isNotEmpty() && raw.isBlank()) pendingSpace[inBackground] = true
                }
            }
        }
    }

    private fun joinSpanText(spans: List<LrcContentSpan>): String =
        spans.joinToString(separator = "") { it.text }.replace(whitespace, " ").trim()

    private fun hasTimedSpanDescendant(element: Element): Boolean {
        val children = element.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.tagName.endsWith("span", ignoreCase = true) && attributeEndingWith(child, "begin") != null) {
                return true
            }
            if (hasTimedSpanDescendant(child)) return true
        }
        return false
    }

    private fun resolveElementEnd(element: Element, startMs: Long, tickRate: Double, frameRate: Double): Long {
        attributeEndingWith(element, "end")?.let { parseTtmlTime(it, tickRate, frameRate) }?.let { return it }
        attributeEndingWith(element, "dur")?.let { parseTtmlTime(it, tickRate, frameRate) }?.let { return startMs + it }
        return startMs
    }

    private fun normalizeChildTime(raw: Long, lineStart: Long, lineEnd: Long, fallback: Long): Long {
        if (raw < 0L) return fallback
        val lineDuration = (lineEnd - lineStart).coerceAtLeast(0L)
        val isProbablyRelative = raw < lineStart - 250L && raw <= lineDuration + 1_000L
        val adjusted = if (isProbablyRelative) lineStart + raw else raw
        return adjusted.coerceIn(lineStart.coerceAtLeast(0L), lineEnd.coerceAtLeast(lineStart))
    }

    private fun attributeEndingWith(element: Element, suffix: String): String? {
        val attributes = element.attributes ?: return null
        for (index in 0 until attributes.length) {
            val item = attributes.item(index)
            if (item.nodeName.substringAfter(':').equals(suffix, ignoreCase = true)) {
                return item.nodeValue?.takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun parseTtmlTime(value: String, tickRate: Double, frameRate: Double): Long? {
        val time = value.trim().replace(';', ':')
        return when {
            time.endsWith("ms", ignoreCase = true) -> time.dropLast(2).toDoubleOrNull()?.roundToLong()
            time.endsWith("h", ignoreCase = true) -> time.dropLast(1).toDoubleOrNull()?.times(3_600_000.0)?.roundToLong()
            time.endsWith("m", ignoreCase = true) -> time.dropLast(1).toDoubleOrNull()?.times(60_000.0)?.roundToLong()
            time.endsWith("s", ignoreCase = true) -> time.dropLast(1).toDoubleOrNull()?.times(1_000.0)?.roundToLong()
            time.endsWith("t", ignoreCase = true) -> time.dropLast(1).toDoubleOrNull()?.div(tickRate)?.times(1_000.0)?.roundToLong()
            time.endsWith("f", ignoreCase = true) -> time.dropLast(1).toDoubleOrNull()?.div(frameRate)?.times(1_000.0)?.roundToLong()
            ':' in time -> {
                val parts = time.split(':')
                when (parts.size) {
                    2 -> {
                        val minutes = parts[0].toDoubleOrNull() ?: return null
                        val seconds = parts[1].toDoubleOrNull() ?: return null
                        ((minutes * 60.0 + seconds) * 1_000.0).roundToLong()
                    }
                    3 -> {
                        val hours = parts[0].toDoubleOrNull() ?: return null
                        val minutes = parts[1].toDoubleOrNull() ?: return null
                        val seconds = parts[2].toDoubleOrNull() ?: return null
                        ((hours * 3_600.0 + minutes * 60.0 + seconds) * 1_000.0).roundToLong()
                    }
                    4 -> {
                        val hours = parts[0].toDoubleOrNull() ?: return null
                        val minutes = parts[1].toDoubleOrNull() ?: return null
                        val seconds = parts[2].toDoubleOrNull() ?: return null
                        val frames = parts[3].toDoubleOrNull() ?: return null
                        ((hours * 3_600.0 + minutes * 60.0 + seconds + frames / frameRate) * 1_000.0).roundToLong()
                    }
                    else -> null
                }
            }
            else -> time.toDoubleOrNull()?.times(1_000.0)?.roundToLong()
        }
    }

    private fun repairWordSpacing(spans: List<LrcContentSpan>): List<LrcContentSpan> {
        if (spans.size < 2) return spans
        return spans.mapIndexed { index, span ->
            if (index == 0) return@mapIndexed span
            val previous = spans[index - 1].text.lastOrNull()
            val current = span.text.firstOrNull()
            // A word may end in a vowel mark (Arabic harakat, Hebrew points,
            // Indic vowel signs), which is neither a letter nor a digit: read
            // as punctuation, it ran the next word straight into this one.
            val needsSpace = previous?.isWordCharacter() == true && current?.isWordCharacter() == true &&
                !isUnspacedScript(previous) && !isUnspacedScript(current) &&
                !span.text.startsWith(' ') && !spans[index - 1].text.endsWith(' ')
            if (needsSpace) span.copy(text = " ${span.text}") else span
        }
    }

    private fun Char.isWordCharacter(): Boolean =
        isLetterOrDigit() || Character.getType(this).toByte() in markTypes

    private val markTypes = setOf(
        Character.NON_SPACING_MARK,
        Character.COMBINING_SPACING_MARK,
        Character.ENCLOSING_MARK
    )

    /** Scripts written without spaces between words, so timed spans are never spaced. */
    private fun isUnspacedScript(char: Char): Boolean =
        Character.UnicodeScript.of(char.code) in setOf(
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.THAI,
            Character.UnicodeScript.LAO,
            Character.UnicodeScript.KHMER,
            Character.UnicodeScript.MYANMAR
        )

    private fun parsePlain(content: String): ParsedLyrics? {
        val lines = content.lineSequence()
            .map { it.replace(whitespace, " ").trim() }
            .filter { it.isNotBlank() && !metadataLine.matches(it) }
            .map { LrcLine(timeMs = -1L, text = it) }
            .toList()
        return lines.takeIf { it.isNotEmpty() }?.let { ParsedLyrics(it, LyricsSyncType.PLAIN) }
    }

    private fun completeDurations(lines: List<LrcLine>): List<LrcLine> {
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
        return sorted.mapIndexed { lineIndex, line ->
            if (line.contentSpans.isEmpty()) return@mapIndexed line
            val nextLineTime = sorted.getOrNull(lineIndex + 1)?.timeMs?.takeIf { it > line.timeMs } ?: line.timeMs + 5_000L
            line.copy(
                contentSpans = completeSpanDurations(line.contentSpans, nextLineTime),
                background = completeSpanDurations(line.background, nextLineTime)
            )
        }
    }

    private fun completeSpanDurations(spans: List<LrcContentSpan>, nextLineTime: Long): List<LrcContentSpan> {
        val sortedSpans = spans.sortedBy { it.timeMs }
        return sortedSpans.mapIndexed { spanIndex, span ->
            val fallbackEnd = sortedSpans.getOrNull(spanIndex + 1)?.timeMs ?: nextLineTime
            if (span.durationMs > 0L) span else span.copy(
                durationMs = (fallbackEnd - span.timeMs).coerceIn(80L, 10_000L)
            )
        }
    }

    private fun lrcTime(minutes: String, seconds: String, fraction: String): Long {
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLongOrNull()?.times(100L) ?: 0L
            2 -> fraction.toLongOrNull()?.times(10L) ?: 0L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return (minutes.toLongOrNull() ?: 0L) * 60_000L +
            (seconds.toLongOrNull() ?: 0L) * 1_000L + millis
    }

    private fun wordTime(match: MatchResult): Long =
        lrcTime(match.groupValues[1], match.groupValues[2], match.groupValues[3])
}
