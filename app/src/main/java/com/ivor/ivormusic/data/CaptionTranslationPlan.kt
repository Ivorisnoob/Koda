package com.ivor.ivormusic.data

import java.text.BreakIterator
import java.text.Collator
import java.util.Locale

/**
 * How a caption track is translated a stretch at a time.
 *
 * YouTube translates text, not timings, and auto-generated captions cut
 * sentences wherever the line was full. So the cues are read back into
 * sentences, sent as passages of a few sentences each (about a minute of
 * speech), and every translated sentence is laid over the cues it came from,
 * in proportion to how much of the original each one held.
 *
 * A passage is only asked for once playback is close to it ([nextPassage]): a
 * two-hour talk is more than a hundred passages, and most of a video that is
 * opened is never watched.
 *
 * Pure, so the JVM suite can hold it. Used from one coroutine.
 */
class CaptionTranslationPlan(sourceCues: List<VttCue>) {

    private class Passage(val sentences: List<List<VttCue>>) {
        val startMs = sentences.first().first().startMs
        val endMs = sentences.last().last().endMs
        val text = sentences.joinToString("\n") { sentence -> sentence.joinToString(" ") { it.text } }
    }

    private val passages: List<Passage>
    private val translated: Array<List<VttCue>?>

    init {
        val sentences = sentencesOf(
            sourceCues.oneAtATime()
                .map { it.copy(text = it.text.replace(WHITESPACE, " ").trim()) }
                // A cue of notes or dashes has nothing to translate.
                .filter { cue -> cue.text.any(Char::isLetterOrDigit) }
        )
        passages = buildList {
            var gathered = mutableListOf<List<VttCue>>()
            var length = 0
            sentences.forEach { sentence ->
                val size = sentence.sumOf { it.text.length + 1 }
                if (gathered.isNotEmpty() && length + size > PASSAGE_CHARS) {
                    add(Passage(gathered))
                    gathered = mutableListOf()
                    length = 0
                }
                gathered += sentence
                length += size
            }
            if (gathered.isNotEmpty()) add(Passage(gathered))
        }
        translated = arrayOfNulls(passages.size)
    }

    val isEmpty: Boolean get() = passages.isEmpty()

    val isComplete: Boolean get() = translated.all { it != null }

    /** Every cue translated so far, in order. */
    val cues: List<VttCue> get() = translated.flatMap { it.orEmpty() }

    /**
     * The passage to translate next for someone watching at [positionMs]: the
     * one being said, or the first to begin within [aheadMs]. Null when those
     * are all done.
     */
    fun nextPassage(positionMs: Long, aheadMs: Long): Int? =
        passages.indices.firstOrNull { index ->
            translated[index] == null &&
                passages[index].endMs > positionMs &&
                passages[index].startMs <= positionMs + aheadMs
        }

    /** The next passage still to translate after [passage], however far off. */
    fun passageAfter(passage: Int): Int? =
        (passage + 1..passages.lastIndex).firstOrNull { translated[it] == null }

    /** Leaves [passage] in its own words: YouTube won't translate this one. */
    fun keepOriginal(passage: Int) {
        translated[passage] = passages[passage].sentences.flatten()
    }

    /** What to have translated for a passage: one sentence on each line. */
    fun textOf(passage: Int): String = passages[passage].text

    /** Lays [translation] of [passage] over its cues; [language] is what it is in. */
    fun fill(passage: Int, translation: String, language: String) {
        val sentences = passages[passage].sentences
        val lines = translation.lines().map(String::trim).filter(String::isNotEmpty)
        translated[passage] = if (lines.size == sentences.size) {
            sentences.flatMapIndexed { index, cues -> layOver(cues, lines[index], language) }
        } else {
            // Speech without punctuation comes back as one paragraph. The
            // passage is then the unit, which bounds how far a line can drift.
            layOver(sentences.flatten(), lines.joinToString(" "), language)
        }
    }

