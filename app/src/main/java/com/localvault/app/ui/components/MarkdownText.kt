package com.localvault.app.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceHighest
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextSecondary

sealed class MarkdownBlock {
    data class TextBlock(val raw: String) : MarkdownBlock()
    data class QuoteBlock(val raw: String) : MarkdownBlock()
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
}

object MarkdownFormatter {
    private val HEADING_3 = Regex("""^###\s+(.*)$""")
    private val HEADING_2 = Regex("""^##\s+(.*)$""")
    private val HEADING_1 = Regex("""^#\s+(.*)$""")
    private val QUOTE_LINE = Regex("""^>\s?(.*)$""")
    private val CHECKLIST_UNCHECKED = Regex("""^(\s*)[-*]\s+\[\s]\s+(.*)$""")
    private val CHECKLIST_CHECKED = Regex("""^(\s*)[-*]\s+\[[xX]]\s+(.*)$""")
    private val NUMBERED_LIST = Regex("""^(\s*)(\d+)\.\s+(.*)$""")
    private val BULLET_LIST = Regex("""^(\s*)[-*]\s+(.*)$""")
    private val TABLE_SEPARATOR = Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?\s*$""")

    // Group 1: `code`, 2: **bold**, 3: ~~strike~~, 4: *italic*, 5: [text](url), 6: bare http/https URL
    private val INLINE_TOKEN_REGEX = Regex(
        pattern = """(`[^`\n]+`)|(\*\*[^*\n]+\*\*)|(~~[^~\n]+~~)|(\*[^*\n]+\*)|(\[[^\]\n]+]\((https?://[^)\s]+)\))|(https?://[^\s<>"{}|\\^`\[\]]+)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val TRAILING_URL_PUNCT = setOf('.', ',', ';', ':', ')', ']', '!', '?')

    fun parseBlocks(rawText: String): List<MarkdownBlock> {
        val lines = rawText.split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        val textBuffer = mutableListOf<String>()
        val quoteBuffer = mutableListOf<String>()

        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                blocks.add(MarkdownBlock.TextBlock(textBuffer.joinToString("\n")))
                textBuffer.clear()
            }
        }

        fun flushQuote() {
            if (quoteBuffer.isNotEmpty()) {
                blocks.add(MarkdownBlock.QuoteBlock(quoteBuffer.joinToString("\n")))
                quoteBuffer.clear()
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val nextLine = lines.getOrNull(i + 1)

            // Detect pipe-delimited Markdown table: header row + separator row
            if (line.contains('|') && nextLine != null && TABLE_SEPARATOR.matches(nextLine)) {
                val headers = parseTableCells(line)
                if (headers.size >= 2) {
                    flushText()
                    flushQuote()
                    val rows = mutableListOf<List<String>>()
                    i += 2
                    while (i < lines.size) {
                        val rowLine = lines[i]
                        if (rowLine.isBlank() || !rowLine.contains('|')) break
                        val cells = parseTableCells(rowLine)
                        if (cells.isNotEmpty()) {
                            // Normalize cell count to match header columns
                            val padded = List(headers.size) { idx -> cells.getOrElse(idx) { "" } }
                            rows.add(padded)
                        }
                        i++
                    }
                    blocks.add(MarkdownBlock.TableBlock(headers = headers, rows = rows))
                    continue
                }
            }

            val quoteMatch = QUOTE_LINE.matchEntire(line)
            if (quoteMatch != null) {
                flushText()
                quoteBuffer.add(quoteMatch.groupValues[1])
                i++
                continue
            }

            flushQuote()
            textBuffer.add(line)
            i++
        }
        flushText()
        flushQuote()
        return blocks
    }

    private fun parseTableCells(line: String): List<String> {
        var trimmed = line.trim()
        if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
        if (trimmed.endsWith('|')) trimmed = trimmed.substring(0, trimmed.length - 1)
        return trimmed.split('|').map { it.trim() }
    }

    /**
     * Parses lightweight Markdown (# H1, ## H2, ### H3, **bold**, *italic*, ~~strikethrough~~,
     * `code`, bullet lists `- `, numbered lists `1. `, checklists `- [ ]`, quotes `> `,
     * `[text](url)` links) and auto-detected http/https links into a native Compose [AnnotatedString].
     */
    fun toAnnotatedString(
        rawText: String,
        linkColor: Color = VaultPrimary,
        codeBackground: Color = VaultSurfaceHighest,
        mutedColor: Color = VaultTextMuted,
        checkedColor: Color = VaultGreen,
        onUrlClick: ((String) -> Unit)? = null,
    ): AnnotatedString = buildAnnotatedString {
        val lines = rawText.split('\n')
        lines.forEachIndexed { lineIndex, line ->
            val h3Match = HEADING_3.matchEntire(line)
            val h2Match = HEADING_2.matchEntire(line)
            val h1Match = HEADING_1.matchEntire(line)
            val quoteMatch = QUOTE_LINE.matchEntire(line)
            val uncheckedMatch = CHECKLIST_UNCHECKED.matchEntire(line)
            val checkedMatch = CHECKLIST_CHECKED.matchEntire(line)
            val numberedMatch = NUMBERED_LIST.matchEntire(line)
            val bulletMatch = BULLET_LIST.matchEntire(line)

            when {
                h3Match != null -> {
                    pushStyle(SpanStyle(fontSize = 1.08.em, fontWeight = FontWeight.Bold))
                    appendInlineTokens(h3Match.groupValues[1], linkColor, codeBackground, onUrlClick)
                    pop()
                }

                h2Match != null -> {
                    pushStyle(SpanStyle(fontSize = 1.2.em, fontWeight = FontWeight.Bold))
                    appendInlineTokens(h2Match.groupValues[1], linkColor, codeBackground, onUrlClick)
                    pop()
                }

                h1Match != null -> {
                    pushStyle(SpanStyle(fontSize = 1.35.em, fontWeight = FontWeight.Bold))
                    appendInlineTokens(h1Match.groupValues[1], linkColor, codeBackground, onUrlClick)
                    pop()
                }

                quoteMatch != null -> {
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Bold))
                    append("┃ ")
                    pop()
                    pushStyle(SpanStyle(color = mutedColor, fontStyle = FontStyle.Italic))
                    appendInlineTokens(quoteMatch.groupValues[1], linkColor, codeBackground, onUrlClick)
                    pop()
                }

                checkedMatch != null -> {
                    val indent = checkedMatch.groupValues[1]
                    val content = checkedMatch.groupValues[2]
                    append(indent)
                    pushStyle(SpanStyle(color = checkedColor, fontWeight = FontWeight.Bold))
                    append("☑ ")
                    pop()
                    val start = length
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick)
                    addStyle(
                        SpanStyle(
                            color = mutedColor,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        start,
                        length,
                    )
                }

                uncheckedMatch != null -> {
                    val indent = uncheckedMatch.groupValues[1]
                    val content = uncheckedMatch.groupValues[2]
                    append(indent)
                    pushStyle(SpanStyle(color = mutedColor))
                    append("☐ ")
                    pop()
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick)
                }

                numberedMatch != null -> {
                    val indent = numberedMatch.groupValues[1]
                    val number = numberedMatch.groupValues[2]
                    val content = numberedMatch.groupValues[3]
                    append(indent)
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))
                    append("$number. ")
                    pop()
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick)
                }

                bulletMatch != null -> {
                    val indent = bulletMatch.groupValues[1]
                    val content = bulletMatch.groupValues[2]
                    append(indent)
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Bold))
                    append("• ")
                    pop()
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick)
                }

                else -> appendInlineTokens(line, linkColor, codeBackground, onUrlClick)
            }

            if (lineIndex < lines.lastIndex) {
                append('\n')
            }
        }
    }

    private fun AnnotatedString.Builder.appendInlineTokens(
        line: String,
        linkColor: Color,
        codeBackground: Color,
        onUrlClick: ((String) -> Unit)?,
    ) {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(line)) {
            if (match.range.first > cursor) {
                append(line.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                match.groups[1] != null -> {
                    val code = token.substring(1, token.length - 1)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                        ),
                    )
                    append(" $code ")
                    pop()
                }

                match.groups[2] != null -> {
                    val inner = token.substring(2, token.length - 2)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(inner)
                    pop()
                }

                match.groups[3] != null -> {
                    val inner = token.substring(2, token.length - 2)
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(inner)
                    pop()
                }

                match.groups[4] != null -> {
                    val inner = token.substring(1, token.length - 1)
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(inner)
                    pop()
                }

                match.groups[5] != null -> {
                    // [Link Text](https://...)
                    val label = token.substringAfter('[').substringBefore("](")
                    val targetUrl = match.groups[6]?.value.orEmpty()
                    if (UrlMetadataParser.isSafeHttpUrl(targetUrl)) {
                        pushUrlAnnotation(targetUrl, label, linkColor, onUrlClick)
                    } else {
                        append(label)
                    }
                }

                match.groups[7] != null -> {
                    val cleanUrl = token.trimEnd { it in TRAILING_URL_PUNCT }
                    val trailing = token.substring(cleanUrl.length)
                    if (UrlMetadataParser.isSafeHttpUrl(cleanUrl)) {
                        pushUrlAnnotation(cleanUrl, cleanUrl, linkColor, onUrlClick)
                        if (trailing.isNotEmpty()) append(trailing)
                    } else {
                        append(token)
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < line.length) {
            append(line.substring(cursor))
        }
    }

    private fun AnnotatedString.Builder.pushUrlAnnotation(
        url: String,
        displayText: String,
        linkColor: Color,
        onUrlClick: ((String) -> Unit)?,
    ) {
        val linkStyles = TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
            ),
        )
        val annotation = if (onUrlClick != null) {
            LinkAnnotation.Url(
                url = url,
                styles = linkStyles,
                linkInteractionListener = { onUrlClick(url) },
            )
        } else {
            LinkAnnotation.Url(
                url = url,
                styles = linkStyles,
            )
        }
        pushLink(annotation)
        append(displayText)
        pop()
    }
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val context = LocalContext.current
    val resolvedStyle = if (color != Color.Unspecified) style.copy(color = color) else style
    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            if (UrlMetadataParser.isSafeHttpUrl(url)) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                    Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Use rich multi-block rendering (tables, styled quote bars) when unrestricted by maxLines
    val blocks = remember(text, maxLines) {
        if (maxLines == Int.MAX_VALUE) MarkdownFormatter.parseBlocks(text) else emptyList()
    }
    val hasRichBlocks = blocks.any { it is MarkdownBlock.TableBlock || it is MarkdownBlock.QuoteBlock }

    if (maxLines == Int.MAX_VALUE && hasRichBlocks) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.TextBlock -> {
                        val annotated = remember(block.raw) {
                            MarkdownFormatter.toAnnotatedString(block.raw, onUrlClick = openUrl)
                        }
                        if (annotated.text.isNotEmpty()) {
                            Text(
                                text = annotated,
                                style = resolvedStyle,
                                onTextLayout = onTextLayout,
                            )
                        }
                    }

                    is MarkdownBlock.QuoteBlock -> {
                        val annotated = remember(block.raw) {
                            MarkdownFormatter.toAnnotatedString(block.raw, onUrlClick = openUrl)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(VaultSurfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(end = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(VaultPrimary, RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = annotated,
                                style = resolvedStyle.copy(
                                    color = VaultTextSecondary,
                                    fontStyle = FontStyle.Italic,
                                ),
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }

                    is MarkdownBlock.TableBlock -> {
                        MarkdownTableView(
                            headers = block.headers,
                            rows = block.rows,
                            textStyle = resolvedStyle,
                            onUrlClick = openUrl,
                        )
                    }
                }
            }
        }
    } else {
        val annotated = remember(text) {
            MarkdownFormatter.toAnnotatedString(
                rawText = text,
                onUrlClick = openUrl,
            )
        }
        Text(
            text = annotated,
            modifier = modifier,
            style = resolvedStyle,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = onTextLayout,
        )
    }
}

