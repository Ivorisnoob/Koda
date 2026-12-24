package com.ivor.ivormusic.data.playerlayout

/*
 * What the pieces people bring themselves are made of: their words, photos,
 * shapes and stickers. Ids are saved and frozen, like the rest of a layout.
 */

/** The face a text piece is set in. */
enum class LayoutFont(val id: String) {
    BOLD("bold"),
    CLEAN("clean"),
    SERIF("serif"),
    TYPEWRITER("mono"),
    HANDWRITTEN("script");

    companion object {
        fun fromId(id: String?): LayoutFont = entries.firstOrNull { it.id == id } ?: BOLD
    }
}

/** The stickers Koda draws. */
enum class LayoutSticker(val id: String) {
    CAT_SLEEPING("cat_sleeping"),
    CAT_SITTING("cat_sitting"),
    HEART("heart"),
    STAR("star"),
    SPARKLES("sparkles"),
    NOTE("note"),
    VINYL("vinyl"),
    CASSETTE("cassette"),
    HEADPHONES("headphones"),
    BOLT("bolt"),
    MOON("moon"),
    CLOUD("cloud"),
    RAINBOW("rainbow"),
    SMILE("smile"),
    FLOWER("flower");

    /** Koda's cat wears its own coat, so it takes no colour. */
    val isCat: Boolean get() = this == CAT_SLEEPING || this == CAT_SITTING

    companion object {
        fun fromId(id: String?): LayoutSticker = entries.firstOrNull { it.id == id } ?: HEART
    }
}

/** What a text piece can say about the song, as it is written in the text. */
enum class SongWord(val token: String) {
    TITLE("{title}"),
    ARTIST("{artist}"),
    ALBUM("{album}"),
}

object LayoutText {
    const val MAX_LENGTH = 200

    private val tokens = Regex(SongWord.entries.joinToString("|") { Regex.escape(it.token) }, RegexOption.IGNORE_CASE)

    /**
     * [text] with the song's own words in it. One pass over the original, so a
     * song whose title is "{artist}" is shown as it is called.
     */
    fun fill(text: String, wordFor: (SongWord) -> String): String =
        tokens.replace(text) { found ->
            wordFor(SongWord.entries.first { it.token.equals(found.value, ignoreCase = true) })
        }.trim()
}