    internal companion object {
        /** About a minute of speech, and well inside what one request takes. */
        const val PASSAGE_CHARS = 900

        /** Unpunctuated speech is cut into stretches of about this length. */
        private const val SENTENCE_CHARS = 220

        /** A silence this long ends a sentence whatever its punctuation says. */
        private const val SILENCE_MS = 2_500L

        private val WHITESPACE = Regex("\\s+")
        private val SENTENCE_END = Regex("[.!?…。！？।؟۔][\"'”’»)\\]」』]*$")

        /** Languages written without spaces, whose words need finding. */
        private val UNSPACED = setOf("zh", "ja", "th", "lo", "km", "my")

        private fun sentencesOf(cues: List<VttCue>): List<List<VttCue>> = buildList {
            var sentence = mutableListOf<VttCue>()
            var length = 0
            cues.forEachIndexed { index, cue ->
                sentence += cue
                length += cue.text.length + 1
                val next = cues.getOrNull(index + 1)
                if (next == null || SENTENCE_END.containsMatchIn(cue.text) ||
                    length >= SENTENCE_CHARS || next.startMs - cue.endMs >= SILENCE_MS
                ) {
                    add(sentence)
                    sentence = mutableListOf()
                    length = 0
                }
            }
        }

        /**
         * [text] split over [cues] by how much of the original each held. A
         * translation with fewer words than there are cues stays up whole for
         * all of them rather than leaving the last ones blank.
         */
        fun layOver(cues: List<VttCue>, text: String, language: String): List<VttCue> {
            if (text.isBlank()) return emptyList()
            val unspaced = language.substringBefore('-') in UNSPACED
            val words = if (unspaced) wordsWithoutSpaces(text, language) else text.split(WHITESPACE)
            if (words.size < cues.size) {
                return listOf(VttCue(cues.first().startMs, cues.last().endMs, text))
            }
            val total = cues.sumOf { it.text.length }.coerceAtLeast(1)
            var said = 0
            var from = 0
            return cues.mapIndexed { index, cue ->
                said += cue.text.length
                val cuesLeft = cues.lastIndex - index
                val to = if (cuesLeft == 0) {
                    words.size
                } else {
                    (words.size * said / total).coerceIn(from + 1, words.size - cuesLeft)
                }
                val part = words.subList(from, to).joinToString(if (unspaced) "" else " ").trim()
                from = to
                cue.copy(text = part)
            }.filter { it.text.isNotEmpty() }
        }

        private fun wordsWithoutSpaces(text: String, language: String): List<String> {
            val breaks = BreakIterator.getWordInstance(Locale.forLanguageTag(language))
            breaks.setText(text)
            return buildList {
                var start = breaks.first()
                var end = breaks.next()
                while (end != BreakIterator.DONE) {
                    val piece = text.substring(start, end)
                    // Punctuation stays with the word before it, so no line
                    // opens with a full stop.
                    if (isNotEmpty() && piece.none(Char::isLetterOrDigit)) {
                        this[lastIndex] = last() + piece
                    } else {
                        add(piece)
                    }
                    start = end
                    end = breaks.next()
                }
            }
        }
    }
}

/**
 * These cues with each one gone by the time the next begins. Auto-generated
 * lines stay up while the next is already being said, and the overlay draws
 * one cue at a time, so the later one would wait unseen. Two that begin
 * together, such as two people speaking at once, become one.
 */
fun List<VttCue>.oneAtATime(): List<VttCue> {
    val ordered = groupBy { it.startMs }.toSortedMap().map { (start, together) ->
        VttCue(start, together.maxOf { it.endMs }, together.joinToString("\n") { it.text })
    }
    return ordered.mapIndexed { index, cue ->
        val next = ordered.getOrNull(index + 1)?.startMs?.takeIf { it > cue.startMs }
        if (next != null && next < cue.endMs) cue.copy(endMs = next) else cue
    }
}

/** One language captions can be translated into. [code] is YouTube's. */
data class CaptionLanguage(val code: String, val name: String)

object CaptionLanguages {

    /**
     * The languages YouTube's own Auto-translate menu and its translation of
     * comments both take. Kept as a list because `/player` names its languages
     * only for the caption URL's translation, which is not always the one used.
     */
    private val CODES = listOf(
        "af", "ak", "sq", "am", "ar", "hy", "as", "ay", "az", "bn", "eu", "be", "bho", "bs", "bg", "my",
        "ca", "ceb", "zh-Hans", "zh-Hant", "co", "hr", "cs", "da", "dv", "nl", "en", "eo", "et", "ee",
        "fil", "fi", "fr", "gl", "lg", "ka", "de", "el", "gn", "gu", "ht", "ha", "haw", "iw", "hi", "hmn",
        "hu", "is", "ig", "id", "ga", "it", "ja", "jv", "kn", "kk", "km", "rw", "ko", "kri", "ku", "ky",
        "lo", "la", "lv", "ln", "lt", "lb", "mk", "mg", "ms", "ml", "mt", "mi", "mr", "mn", "ne", "nso",
        "no", "ny", "or", "om", "ps", "fa", "pl", "pt", "pa", "qu", "ro", "ru", "sm", "sa", "gd", "sr",
        "sn", "sd", "si", "sk", "sl", "so", "st", "es", "su", "sw", "sv", "tg", "ta", "tt", "te", "th",
        "ti", "ts", "tr", "tk", "uk", "ur", "ug", "uz", "vi", "cy", "fy", "xh", "yi", "yo", "zu",
    )

