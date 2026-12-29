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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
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

/** Global callback invoked when tapping a clickable #hashtag in Markdown text. */
val LocalHashtagClickHandler = compositionLocalOf<((String) -> Unit)?> { null }

enum class TableColumnAlign { START, CENTER, END }

sealed class MarkdownBlock {
    data class TextBlock(val raw: String) : MarkdownBlock()
    data class QuoteBlock(val raw: String) : MarkdownBlock()
    data class TableBlock(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<TableColumnAlign> = List(headers.size) { TableColumnAlign.START },
    ) : MarkdownBlock()
    data object DividerBlock : MarkdownBlock()
}

object MarkdownFormatter {
    private val HEADING_3 = Regex("""^###\s+(.*)$""")
    private val HEADING_2 = Regex("""^##\s+(.*)$""")
    private val HEADING_1 = Regex("""^#\s+(.*)$""")
    private val QUOTE_LINE = Regex("""^>\s?(.*)$""")
    private val HORIZONTAL_RULE = Regex("""^\s*([-*_])(?:\s*\1){2,}\s*$""")
    private val CHECKLIST_UNCHECKED = Regex("""^(\s*)[-*]\s+\[\s]\s+(.*)$""")
    private val CHECKLIST_CHECKED = Regex("""^(\s*)[-*]\s+\[[xX]]\s+(.*)$""")
    private val NUMBERED_LIST = Regex("""^(\s*)(\d+)\.\s+(.*)$""")
    private val BULLET_LIST = Regex("""^(\s*)[-*]\s+(.*)$""")
    private val TABLE_SEPARATOR = Regex("""^\s*\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)+\|?\s*$""")