@Composable
private fun MarkdownTableView(
    headers: List<String>,
    rows: List<List<String>>,
    textStyle: TextStyle,
    onUrlClick: (String) -> Unit,
) {
    Surface(
        color = VaultSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                // Header row
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(VaultSurfaceVariant),
                ) {
                    headers.forEachIndexed { colIndex, header ->
                        if (colIndex > 0) {
                            VerticalDivider(color = VaultBorder, thickness = 1.dp)
                        }
                        val cellAnnotated = remember(header) {
                            MarkdownFormatter.toAnnotatedString(header, onUrlClick = onUrlClick)
                        }
                        Text(
                            text = cellAnnotated,
                            style = textStyle.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 220.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                rows.forEach { row ->
                    HorizontalDivider(color = VaultBorder, thickness = 1.dp)
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        row.forEachIndexed { colIndex, cell ->
                            if (colIndex > 0) {
                                VerticalDivider(color = VaultBorder, thickness = 1.dp)
                            }
                            val cellAnnotated = remember(cell) {
                                MarkdownFormatter.toAnnotatedString(cell, onUrlClick = onUrlClick)
                            }
                            Text(
                                text = cellAnnotated,
                                style = textStyle,
                                modifier = Modifier
                                    .widthIn(min = 96.dp, max = 220.dp)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
