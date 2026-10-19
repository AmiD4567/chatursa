package com.chatursa.app.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineMarkdownTest {

    private fun inlineOf(text: String) =
        InlineMarkdown.parse(text).filterIsInstance<InlineMarkdown.Block.Inline>()

    private fun segments(text: String) =
        inlineOf(text).flatMap { it.segments }

    @Test
    fun `plain text stays one segment`() {
        val segs = segments("привет мир")
        assertEquals(1, segs.size)
        assertEquals("привет мир", segs.single().text)
    }

    @Test
    fun `bold markers are stripped`() {
        val segs = segments("привет **мир**")
        assertEquals(listOf("привет ", "мир"), segs.map { it.text })
        assertTrue(segs.last().bold)
    }

    @Test
    fun `italic markers are stripped`() {
        val segs = segments("это *курсив* тут")
        assertTrue(segs.any { it.italic && it.text == "курсив" })
    }

    @Test
    fun `strike markers are stripped`() {
        val segs = segments("~~удалено~~")
        assertEquals("удалено", segs.single().text)
        assertTrue(segs.single().strike)
    }

    @Test
    fun `inline code keeps content`() {
        val segs = segments("вызов `foo(bar)` тут")
        assertTrue(segs.any { it.code && it.text == "foo(bar)" })
    }

    @Test
    fun `bare url becomes a link segment`() {
        val segs = segments("смотри https://example.com/page")
        val link = segs.last()
        assertEquals("https://example.com/page", link.text)
        assertEquals("https://example.com/page", link.url)
    }

    @Test
    fun `www url is normalised to https`() {
        val segs = segments("www.example.com")
        assertEquals("https://www.example.com", segs.last().url)
    }

    @Test
    fun `url punctuation is not swallowed`() {
        val segs = segments("см. https://example.com/a.")
        val link = segs.single { it.url != null }
        assertEquals("https://example.com/a", link.text)
        assertEquals("см. ", segs.first { it.url == null }.text)
        assertEquals(".", segs.last { it.url == null }.text)
    }

    @Test
    fun `trailing dot after domain is not part of url`() {
        val segs = segments("см. https://example.com.")
        assertEquals("https://example.com", segs.single { it.url != null }.text)
    }

    @Test
    fun `code block becomes its own block`() {
        val blocks = InlineMarkdown.parse("до\n```kotlin\nval x = 1\n```\nпосле")
        assertEquals(3, blocks.size)
        assertTrue(blocks[1] is InlineMarkdown.Block.Code)
        assertEquals("val x = 1", (blocks[1] as InlineMarkdown.Block.Code).text)
    }

    @Test
    fun `emoji are never parsed as markup`() {
        val text = "привет 👋 мир 🎉"
        assertEquals(text, segments(text).joinToString("") { it.text })
    }

    @Test
    fun `underscore is not italic in this dialect`() {
        val segs = segments("snake_case_name")
        assertEquals(listOf("snake_case_name"), segs.map { it.text })
    }

    @Test
    fun `hasMarkdown detects emphasis and code`() {
        assertTrue(InlineMarkdown.hasMarkdown("a **b** c"))
        assertTrue(InlineMarkdown.hasMarkdown("a `b` c"))
        assertTrue(InlineMarkdown.hasMarkdown("a ~~b~~ c"))
        assertTrue(!InlineMarkdown.hasMarkdown("обычный текст"))
    }

    @Test
    fun `empty text produces no blocks`() {
        assertEquals(emptyList<InlineMarkdown.Block>(), InlineMarkdown.parse(""))
    }
}