    private val BARE_URL_REGEX = Regex("""^https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
    private val MD_LINK_REGEX = Regex("""^\[([^\]\n]+)]\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)
    private val HASHTAG_EXTRACT_REGEX = Regex("""(?<![\w/])#([a-zA-Z][a-zA-Z0-9_]{1,39})""")
    private val HASHTAG_PREFIX_REGEX = Regex("""^#([a-zA-Z][a-zA-Z0-9_]{1,39})""")
    private val TRAILING_URL_PUNCT = setOf('.', ',', ';', ':', ')', ']', '!', '?')

    /** Extracts unique lowercased hashtags (without leading `#`) from arbitrary text. */
    fun extractHashtags(rawText: String?): Set<String> {
        if (rawText.isNullOrBlank()) return emptySet()
        return HASHTAG_EXTRACT_REGEX.findAll(rawText)
            .map { it.groupValues[1].lowercase() }
            .toSet()
    }

    fun parseBlocks(rawText: String): List<MarkdownBlock> {
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        val textBuffer = mutableListOf<String>()
        val quoteBuffer = mutableListOf<String>()

        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                val joined = textBuffer.joinToString("\n").trim('\n')
                if (joined.isNotEmpty()) {
                    blocks.add(MarkdownBlock.TextBlock(joined))
                }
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
                val sepCells = parseTableCells(nextLine)
                if (headers.size >= 2) {
                    flushText()
                    flushQuote()
                    val alignments = List(headers.size) { idx ->
                        val spec = sepCells.getOrElse(idx) { "" }.trim()
                        when {
                            spec.startsWith(':') && spec.endsWith(':') -> TableColumnAlign.CENTER
                            spec.endsWith(':') -> TableColumnAlign.END
                            else -> TableColumnAlign.START
                        }
                    }
                    val rows = mutableListOf<List<String>>()
                    i += 2
                    while (i < lines.size) {
                        val rowLine = lines[i]
                        if (rowLine.isBlank() || !rowLine.contains('|')) break
                        val cells = parseTableCells(rowLine)
                        if (cells.isNotEmpty()) {
                            val padded = List(headers.size) { idx -> cells.getOrElse(idx) { "" } }
                            rows.add(padded)
                        }
                        i++
                    }
                    blocks.add(MarkdownBlock.TableBlock(headers = headers, rows = rows, alignments = alignments))
                    continue
                }
            }

            if (HORIZONTAL_RULE.matches(line)) {
                flushText()
                flushQuote()
                blocks.add(MarkdownBlock.DividerBlock)
                i++
                continue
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

    /** Splits a Markdown table row on unescaped pipes outside inline backticks. */
    fun parseTableCells(line: String): List<String> {
        var trimmed = line.trim()
        if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
        if (trimmed.endsWith('|') && !trimmed.endsWith("\\|")) {
            trimmed = trimmed.substring(0, trimmed.length - 1)
        }
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inCode = false
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
                current.append('|')
                i += 2
                continue
            }
            if (ch == '`') {
                inCode = !inCode
                current.append(ch)
                i++
                continue
            }
            if (ch == '|' && !inCode) {
                cells.add(current.toString().trim())
                current.clear()
                i++
                continue
            }
            current.append(ch)
            i++
        }
        cells.add(current.toString().trim())
        return cells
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
        onHashtagClick: ((String) -> Unit)? = null,
    ): AnnotatedString = buildAnnotatedString {
        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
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
                    appendInlineTokens(h3Match.groupValues[1], linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                    pop()
                }

                h2Match != null -> {
                    pushStyle(SpanStyle(fontSize = 1.2.em, fontWeight = FontWeight.Bold))
                    appendInlineTokens(h2Match.groupValues[1], linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                    pop()
                }

                h1Match != null -> {
                    pushStyle(SpanStyle(fontSize = 1.35.em, fontWeight = FontWeight.Bold))
                    appendInlineTokens(h1Match.groupValues[1], linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                    pop()
                }

                quoteMatch != null -> {
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Bold))
                    append("┃ ")
                    pop()
                    pushStyle(SpanStyle(color = mutedColor, fontStyle = FontStyle.Italic))
                    appendInlineTokens(quoteMatch.groupValues[1], linkColor, codeBackground, onUrlClick, true, onHashtagClick)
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
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick, true, onHashtagClick)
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
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                }

                numberedMatch != null -> {
                    val indent = numberedMatch.groupValues[1]
                    val number = numberedMatch.groupValues[2]
                    val content = numberedMatch.groupValues[3]
                    append(indent)
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))
                    append("$number. ")
                    pop()
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                }

                bulletMatch != null -> {
                    val indent = bulletMatch.groupValues[1]
                    val content = bulletMatch.groupValues[2]
                    append(indent)
                    pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Bold))
                    append("• ")
                    pop()
                    appendInlineTokens(content, linkColor, codeBackground, onUrlClick, true, onHashtagClick)
                }

                else -> appendInlineTokens(line, linkColor, codeBackground, onUrlClick, true, onHashtagClick)
            }

            if (lineIndex < lines.lastIndex) {
                append('\n')
            }
        }
    }

    /**
     * Parses only inline Markdown (**bold**, *italic*, ~~strikethrough~~, `code`, and optional links)
     * without block headings, lists, or quotes.
     */
    fun toInlineAnnotatedString(
        rawText: String,
        codeBackground: Color = VaultSurfaceHighest,
        allowLinks: Boolean = false,
        onUrlClick: ((String) -> Unit)? = null,
    ): AnnotatedString = buildAnnotatedString {
        appendInlineTokens(
            text = rawText.replace("\r\n", "\n").replace('\r', '\n'),
            linkColor = VaultPrimary,
            codeBackground = codeBackground,
            onUrlClick = onUrlClick,
            allowLinks = allowLinks,
        )
    }

    private fun AnnotatedString.Builder.appendInlineTokens(
        text: String,
        linkColor: Color,
        codeBackground: Color,
        onUrlClick: ((String) -> Unit)?,
        allowLinks: Boolean = true,
        onHashtagClick: ((String) -> Unit)? = null,
    ) {
        var i = 0
        val n = text.length
        while (i < n) {
            // 1. Inline code: `code`
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1 && !text.substring(i + 1, end).contains('\n')) {
                    val code = text.substring(i + 1, end)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                        ),
                    )
                    append(" $code ")
                    pop()
                    i = end + 1
                    continue
                }
            }

            // 2. Bold + Italic: ***text***
            if (i + 2 < n && text[i] == '*' && text[i + 1] == '*' && text[i + 2] == '*') {
                val end = findClosingDelimiter(text, "***", i + 3)
                if (end > i + 3) {
                    val inner = text.substring(i + 3, end)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                    appendInlineTokens(inner, linkColor, codeBackground, onUrlClick, allowLinks)
                    pop()
                    i = end + 3
                    continue
                }
            }

            // 3. Bold: **text** (supports nested `code`, *italic*, ~~strike~~)
            if (i + 1 < n && text[i] == '*' && text[i + 1] == '*') {
                val end = findClosingDelimiter(text, "**", i + 2)
                if (end > i + 2) {
                    val inner = text.substring(i + 2, end)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendInlineTokens(inner, linkColor, codeBackground, onUrlClick, allowLinks)
                    pop()
                    i = end + 2
                    continue
                }
            }

            // 4. Strikethrough: ~~text~~ (supports nested inline formatting)
            if (i + 1 < n && text[i] == '~' && text[i + 1] == '~') {
                val end = findClosingDelimiter(text, "~~", i + 2)
                if (end > i + 2) {
                    val inner = text.substring(i + 2, end)
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    appendInlineTokens(inner, linkColor, codeBackground, onUrlClick, allowLinks)
                    pop()
                    i = end + 2
                    continue
                }
            }

            // 5. Italic: *text* (supports nested `code`, **bold**, ~~strike~~)
            if (text[i] == '*' && (i + 1 >= n || text[i + 1] != '*')) {
                val end = findClosingSingleAsterisk(text, i + 1)
                if (end > i + 1) {
                    val inner = text.substring(i + 1, end)
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendInlineTokens(inner, linkColor, codeBackground, onUrlClick, allowLinks)
                    pop()
                    i = end + 1
                    continue
                }
            }

            // 6. Markdown link: [label](https://...)
            if (allowLinks && text[i] == '[') {
                val linkMatch = MD_LINK_REGEX.find(text.substring(i))
                if (linkMatch != null) {
                    val label = linkMatch.groupValues[1]
                    val targetUrl = linkMatch.groupValues[2]
                    if (UrlMetadataParser.isSafeHttpUrl(targetUrl)) {
                        pushUrlAnnotation(targetUrl, label, linkColor, onUrlClick)
                    } else {
                        append(label)
                    }
                    i += linkMatch.value.length
                    continue
                }
            }

            // 7. Bare URL: http:// or https://
            if (allowLinks && (text.startsWith("http://", i, ignoreCase = true) ||
                    text.startsWith("https://", i, ignoreCase = true))
            ) {
                val urlMatch = BARE_URL_REGEX.find(text.substring(i))
                if (urlMatch != null) {
                    val rawUrl = urlMatch.value
                    val cleanUrl = rawUrl.trimEnd { it in TRAILING_URL_PUNCT }
                    val trailing = rawUrl.substring(cleanUrl.length)
                    if (UrlMetadataParser.isSafeHttpUrl(cleanUrl)) {
                        pushUrlAnnotation(cleanUrl, cleanUrl, linkColor, onUrlClick)
                        if (trailing.isNotEmpty()) append(trailing)
                    } else {
                        append(rawUrl)
                    }
                    i += rawUrl.length
                    continue
                }
            }

            // 8. Clickable #hashtag token (not preceded by word char or '/')
            if (allowLinks && text[i] == '#' && (i == 0 || (!text[i - 1].isLetterOrDigit() && text[i - 1] != '_' && text[i - 1] != '/'))) {
                val tagMatch = HASHTAG_PREFIX_REGEX.find(text.substring(i))
                if (tagMatch != null) {
                    val tag = "#${tagMatch.groupValues[1]}"
                    val tagStyles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (onHashtagClick != null) {
                        pushLink(
                            LinkAnnotation.Clickable(
                                tag = tag,
                                styles = tagStyles,
                                linkInteractionListener = { onHashtagClick(tag) },
                            ),
                        )
                        append(tag)
                        pop()
                    } else {
                        pushStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))
                        append(tag)
                        pop()
                    }
                    i += tag.length
                    continue
                }
            }

            append(text[i])
            i++
        }
    }

    private fun findClosingDelimiter(text: String, delimiter: String, fromIndex: Int): Int {
        var idx = fromIndex
        val n = text.length
        while (idx <= n - delimiter.length) {
            val ch = text[idx]
            if (ch == '\n') return -1
            if (ch == '`') {
                val closeCode = text.indexOf('`', idx + 1)
                if (closeCode > idx) {
                    idx = closeCode + 1
                    continue
                }
            }
            if (text.startsWith(delimiter, idx)) {
                return idx
            }
            idx++
        }
        return -1
    }

    private fun findClosingSingleAsterisk(text: String, fromIndex: Int): Int {
        var idx = fromIndex
        val n = text.length
        while (idx < n) {
            val ch = text[idx]
            if (ch == '\n') return -1
            if (ch == '`') {
                val closeCode = text.indexOf('`', idx + 1)
                if (closeCode > idx) {
                    idx = closeCode + 1
                    continue
                }
            }
            if (ch == '*') {
                // Skip **bold** pairs inside *italic*
                if (idx + 1 < n && text[idx + 1] == '*') {
                    val closeBold = findClosingDelimiter(text, "**", idx + 2)
                    if (closeBold > idx + 2) {
                        idx = closeBold + 2
                        continue
                    }
                }
                return idx
            }
            idx++
        }
        return -1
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
    val onHashtagClick = LocalHashtagClickHandler.current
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

    // Use rich multi-block rendering (tables, dividers, styled quote bars) whenever present
    val blocks = remember(text) {
        MarkdownFormatter.parseBlocks(text)
    }
    val hasRichBlocks = blocks.any {
        it is MarkdownBlock.TableBlock || it is MarkdownBlock.QuoteBlock || it is MarkdownBlock.DividerBlock
    }

    if (hasRichBlocks) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.TextBlock -> {
                        val annotated = remember(block.raw, onHashtagClick) {
                            MarkdownFormatter.toAnnotatedString(block.raw, onUrlClick = openUrl, onHashtagClick = onHashtagClick)
                        }
                        if (annotated.text.isNotEmpty()) {
                            Text(
                                text = annotated,
                                style = resolvedStyle,
                                maxLines = maxLines,
                                overflow = overflow,
                                onTextLayout = onTextLayout,
                            )
                        }
                    }

                    is MarkdownBlock.DividerBlock -> {
                        HorizontalDivider(
                            color = VaultBorder,
                            thickness = 1.dp,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }

                    is MarkdownBlock.QuoteBlock -> {
                        val annotated = remember(block.raw, onHashtagClick) {
                            MarkdownFormatter.toAnnotatedString(block.raw, onUrlClick = openUrl, onHashtagClick = onHashtagClick)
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
                            alignments = block.alignments,
                            textStyle = resolvedStyle,
                            onUrlClick = openUrl,
                        )
                    }
                }
            }
        }
    } else {
        val annotated = remember(text, onHashtagClick) {
            MarkdownFormatter.toAnnotatedString(
                rawText = text,
                onUrlClick = openUrl,
                onHashtagClick = onHashtagClick,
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

/**
 * Renders inline Markdown (**bold**, *italic*, ~~strikethrough~~, `code`) in post titles
 * without block headings, lists, or clickable URLs.
 */
@Composable
fun MarkdownTitleText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val resolvedStyle = if (color != Color.Unspecified) style.copy(color = color) else style
    val annotated = remember(text) {
        MarkdownFormatter.toInlineAnnotatedString(text)
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
private fun MarkdownTableView(
    headers: List<String>,
    rows: List<List<String>>,
    alignments: List<TableColumnAlign>,
    textStyle: TextStyle,
    onUrlClick: (String) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val headerStyle = remember(textStyle) { textStyle.copy(fontWeight = FontWeight.Bold) }

    val parsedHeaders = remember(headers) {
        headers.map {
            MarkdownFormatter.toInlineAnnotatedString(it, allowLinks = true, onUrlClick = onUrlClick)
        }
    }
    val parsedRows = remember(rows) {
        rows.map { row ->
            row.map { cell ->
                MarkdownFormatter.toInlineAnnotatedString(cell, allowLinks = true, onUrlClick = onUrlClick)
            }
        }
    }

    // Measure unified per-column widths across header AND every body row so vertical dividers align pixel-perfectly
    val columnWidths = remember(parsedHeaders, parsedRows, headerStyle, textStyle, density) {
        val minPx = with(density) { 88.dp.toPx() }
        val maxPx = with(density) { 220.dp.toPx() }
        val horizontalPaddingPx = with(density) { 22.dp.toPx() }
        val colCount = parsedHeaders.size
        List(colCount) { colIdx ->
            val headerMeasured = textMeasurer.measure(
                text = parsedHeaders[colIdx],
                style = headerStyle,
                constraints = Constraints(maxWidth = (maxPx - horizontalPaddingPx).toInt().coerceAtLeast(1)),
                maxLines = 1,
                softWrap = false,
            ).size.width.toFloat()
            val bodyMax = parsedRows.maxOfOrNull { row ->
                val cell = row.getOrNull(colIdx) ?: AnnotatedString("")
                textMeasurer.measure(
                    text = cell,
                    style = textStyle,
                    constraints = Constraints(maxWidth = (maxPx - horizontalPaddingPx).toInt().coerceAtLeast(1)),
                    maxLines = 1,
                    softWrap = false,
                ).size.width.toFloat()
            } ?: 0f
            val targetPx = (maxOf(headerMeasured, bodyMax) + horizontalPaddingPx).coerceIn(minPx, maxPx)
            with(density) { targetPx.toDp() }
        }
    }

    val totalWidth = remember(columnWidths) {
        columnWidths.fold(0.dp) { acc, w -> acc + w } + (columnWidths.size - 1).coerceAtLeast(0).dp
    }

    Surface(
        color = VaultSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column(modifier = Modifier.width(totalWidth)) {
                // Header row
                Row(
                    modifier = Modifier
                        .width(totalWidth)
                        .height(IntrinsicSize.Min)
                        .background(VaultSurfaceVariant),
                ) {
                    parsedHeaders.forEachIndexed { colIndex, cellAnnotated ->
                        if (colIndex > 0) {
                            VerticalDivider(color = VaultBorder, thickness = 1.dp)
                        }
                        val align = when (alignments.getOrElse(colIndex) { TableColumnAlign.START }) {
                            TableColumnAlign.CENTER -> TextAlign.Center
                            TableColumnAlign.END -> TextAlign.End
                            TableColumnAlign.START -> TextAlign.Start
                        }
                        Text(
                            text = cellAnnotated,
                            style = headerStyle.copy(textAlign = align),
                            modifier = Modifier
                                .width(columnWidths[colIndex])
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                parsedRows.forEach { row ->
                    HorizontalDivider(color = VaultBorder, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .width(totalWidth)
                            .height(IntrinsicSize.Min),
                    ) {
                        row.forEachIndexed { colIndex, cellAnnotated ->
                            if (colIndex > 0) {
                                VerticalDivider(color = VaultBorder, thickness = 1.dp)
                            }
                            val align = when (alignments.getOrElse(colIndex) { TableColumnAlign.START }) {
                                TableColumnAlign.CENTER -> TextAlign.Center
                                TableColumnAlign.END -> TextAlign.End
                                TableColumnAlign.START -> TextAlign.Start
                            }
                            Text(
                                text = cellAnnotated,
                                style = textStyle.copy(textAlign = align),
                                modifier = Modifier
                                    .width(columnWidths[colIndex])
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