    /** What [code] is called in the app's own language. */
    fun nameOf(code: String, locale: Locale = Locale.getDefault()): String =
        Locale.forLanguageTag(code).getDisplayName(locale)
            .ifBlank { code }
            .replaceFirstChar { it.titlecase(locale) }

    /**
     * The menu: the language last translated into, then the phone's own, then
     * everything else by name. The language the captions are already in is
     * left out.
     */
    fun menu(
        sourceLanguage: String?,
        lastUsed: String?,
        deviceLanguages: List<String>,
        locale: Locale = Locale.getDefault(),
    ): List<CaptionLanguage> {
        val offered = CODES.filterNot { sourceLanguage != null && sameLanguage(it, sourceLanguage) }
        val first = (listOfNotNull(lastUsed) + deviceLanguages)
            .mapNotNull { wanted -> offered.firstOrNull { sameLanguage(it, wanted) } }
            .distinct()
        val collator = Collator.getInstance(locale)
        val rest = (offered - first.toSet())
            .map { CaptionLanguage(it, nameOf(it, locale)) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
        return first.map { CaptionLanguage(it, nameOf(it, locale)) } + rest
    }

    /**
     * The languages [query] could mean, those starting with it first. Found by
     * the name shown, the language's own name, English or its code, and without
     * needing the accents: "espanol", "Spanish" and "es" are all Spanish.
     */
    fun <T> search(languages: List<T>, query: String, codeOf: (T) -> String, nameOf: (T) -> String): List<T> {
        val wanted = plain(query)
        if (wanted.isEmpty()) return languages
        return languages.mapNotNull { language ->
            val code = codeOf(language)
            val own = Locale.forLanguageTag(code)
            val names = listOf(nameOf(language), own.getDisplayName(own), own.getDisplayName(Locale.ENGLISH)).map(::plain)
            when {
                code.equals(wanted, ignoreCase = true) || names.any { it.startsWith(wanted) } -> language to 0
                names.any { wanted in it } -> language to 1
                else -> null
            }
        }.sortedBy { it.second }.map { it.first }
    }

    /**
     * The [count] of [languages] worth showing first: the one in use, the
     * phone's own, English, then the video's order. They keep that video order
     * among themselves, so the short list reads like the long one.
     */
    fun <T> likely(
        languages: List<T>,
        count: Int,
        deviceLanguages: List<String>,
        codeOf: (T) -> String,
        inUse: (T) -> Boolean,
    ): List<T> {
        if (languages.size <= count) return languages
        val wanted = deviceLanguages + "en"
        fun rank(language: T): Int {
            if (inUse(language)) return -1
            val match = wanted.indexOfFirst { sameLanguage(codeOf(language), it) }
            return if (match < 0) wanted.size else match
        }
        return languages.indices.sortedBy { rank(languages[it]) }.take(count).sorted().map { languages[it] }
    }

    /** [text] as it is compared in a search: lower case, no accents. */
    fun plain(text: String): String =
        java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD)
            .replace(ACCENTS, "")
            .lowercase(Locale.ROOT)

    private val ACCENTS = Regex("\\p{Mn}+")

    /**
     * "en-GB" is English; simplified and traditional Chinese are two choices.
     * Going through Locale also settles the codes YouTube spells the old way
     * (Hebrew's "iw").
     */
    private fun sameLanguage(a: String, b: String): Boolean {
        val first = Locale.forLanguageTag(a)
        val second = Locale.forLanguageTag(b)
        if (spokenIn(first) != spokenIn(second)) return false
        return first.language != "zh" || writtenIn(first) == writtenIn(second)
    }

    /** Phones say Bokmål or Nynorsk where YouTube says Norwegian. */
    private fun spokenIn(locale: Locale): String =
        if (locale.language == "nb" || locale.language == "nn") "no" else locale.language

    private fun writtenIn(chinese: Locale): String = chinese.script.ifEmpty {
        if (chinese.country in setOf("TW", "HK", "MO")) "Hant" else "Hans"
    }
}

/**
 * The track an automatic translation starts from: the one [showing], else the
 * author's own captions in the language spoken (the one YouTube transcribed),
 * else that transcript, else whatever there is. Null when none can be.
 */
fun captionTranslationSource(tracks: List<CaptionTrack>, showing: CaptionTrack?): CaptionTrack? {
    val usable = tracks.filter { it.canTranslate }
    showing?.copy(translatedTo = null)?.takeIf { it in usable }?.let { return it }
    val transcript = usable.firstOrNull { it.isAutoGenerated } ?: return usable.firstOrNull()
    val spoken = transcript.languageCode.substringBefore('-')
    return usable.firstOrNull { !it.isAutoGenerated && it.languageCode.substringBefore('-') == spoken }
        ?: transcript
}
