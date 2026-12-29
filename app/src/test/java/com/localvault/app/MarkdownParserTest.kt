package com.localvault.app

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import com.localvault.app.ui.components.MarkdownAction
import com.localvault.app.ui.components.MarkdownFormatter
import com.localvault.app.ui.components.applyMarkdownAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test
    fun `formats bold italic code bullets and checklists`() {
        val raw = """
            **Bold** and *italic* with `code`
            - bullet item
            - [ ] todo item
            - [x] done item
        """.trimIndent()
        val parsed = MarkdownFormatter.toAnnotatedString(raw)
        val text = parsed.text

        assertTrue(text.contains("Bold and italic with  code "))
        assertTrue(text.contains("• bullet item"))
        assertTrue(text.contains("☐ todo item"))
        assertTrue(text.contains("☑ done item"))
        assertTrue(parsed.spanStyles.isNotEmpty())
    }

    @Test
    fun `formats headings strikethrough and numbered lists`() {
        val raw = """
            # Title One
            ## Subtitle Two
            ### Small Three
            This is ~~crossed~~ text
            1. First step
            2. Second step
        """.trimIndent()
        val parsed = MarkdownFormatter.toAnnotatedString(raw)
        val text = parsed.text

        assertTrue(text.contains("Title One"))
        assertTrue(text.contains("Subtitle Two"))
        assertTrue(text.contains("Small Three"))
        assertTrue(!text.contains("# "))
        assertTrue(text.contains("This is crossed text"))
        assertTrue(text.contains("1. First step"))
        assertTrue(text.contains("2. Second step"))
        assertTrue(parsed.spanStyles.any { it.item.textDecoration == TextDecoration.LineThrough })
    }

    @Test
    fun `creates clickable link annotations without trailing punctuation`() {
        val parsed = MarkdownFormatter.toAnnotatedString("Visit https://example.com/docs.")
        assertEquals("Visit https://example.com/docs.", parsed.text)
        val links = parsed.getLinkAnnotations(0, parsed.length)
        assertEquals(1, links.size)
        val url = (links.first().item as androidx.compose.ui.text.LinkAnnotation.Url).url
        assertEquals("https://example.com/docs", url)
    }

    @Test
    fun `toolbar wraps selection inserts syntax and cycles headings`() {
        val bolded = applyMarkdownAction(
            TextFieldValue("hello world", TextRange(6, 11)),
            MarkdownAction.BOLD,
        )
        assertEquals("hello **world**", bolded.text)
        assertEquals(TextRange(8, 13), bolded.selection)

        val emptyCode = applyMarkdownAction(
            TextFieldValue("", TextRange(0)),
            MarkdownAction.CODE,
        )
        assertEquals("``", emptyCode.text)
        assertEquals(TextRange(1), emptyCode.selection)

        val h1 = applyMarkdownAction(TextFieldValue("Header", TextRange(6)), MarkdownAction.HEADING)
        assertEquals("# Header", h1.text)
        val h2 = applyMarkdownAction(h1, MarkdownAction.HEADING)
        assertEquals("## Header", h2.text)
        val h3 = applyMarkdownAction(h2, MarkdownAction.HEADING)
        assertEquals("### Header", h3.text)
        val cleared = applyMarkdownAction(h3, MarkdownAction.HEADING)
        assertEquals("Header", cleared.text)
    }
}
