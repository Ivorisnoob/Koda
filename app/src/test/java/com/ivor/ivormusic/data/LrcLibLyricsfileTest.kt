package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcLibLyricsfileTest {

    // Cut from LRCLIB's answer for Espresso (December 2026), as it sends it.
    private val espresso = """
        version: "1.0"
        metadata:
          title: Espresso
          artist: Sabrina Carpenter
          album: Espresso
          duration_ms: 175459
        lines:
        - text: "That's that me espresso "
          start_ms: 16774
          end_ms: 18890
          words:
          - text: "That's "
            start_ms: 16774
            end_ms: 17049
          - text: "that "
            start_ms: 17049
            end_ms: 17315
          - text: "me "
            start_ms: 17315
            end_ms: 17585
          - text: es
            start_ms: 17585
            end_ms: 17883
          - text: press
            start_ms: 17883
            end_ms: 18182
          - text: "o "
            start_ms: 18182
            end_ms: 18890
        - text: "I know I Mountain Dew it for ya "
          start_ms: 55711
          end_ms: 57793
          words:
          - text: "I "
            start_ms: 55711
            end_ms: 55961
          - text: "know "
            start_ms: 55961
            end_ms: 56279
        - text: "(Yes) "
          start_ms: 55444
          end_ms: 56086
          words:
          - text: "(Yes) "
            start_ms: 55444
            end_ms: 56086
        - text: "Holy shit "
          start_ms: 83968
          end_ms: 84683
          words:
          - text: "Holy "
            start_ms: 83968
            end_ms: 84275
          - text: "shit "
            start_ms: 84275
            end_ms: 84683
    """.trimIndent()

    @Test
    fun wordsKeepTheirSpacesAndSyllablesJoin() {
        val parsed = LrcLibLyricsfile.parse(espresso)!!
        assertEquals(LyricsSyncType.WORD, parsed.syncType)
        val line = parsed.lines[0]
        assertEquals(16774L, line.timeMs)
        assertEquals("That's that me espresso", line.text)
        assertEquals(listOf("That's ", "that ", "me ", "es", "press", "o"), line.contentSpans.map { it.text })
        assertEquals(298L, line.contentSpans[3].durationMs)
    }

    @Test
    fun aParenthesisedLineOverTheOneBeforeIsItsBackground() {
        val parsed = LrcLibLyricsfile.parse(espresso)!!
        assertEquals(listOf("That's that me espresso", "I know I Mountain Dew it for ya", "Holy shit"), parsed.lines.map { it.text })
        val line = parsed.lines[1]
        assertEquals("(Yes)", line.backgroundText)
        assertEquals(55444L, line.background.single().timeMs)
        assertEquals(642L, line.background.single().durationMs)
        assertTrue(parsed.lines[2].background.isEmpty())
    }

    @Test
    fun aParenthesisedLineOnItsOwnStaysALine() {
        val parsed = LrcLibLyricsfile.parse(
            """
            lines:
            - text: "Hello "
              start_ms: 1000
              end_ms: 2000
              words:
              - text: "Hello "
                start_ms: 1000
                end_ms: 2000
            - text: "(Ooh) "
              start_ms: 2500
              end_ms: 3000
              words:
              - text: "(Ooh) "
                start_ms: 2500
                end_ms: 3000
            """.trimIndent()
        )!!
        assertEquals(listOf("Hello", "(Ooh)"), parsed.lines.map { it.text })
        assertTrue(parsed.lines[0].background.isEmpty())
    }

    @Test
    fun quotedEscapesAreRead() {
        val parsed = LrcLibLyricsfile.parse(
            """
            lines:
            - text: 'It''s \"here\" '
              start_ms: 10
              end_ms: 20
              words:
              - text: "\"here\" "
                start_ms: 10
                end_ms: 20
            """.trimIndent()
        )!!
        assertEquals("It's \\\"here\\\"", parsed.lines[0].text)
        assertEquals("\"here\"", parsed.lines[0].contentSpans[0].text)
    }

    @Test
    fun somethingElseIsNotRead() {
        assertNull(LrcLibLyricsfile.parse("[00:01.00]Just a line"))
        assertNull(LrcLibLyricsfile.parse("lines:\n- text: \"Hi\"\n  start_ms: soon\n"))
    }
}
