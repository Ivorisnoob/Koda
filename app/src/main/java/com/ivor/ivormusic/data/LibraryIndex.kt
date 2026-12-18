package com.ivor.ivormusic.data

import java.text.Normalizer
import java.util.Locale

/**
 * The key the Library sorts names by, and the A–Z index reads its letters from.
 *
 * Accents are stripped and a few letters that do not decompose are spelled out,
 * so "Édith Piaf" sorts and indexes under E and "Ørjan" under O, which is where
 * a listener scrolling the alphabet looks for them. A plain lowercase key put
 * every accented name after Z, in a run the index could not label.
 */
fun librarySortKey(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    val stripped = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
    val folded = StringBuilder(stripped.length)
    for (char in stripped) {
        when (char) {
            'æ', 'Æ' -> folded.append("ae")
            'œ', 'Œ' -> folded.append("oe")
            'ø', 'Ø' -> folded.append('o')
            'ß' -> folded.append("ss")
            'ł', 'Ł' -> folded.append('l')
            'đ', 'Đ' -> folded.append('d')
            'þ', 'Þ' -> folded.append("th")
            'ı' -> folded.append('i')
            else -> folded.append(char)
        }
    }
    return folded.toString().lowercase(Locale.ROOT)
}

private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** The section for numbers and symbols, which sort before A. */
const val INDEX_SYMBOLS = "#"

/**
 * The section for every name past Z: other scripts, which a Latin index has no
 * letters for. Last because those names sort last, so the index stays in the
 * same order as the list it jumps through.
 */
const val INDEX_OTHER = "•"

/**
 * The index letter for a [librarySortKey]. Names that sort before "a" (digits,
 * punctuation) share [INDEX_SYMBOLS], names past "z" share [INDEX_OTHER].
 * Because the buckets follow the key's own order, a list sorted by key reads
 * the sections in index order with no section split in two.
 */
fun libraryIndexLetter(sortKey: String): String {
    val first = sortKey.firstOrNull() ?: return INDEX_SYMBOLS
    return when {
        first in 'a'..'z' -> first.uppercaseChar().toString()
        first < 'a' -> INDEX_SYMBOLS
        else -> INDEX_OTHER
    }
}

/** One letter of the A–Z index and the list position its first name sits at. */
data class IndexSection(val letter: String, val firstItem: Int)

/**
 * The sections of a list whose rows are already sorted by [keys]. Only letters
 * that are present come back, as the index never offers a letter that leads
 * nowhere. [firstItemIndex] is where the sorted rows start in the list, past
 * any headers above them.
 */
fun indexSections(keys: List<String>, firstItemIndex: Int = 0): List<IndexSection> {
    val sections = ArrayList<IndexSection>()
    // First appearance only: a list that is not quite in key order (two names
    // equal under the key but not as typed) must not offer a letter twice.
    val seen = HashSet<String>()
    keys.forEachIndexed { position, key ->
        val letter = libraryIndexLetter(key)
        if (seen.add(letter)) sections += IndexSection(letter, firstItemIndex + position)
    }
    return sections
}

/**
 * The section the list item at [itemIndex] belongs to, for lighting the index
 * as the list scrolls by hand. Before the first section (a header is on top)
 * it is the first section; -1 only when there are no sections at all.
 */
fun sectionAt(sections: List<IndexSection>, itemIndex: Int): Int {
    if (sections.isEmpty()) return -1
    var low = 0
    var high = sections.lastIndex
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (sections[mid].firstItem <= itemIndex) low = mid else high = mid - 1
    }
    return low
}

/**
 * This list in [librarySortKey] order of [name], each key worked out once
 * rather than on every comparison (folding a name is not free, and a sort
 * compares each one many times). Stable, so equal keys keep their order.
 */
inline fun <T> List<T>.sortedByLibraryKey(name: (T) -> String): List<T> =
    map { it to librarySortKey(name(it)) }
        .sortedBy { it.second }
        .map { it.first }
