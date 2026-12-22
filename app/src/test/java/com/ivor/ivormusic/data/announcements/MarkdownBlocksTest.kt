package com.ivor.ivormusic.data.announcements

import com.ivor.ivormusic.data.announcements.MarkdownBlocks.Block
import com.ivor.ivormusic.data.announcements.MarkdownBlocks.Span
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownBlocksTest {

    @Test
    fun `blocks are read in order`() {
        val blocks = MarkdownBlocks.parse(
            """
            ## A heading

            First line
            joins the second.

            - One
            - Two
              continues
              1. Nested

            > Quoted
            > on two lines

            ![Tree](announcements/tree.png)

            ***

            ```
            code here
            ```
            """.trimIndent()
        )
        assertEquals(
            listOf(
                Block.Heading(2, listOf(Span("A heading"))),
                Block.Paragraph(listOf(Span("First line joins the second."))),
                Block.Item(listOf(Span("One")), null, 0),
                Block.Item(listOf(Span("Two continues")), null, 0),
                Block.Item(listOf(Span("Nested")), "1.", 1),
                Block.Quote(listOf(Span("Quoted on two lines"))),
                Block.Image("announcements/tree.png", "Tree"),
                Block.Divider,
                Block.Code("code here"),
            ),
            blocks
        )
    }

    @Test
    fun `inline styles and links`() {
        assertEquals(
            listOf(
                Span("Hi "),
                Span("bold", bold = true),
                Span(" and "),
                Span("soft", italic = true),
                Span(", "),
                Span("code", code = true),
                Span(", "),
                Span("old", strike = true),
                Span(" and "),
                Span("a ", link = "https://koda.app"),
                Span("link", bold = true, link = "https://koda.app"),
                Span("."),
            ),
            MarkdownBlocks.inline("Hi **bold** and *soft*, `code`, ~~old~~ and [a **link**](https://koda.app).")
        )
    }

    @Test
    fun `what is not markup stays as written`() {
        assertEquals(listOf(Span("snake_case_name and 2 * 3")), MarkdownBlocks.inline("snake_case_name and 2 * 3"))
        assertEquals(listOf(Span("an **unclosed bold")), MarkdownBlocks.inline("an **unclosed bold"))
        assertEquals(listOf(Span("[not a link] (x)")), MarkdownBlocks.inline("[not a link] (x)"))
        assertEquals(listOf(Span("*literal*")), MarkdownBlocks.inline("\\*literal\\*"))
    }
}
