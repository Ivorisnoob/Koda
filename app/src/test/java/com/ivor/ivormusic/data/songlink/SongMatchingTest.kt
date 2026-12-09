package com.ivor.ivormusic.data.songlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongMatchingTest {

    private fun query(title: String, vararg artists: String, seconds: Long = 200, upload: Boolean = false) =
        SongQuery(title, artists.toList(), seconds * 1000, upload)

    private fun candidate(title: String, artist: String, seconds: Long = 200) =
        MatchCandidate(title, artist, seconds * 1000, "https://example.com/$title")

    private fun matches(q: SongQuery, c: MatchCandidate) = SongMatcher.score(q, c) != null

    @Test fun normalizeFoldsCaseAccentsAndPunctuation() {
        assertEquals("beyonce halo", SongText.normalize("Beyoncé — HALO!"))
        assertEquals("dont stop me now", SongText.normalize("Don’t Stop Me Now"))
        assertEquals("simon and garfunkel", SongText.normalize("Simon & Garfunkel"))
        assertEquals("abc123", SongText.normalize("ＡＢＣ１２３"))
    }

    @Test fun normalizeKeepsMarksOnIndicScripts() {
        // A Devanagari vowel sign is part of the word; dropping it would merge different words.
        val word = "तुम ही हो"
        assertEquals(word, SongText.normalize(word))
        assertTrue(SongText.similarity("तुम", "तम") < 1.0)
    }

    @Test fun emojiOnlyTitlesCompareAsWritten() {
        assertEquals(1.0, SongText.similarity("🔥🔥🔥", "🔥🔥🔥"), 0.0)
        assertTrue(SongText.similarity("🔥🔥🔥", "💔💔💔") < 0.5)
        assertNotNull(SongMatcher.score(query("🔥🔥🔥", "Someone"), candidate("🔥🔥🔥", "Someone")))
        assertNull(SongMatcher.score(query("🔥🔥🔥", "Someone"), candidate("💔", "Someone")))
    }

    @Test fun cjkTitlesMatchWithoutSpaces() {
        assertTrue(matches(query("夜に駆ける", "YOASOBI"), candidate("夜に駆ける", "YOASOBI")))
        assertFalse(matches(query("夜に駆ける", "YOASOBI"), candidate("群青", "YOASOBI")))
        assertTrue(matches(query("소주 한 잔", "임창정"), candidate("소주한잔", "임창정")))
    }

    @Test fun featuresMoveFromTitleToArtists() {
        val parsed = TitleParser.parse("Under Pressure (feat. David Bowie)")
        assertEquals("Under Pressure", parsed.core)
        assertEquals(listOf("David Bowie"), parsed.featured)
        val tail = TitleParser.parse("Stay ft. Justin Bieber & Someone")
        assertEquals("Stay", tail.core)
        assertEquals(listOf("Justin Bieber", "Someone"), tail.featured)
        assertTrue(matches(query("Stay (feat. Justin Bieber)", "The Kid LAROI"), candidate("STAY", "The Kid LAROI & Justin Bieber")))
    }

    @Test fun uploadNoiseIsDropped() {
        assertEquals("Espresso", TitleParser.parse("Espresso (Official Video)").core)
        assertEquals("Espresso", TitleParser.parse("Espresso [Official Music Video] (Lyrics) 【MV】").core)
        assertEquals("Espresso", TitleParser.parse("Sabrina Carpenter - Espresso (Official Audio)", listOf("Sabrina Carpenter")).core)
        assertTrue(matches(query("Sabrina Carpenter - Espresso (Official Video)", "SabrinaCarpenterVEVO", seconds = 175, upload = true),
            candidate("Espresso", "Sabrina Carpenter", 175)))
        // A channel that is not the artist: the title's "Artist - Song" names them.
        assertTrue(matches(query("Adele - Hello (Official Music Video)", "Some Uploads", seconds = 367, upload = true),
            candidate("Hello", "Adele", 295 + 60)))
        assertFalse(matches(query("Adele - Hello", "Some Uploads", upload = true), candidate("Hello", "Lionel Richie")))
    }

    @Test fun bracketsWithoutATagStayInTheTitle() {
        assertEquals("(I Can't Get No) Satisfaction", TitleParser.parse("(I Can't Get No) Satisfaction").core)
        assertTrue(matches(query("(I Can't Get No) Satisfaction", "The Rolling Stones"),
            candidate("(I Can't Get No) Satisfaction - Mono", "The Rolling Stones")))
    }

    @Test fun neutralTagsDoNotBlockAMatch() {
        val q = query("Bohemian Rhapsody", "Queen")
        assertTrue(matches(q, candidate("Bohemian Rhapsody - Remastered 2011", "Queen")))
        assertTrue(matches(q, candidate("Bohemian Rhapsody (2011 Remaster)", "Queen")))
        assertTrue(matches(query("Blinding Lights (Radio Edit)", "The Weeknd"), candidate("Blinding Lights", "The Weeknd")))
        assertTrue(matches(query("Song (Explicit)", "Artist"), candidate("Song", "Artist")))
    }

    @Test fun versionsMustAgree() {
        val studio = query("Bohemian Rhapsody", "Queen")
        assertFalse(matches(studio, candidate("Bohemian Rhapsody (Live Aid)", "Queen")))
        assertFalse(matches(studio, candidate("Bohemian Rhapsody - Live At Wembley", "Queen")))
        assertFalse(matches(query("Espresso (Sped Up)", "Sabrina Carpenter"), candidate("Espresso", "Sabrina Carpenter")))
        assertFalse(matches(query("Song", "A"), candidate("Song (Slowed + Reverb)", "A")))
        assertFalse(matches(query("Song", "A"), candidate("Song (Instrumental)", "A")))
        assertTrue(matches(query("Song - Live", "A"), candidate("Song (Live)", "A")))
        assertTrue(matches(query("All Too Well (Taylor's Version)", "Taylor Swift"), candidate("All Too Well (Taylor’s Version)", "Taylor Swift")))
        assertFalse(matches(query("All Too Well", "Taylor Swift"), candidate("All Too Well (Taylor's Version)", "Taylor Swift")))
    }

    @Test fun remixesMustBeByTheSameHand() {
        val q = query("Titanium (Alesso Remix)", "David Guetta")
        assertTrue(matches(q, candidate("Titanium (Alesso Remix)", "David Guetta")))
        assertFalse(matches(q, candidate("Titanium (Nicky Romero Remix)", "David Guetta")))
        assertFalse(matches(q, candidate("Titanium", "David Guetta")))
        assertTrue(matches(query("Song (Extended Mix)", "A"), candidate("Song - Extended Mix", "A")))
        assertTrue(matches(query("Song (Original Mix)", "A"), candidate("Song", "A")))
    }

    @Test fun artistMustMatch() {
        assertFalse(matches(query("Hello", "Adele"), candidate("Hello", "Lionel Richie")))
        assertTrue(matches(query("Hello", "Adele - Topic"), candidate("Hello", "Adele")))
        assertTrue(matches(query("Thunderstruck", "AC/DC"), candidate("Thunderstruck", "ACDC")))
        assertTrue(matches(query("Bonita", "J Balvin", "Jowell & Randy"), candidate("Bonita", "J Balvin, Jowell & Randy")))
        assertTrue(matches(query("Halo", "Beyonce"), candidate("Halo", "Beyoncé")))
    }

    @Test fun lengthMustAgree() {
        val q = query("Song", "Artist", seconds = 200)
        assertTrue(matches(q, candidate("Song", "Artist", 203)))
        assertTrue(matches(q, candidate("Song", "Artist", 209)))
        assertFalse(matches(q, candidate("Song", "Artist", 230)))
        // An upload may carry an intro, so it is allowed further.
        assertTrue(matches(query("Song", "Artist", seconds = 220, upload = true), candidate("Song", "Artist", 200)))
    }

    @Test fun unknownArtistNeedsExactTitleAndLength() {
        val q = SongQuery("Clair de Lune", emptyList(), 300_000)
        assertNotNull(SongMatcher.score(q, candidate("Clair de Lune", "Claude Debussy", 301)))
        assertNull(SongMatcher.score(q, candidate("Clair de Lune", "Claude Debussy", 310)))
        assertNull(SongMatcher.score(q, candidate("Clair de la Lune", "Someone", 300)))
        assertNull(SongMatcher.score(SongQuery("Clair de Lune", emptyList(), 0), candidate("Clair de Lune", "X", 300)))
    }

    @Test fun similarTitlesBelowTheBarAreLeftOut() {
        assertFalse(matches(query("Love Story", "Taylor Swift"), candidate("Love Song", "Taylor Swift")))
        assertFalse(matches(query("Yesterday", "The Beatles"), candidate("Yesterday Once More", "The Beatles")))
    }

    @Test fun bestPicksTheConfidentMatch() {
        val q = query("Espresso", "Sabrina Carpenter", seconds = 175)
        val best = SongMatcher.best(q, listOf(
            candidate("Espresso (Sped Up)", "Sabrina Carpenter", 150),
            candidate("Espresso", "Some Tribute Band", 175),
            candidate("Espresso", "Sabrina Carpenter", 175),
        ))
        assertEquals("Espresso", best?.title)
        assertEquals("Sabrina Carpenter", best?.artist)
        assertNull(SongMatcher.best(q, emptyList()))
    }

    @Test fun strangeInputNeverThrows() {
        val titles = listOf(
            "", " ", "()", "[]", "(Live)", "-", " - - - ", "feat.", "ft. ", "((((", "))))", "【", "\u0000​",
            "a".repeat(5000), "🎵".repeat(500), "Song (feat.)", "Song - ", " - Song", "\uD83D", "ⓐⓑⓒ",
            "Song (Remix) (Live) [Acoustic] - Instrumental - Sped Up", "Ünïcödé Tïtlé", "قلبي", "שלום", "Ελλάδα",
        )
        for (t in titles) {
            TitleParser.parse(t)
            SongText.normalize(t)
            SongText.similarity(t, t)
            SongLinkQueries.searchTitle(t, listOf("Artist"))
            SongMatcher.score(query(t, "Artist"), candidate(t, "Artist"))
            SongMatcher.score(SongQuery(t, emptyList(), 0), candidate(t, ""))
        }
    }
}
