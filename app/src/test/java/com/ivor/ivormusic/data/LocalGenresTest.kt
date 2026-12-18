package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalGenresTest {

    @Test
    fun `plain tag is one genre`() {
        assertEquals(listOf("Indie Pop"), parseGenreTag("  Indie   Pop "))
    }

    @Test
    fun `semicolons pipes and NULs separate genres`() {
        assertEquals(listOf("Rock", "Pop", "Jazz"), parseGenreTag("Rock; Pop|Jazz"))
        assertEquals(listOf("Rock", "Pop"), parseGenreTag("Rock\u0000Pop"))
    }

    @Test
    fun `slashes and commas stay part of the name`() {
        assertEquals(listOf("Hip-Hop/Rap"), parseGenreTag("Hip-Hop/Rap"))
        assertEquals(listOf("Folk, World, & Country"), parseGenreTag("Folk, World, & Country"))
    }

    @Test
    fun `ID3v1 numbers resolve to names`() {
        assertEquals(listOf("Rock"), parseGenreTag("17"))
        assertEquals(listOf("Rock"), parseGenreTag("(17)"))
        assertEquals(listOf("Rock", "Ambient"), parseGenreTag("(17)(26)"))
        assertEquals(listOf("Synthpop"), parseGenreTag("(147)"))
    }

    @Test
    fun `words after an ID3v1 number refine it`() {
        assertEquals(listOf("Rock Opera"), parseGenreTag("(17)Rock Opera"))
    }

    @Test
    fun `ID3v1 shorthands and the bracket escape`() {
        assertEquals(listOf("Remix", "Cover"), parseGenreTag("(RX)(CR)"))
        assertEquals(listOf("(Live)"), parseGenreTag("((Live)"))
        assertEquals(listOf("(Live) Recordings"), parseGenreTag("(Live) Recordings"))
    }

    @Test
    fun `unknown numbers and placeholders name nothing`() {
        assertEquals(emptyList<String>(), parseGenreTag("(200)"))
        assertEquals(emptyList<String>(), parseGenreTag("(133)"))
        assertEquals(emptyList<String>(), parseGenreTag("<unknown>"))
        assertEquals(emptyList<String>(), parseGenreTag("Unknown Genre"))
        assertEquals(emptyList<String>(), parseGenreTag("  "))
        assertEquals(emptyList<String>(), parseGenreTag(null))
    }

    @Test
    fun `a year-like number outside the table is kept as written`() {
        assertEquals(listOf("2000"), parseGenreTag("2000"))
    }

    @Test
    fun `the same genre twice in one tag comes back once`() {
        assertEquals(listOf("Rock"), parseGenreTag("Rock; rock;(17)"))
    }

    @Test
    fun `grouping merges spellings and takes the most used one`() {
        val tags = listOf("hip-hop", "Hip-Hop", "Hip-Hop", "Rock; Hip-Hop", null, "")
        val groups = groupByGenre(tags.indices.toList()) { tags[it] }
        assertEquals(listOf("Hip-Hop", "Rock"), groups.map { it.first })
        assertEquals(listOf(0, 1, 2, 3), groups[0].second)
        assertEquals(listOf(3), groups[1].second)
    }

    @Test
    fun `genres sort by their library key`() {
        val tags = listOf("Électro", "Ambient", "Zouk", "80s Pop")
        val groups = groupByGenre(tags) { it }
        assertEquals(listOf("80s Pop", "Ambient", "Électro", "Zouk"), groups.map { it.first })
    }

    @Test
    fun `songs in a genre read artist by artist in album order`() {
        val songs = listOf(
            song("b2", artist = "Beta", album = "One", track = 2),
            song("a1", artist = "alpha", album = "Two", track = 1),
            song("b1", artist = "Beta", album = "One", track = 1),
            song("a0", artist = "Alpha", album = "One", track = 5),
            song("x", artist = "Gamma", album = "One", track = 1, genre = "Jazz"),
            song("b1", artist = "Beta", album = "One", track = 1)
        )
        val genres = songs.groupSongsByGenre()
        assertEquals(listOf("Jazz", "Rock"), genres.map { it.first })
        assertEquals(listOf("a0", "a1", "b1", "b2"), genres[1].second.map { it.id })
    }

    private fun song(
        id: String,
        artist: String,
        album: String,
        track: Int,
        genre: String = "Rock"
    ) = Song(
        id = id,
        title = id,
        artist = artist,
        album = album,
        duration = 0,
        source = SongSource.LOCAL,
        trackNumber = track,
        genre = genre
    )
}
