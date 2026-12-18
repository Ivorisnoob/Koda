package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryIndexTest {

    @Test
    fun `accented and folded letters sort with their base letter`() {
        assertEquals("edith piaf", librarySortKey("  Édith Piaf "))
        assertEquals("orjan", librarySortKey("Ørjan"))
        assertEquals("aether", librarySortKey("Æther"))
        assertEquals("strasse", librarySortKey("Straße"))
    }

    @Test
    fun `index letters follow the key's order`() {
        assertEquals("#", libraryIndexLetter(librarySortKey("2Pac")))
        assertEquals("#", libraryIndexLetter(librarySortKey("(What's the Story)")))
        assertEquals("#", libraryIndexLetter(""))
        assertEquals("E", libraryIndexLetter(librarySortKey("Édith Piaf")))
        assertEquals("•", libraryIndexLetter(librarySortKey("Кино")))
        assertEquals("•", libraryIndexLetter(librarySortKey("宇多田ヒカル")))
    }

    @Test
    fun `sections list only present letters at their first row`() {
        val keys = listOf("2pac", "abba", "adele", "beck", "edith", "кино")
            .map { librarySortKey(it) }
        assertEquals(
            listOf(
                IndexSection("#", 3),
                IndexSection("A", 4),
                IndexSection("B", 6),
                IndexSection("E", 7),
                IndexSection("•", 8)
            ),
            indexSections(keys, firstItemIndex = 3)
        )
    }

    @Test
    fun `a letter is never offered twice`() {
        assertEquals(
            listOf(IndexSection("A", 0), IndexSection("B", 1)),
            indexSections(listOf("a", "b", "a"))
        )
    }

    @Test
    fun `the section under a scrolled row`() {
        val sections = listOf(IndexSection("A", 2), IndexSection("C", 10), IndexSection("M", 25))
        assertEquals(0, sectionAt(sections, 0))
        assertEquals(0, sectionAt(sections, 9))
        assertEquals(1, sectionAt(sections, 10))
        assertEquals(1, sectionAt(sections, 24))
        assertEquals(2, sectionAt(sections, 400))
        assertEquals(-1, sectionAt(emptyList(), 3))
    }

    @Test
    fun `a sorted list reads sections in index order`() {
        val names = listOf("Zara", "émilie", "Adele", "9 Lives", "Ørjan", "Кино", "beck")
        val keys = names.map { librarySortKey(it) }.sorted()
        assertEquals(
            listOf("#", "A", "B", "E", "O", "Z", "•"),
            indexSections(keys).map { it.letter }
        )
    }

    @Test
    fun `sorting by the folded name, stable for equal keys`() {
        val names = listOf("beck", "Émilie", "Adele", "BECK", "emilie")
        assertEquals(
            listOf("Adele", "beck", "BECK", "Émilie", "emilie"),
            names.sortedByLibraryKey { it }
        )
    }
}
