package org.cashero.ai.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesHeadingsBulletsNumberedAndParagraphs() {
        val md = """
            ### Release Info
            - **Version:** `v3.1.42`
            * Built cleanly
            1. Tap **Install**
            Plain summary line
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(5, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(3, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Release Info", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.Bullet)
        assertTrue(blocks[2] is MarkdownBlock.Bullet)
        assertTrue(blocks[3] is MarkdownBlock.Numbered)
        assertEquals("1", (blocks[3] as MarkdownBlock.Numbered).number)
        assertTrue(blocks[4] is MarkdownBlock.Paragraph)
    }

    @Test
    fun stripsEmDashesAndMarkdownSyntaxFromParagraphs() {
        val blocks = parseMarkdownBlocks("Fast update — no glitches")
        assertEquals("Fast update - no glitches", (blocks[0] as MarkdownBlock.Paragraph).text)
        assertFalse((blocks[0] as MarkdownBlock.Paragraph).text.contains("\u2014"))
    }
}
