package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {
    @Test
    fun enhancedLrcPreservesTextAndWordTiming() {
        val parsed = LyricsParser.parse(
            """
            [00:01.00]<00:01.00>Hello <00:01.50>world!
            [00:03.00]Next line
            """.trimIndent()
        )!!

        assertEquals(LyricsSyncType.WORD, parsed.syncType)
        assertEquals("Hello world!", parsed.lines.first().text)
        assertEquals(listOf("Hello ", "world!"), parsed.lines.first().contentSpans.map { it.text })
        assertEquals(500L, parsed.lines.first().contentSpans.first().durationMs)
        assertTrue(parsed.lines.first().contentSpans.last().durationMs > 0L)
    }

    @Test
    fun standardLrcKeepsEveryRepeatedTimestamp() {
        val parsed = LyricsParser.parse("[00:01.00][00:04.25]Same line")!!

        assertEquals(LyricsSyncType.LINE, parsed.syncType)
        assertEquals(listOf(1_000L, 4_250L), parsed.lines.map { it.timeMs })
        assertTrue(parsed.lines.all { it.contentSpans.isEmpty() })
    }

    @Test
    fun qrcProducesWordDurations() {
        val parsed = LyricsParser.parse("[1000,1200]Hello(1000,500) world(1500,700)")!!

        assertEquals(LyricsSyncType.WORD, parsed.syncType)
        assertEquals("Hello world", parsed.lines.single().text)
        assertEquals(listOf(500L, 700L), parsed.lines.single().contentSpans.map { it.durationMs })
    }

    @Test
    fun ttmlRepairsLatinWordSpacingAndReadsTiming() {
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div><p begin="1s" end="3s">
                <span begin="1s" end="2s">Hello</span><span begin="2s" end="3s">world</span>
              </p></div></body>
            </tt>
            """.trimIndent()
        )!!

        assertEquals(LyricsSyncType.WORD, parsed.syncType)
        assertEquals("Hello world", parsed.lines.single().text)
        assertEquals(listOf(1_000L, 2_000L), parsed.lines.single().contentSpans.map { it.timeMs })
        assertEquals(listOf(1_000L, 1_000L), parsed.lines.single().contentSpans.map { it.durationMs })
    }

    @Test
    fun ttmlSpacesAWordEndingInAVowelMark() {
        // The first word ends in a fatha, a mark rather than a letter.
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div><p begin="1s" end="3s">
                <span begin="1s" end="2s">للعالمينَ</span><span begin="2s" end="3s">يا</span>
              </p></div></body>
            </tt>
            """.trimIndent()
        )!!

        assertEquals("للعالمينَ يا", parsed.lines.single().text)
    }

    @Test
    fun ttmlLeavesThaiSpansUnspaced() {
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div><p begin="1s" end="3s">
                <span begin="1s" end="2s">รัก</span><span begin="2s" end="3s">เธอ</span>
              </p></div></body>
            </tt>
            """.trimIndent()
        )!!

        assertEquals("รักเธอ", parsed.lines.single().text)
    }

    @Test
    fun plainTextRemainsUnsynced() {
        val parsed = LyricsParser.parse("First line\nSecond line")!!

        assertEquals(LyricsSyncType.PLAIN, parsed.syncType)
        assertEquals(listOf(-1L, -1L), parsed.lines.map { it.timeMs })
    }

    @Test
    fun ttmlJoinsSyllablesAndKeepsTheSpacesBetweenWords() {
        // Shaped as Apple's TTML is (#369): a space between two words, none
        // between the syllables of one, and none after a comma's word to guess.
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-internal" itunes:timing="Word">
              <body><div><p begin="1s" end="4s"><span begin="1s" end="1.4s">Pour</span> <span begin="1.4s" end="1.6s">an</span> <span begin="1.6s" end="1.8s">es</span><span begin="1.8s" end="2s">press</span><span begin="2s" end="2.4s">o,</span> <span begin="2.6s" end="3s">please</span></p></div></body>
            </tt>
            """.trimIndent()
        )!!

        val line = parsed.lines.single()
        assertEquals("Pour an espresso, please", line.text)
        assertEquals(listOf("Pour ", "an ", "es", "press", "o, ", "please"), line.contentSpans.map { it.text })
        assertTrue(line.background.isEmpty())
    }

    @Test
    fun ttmlIndentationAroundALineIsNotASpaceBetweenWords() {
        // Whitespace before the first word and after the last says nothing
        // about word breaks, so this document still has its spacing guessed.
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="1s" end="3s">
                  <span begin="1s" end="2s">Hello</span><span begin="2s" end="3s">world</span>
                </p>
              </div></body>
            </tt>
            """.trimIndent()
        )!!

        assertEquals("Hello world", parsed.lines.single().text)
    }

    @Test
    fun ttmlPutsBackgroundVocalsOnTheirOwnLine() {
        // Apple's shapes: a background word opening the line and overlapping its
        // first main word, and a background phrase closing it.
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body><div>
                <p begin="55.444s" end="57.5s"><span ttm:role="x-bg"><span begin="55.444s" end="56.086s">(Yes)</span></span><span begin="55.711s" end="56s">I</span> <span begin="56s" end="56.5s">know</span></p>
                <p begin="60s" end="64s"><span begin="60s" end="60.5s">Turn</span> <span begin="60.5s" end="61s">it</span> <span begin="61s" end="62s">up</span> <span ttm:role="x-bg"><span begin="61.5s" end="62s">(Turn</span> <span begin="62s" end="62.5s">it</span> <span begin="62.5s" end="63s">up)</span></span></p>
              </div></body>
            </tt>
            """.trimIndent()
        )!!

        val (first, second) = parsed.lines
        assertEquals("I know", first.text)
        assertEquals(listOf(55_711L, 56_000L), first.contentSpans.map { it.timeMs })
        assertEquals("(Yes)", first.backgroundText)
        assertEquals(listOf(55_444L), first.background.map { it.timeMs })
        assertEquals(listOf(642L), first.background.map { it.durationMs })

        assertEquals("Turn it up", second.text)
        assertEquals("(Turn it up)", second.backgroundText)
        assertEquals(listOf(61_500L, 62_000L, 62_500L), second.background.map { it.timeMs })
    }

    @Test
    fun ttmlLineSungOnlyInTheBackgroundIsTheLine() {
        val parsed = LyricsParser.parse(
            """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body><div><p begin="1s" end="3s"><span ttm:role="x-bg"><span begin="1s" end="2s">(Ooh</span> <span begin="2s" end="3s">yeah)</span></span></p></div></body>
            </tt>
            """.trimIndent()
        )!!

        val line = parsed.lines.single()
        assertEquals("(Ooh yeah)", line.text)
        assertEquals(2, line.contentSpans.size)
        assertTrue(line.background.isEmpty())
        assertEquals("", line.backgroundText)
    }
}
