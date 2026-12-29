package com.localvault.app

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import com.localvault.app.ui.components.MarkdownAction
import com.localvault.app.ui.components.MarkdownBlock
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

    @Test
    fun `parses markdown tables quotes and inline markdown links`() {
        val raw = """
            > Quoted line
            | Col 1 | Col 2 |
            | :--- | :--- |
            | Val A | Val B |
            See [Docs](https://example.com/guide)
        """.trimIndent()
        val blocks = MarkdownFormatter.parseBlocks(raw)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.QuoteBlock)
        val table = blocks[1] as MarkdownBlock.TableBlock
        assertEquals(listOf("Col 1", "Col 2"), table.headers)
        assertEquals(listOf(listOf("Val A", "Val B")), table.rows)

        val inline = MarkdownFormatter.toAnnotatedString("See [Docs](https://example.com/guide)")
        assertEquals("See Docs", inline.text)
        val links = inline.getLinkAnnotations(0, inline.length)
        assertEquals(1, links.size)
        assertEquals("https://example.com/guide", (links.first().item as androidx.compose.ui.text.LinkAnnotation.Url).url)
    }

    @Test
    fun `toolbar inserts quote link with selected url and table template`() {
        val quoted = applyMarkdownAction(TextFieldValue("Note", TextRange(4)), MarkdownAction.QUOTE)
        assertEquals("> Note", quoted.text)

        val linked = applyMarkdownAction(TextFieldValue("Read", TextRange(0, 4)), MarkdownAction.LINK)
        assertEquals("[Read](https://)", linked.text)
        assertEquals("https://", linked.text.substring(linked.selection.start, linked.selection.end))

        val tabled = applyMarkdownAction(TextFieldValue("Intro", TextRange(5)), MarkdownAction.TABLE)
        assertTrue(tabled.text.contains("| Column 1 | Column 2 |"))
        assertTrue(tabled.text.contains("| :--- | :--- |"))
        assertTrue(tabled.text.contains("| Value 1 | Value 2 |"))
    }

    @Test
    fun `supports nested inline formatting divider block and inline titles`() {
        val nested = MarkdownFormatter.toAnnotatedString("Use **`print()`** and ***both***")
        assertEquals("Use  print()  and both", nested.text)
        assertTrue(
            nested.spanStyles.any {
                it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold
            },
        )
        assertTrue(
            nested.spanStyles.any {
                it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace
            },
        )
        assertTrue(
            nested.spanStyles.any {
                it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic
            },
        )

        val blocks = MarkdownFormatter.parseBlocks("Above\n---\nBelow")
        assertEquals(3, blocks.size)
        assertTrue(blocks[1] is MarkdownBlock.DividerBlock)

        val title = MarkdownFormatter.toInlineAnnotatedString("# Keep Hash **Bold** `code`")
        assertEquals("# Keep Hash Bold  code ", title.text)
        assertTrue(title.spanStyles.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold })
        assertTrue(title.spanStyles.any { it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace })
    }

    @Test
    fun `parses tables with alignments single dashes crlf escaped pipes and inline code`() {
        val raw = "Intro\r\n\r\n| Left | Center | Right |\r\n| :- | :-: | -: |\r\n| A\\|B | `x|y` | 42 |\r\n\r\nOutro"
        val blocks = MarkdownFormatter.parseBlocks(raw)
        assertEquals(3, blocks.size)
        assertEquals("Intro", (blocks[0] as MarkdownBlock.TextBlock).raw)
        assertEquals("Outro", (blocks[2] as MarkdownBlock.TextBlock).raw)

        val table = blocks[1] as MarkdownBlock.TableBlock
        assertEquals(listOf("Left", "Center", "Right"), table.headers)
        assertEquals(
            listOf(
                com.localvault.app.ui.components.TableColumnAlign.START,
                com.localvault.app.ui.components.TableColumnAlign.CENTER,
                com.localvault.app.ui.components.TableColumnAlign.END,
            ),
            table.alignments,
        )
        assertEquals(listOf(listOf("A|B", "`x|y`", "42")), table.rows)
    }

    @Test
    fun `extracts hashtags and creates clickable tag links ignoring urls`() {
        val sample = "Check #AndroidDev and #Kotlin_2! Visit https://example.com/#fragment not #123"
        val tags = MarkdownFormatter.extractHashtags(sample)
        assertEquals(setOf("androiddev", "kotlin_2"), tags)

        val clicked = mutableListOf<String>()
        val annotated = MarkdownFormatter.toAnnotatedString(
            rawText = "Tag #Compose rocks",
            onHashtagClick = { clicked.add(it) },
        )
        val clickable = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(1, clickable.size)
        val item = clickable.first().item as androidx.compose.ui.text.LinkAnnotation.Clickable
        assertEquals("#Compose", item.tag)
    }
}
