package com.localvault.app.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.em
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurfaceHighest
import com.localvault.app.ui.theme.VaultTextMuted

object MarkdownFormatter {
    private val HEADING_3 = Regex("""^###\s+(.*)$""")
    private val HEADING_2 = Regex("""^##\s+(.*)$""")
    private val HEADING_1 = Regex("""^#\s+(.*)$""")
    private val CHECKLIST_UNCHECKED = Regex("""^(\s*)[-*]\s+\[\s]\s+(.*)$""")
    private val CHECKLIST_CHECKED = Regex("""^(\s*)[-*]\s+\[[xX]]\s+(.*)$""")
    private val NUMBERED_LIST = Regex("""^(\s*)(\d+)\.\s+(.*)$""")
    private val BULLET_LIST = Regex("""^(\s*)[-*]\s+(.*)$""")

    private val INLINE_TOKEN_REGEX = Regex(
        pattern = """(`[^`\n]+`)|(\*\*[^*\n]+\*\*)|(~~[^~\n]+~~)|(\*[^*\n]+\*)|(https?://[^\s<>"{}|\\^`\[\]]+)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val TRAILING_URL_PUNCT = setOf('.', ',', ';', ':', ')', ']', '!', '?')

    /**
     * Parses lightweight Markdown (# H1, ## H2, ### H3, **bold**, *italic*, ~~strikethrough~~,
     * `code`, bullet lists `- `, numbered lists `1. `, checklists `- [ ]`) and auto-detected
     * http/https links into a native Compose [AnnotatedString] with zero WebView overhead.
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
                    // `inline code`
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
                    // **bold**
                    val inner = token.substring(2, token.length - 2)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(inner)
                    pop()
                }

                match.groups[3] != null -> {
                    // ~~strikethrough~~
                    val inner = token.substring(2, token.length - 2)
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(inner)
                    pop()
                }

                match.groups[4] != null -> {
                    // *italic*
                    val inner = token.substring(1, token.length - 1)
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(inner)
                    pop()
                }

                match.groups[5] != null -> {
                    val cleanUrl = token.trimEnd { it in TRAILING_URL_PUNCT }
                    val trailing = token.substring(cleanUrl.length)
                    if (UrlMetadataParser.isSafeHttpUrl(cleanUrl)) {
                        val linkStyles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        )
                        val annotation = if (onUrlClick != null) {
                            LinkAnnotation.Url(
                                url = cleanUrl,
                                styles = linkStyles,
                                linkInteractionListener = { onUrlClick(cleanUrl) },
                            )
                        } else {
                            LinkAnnotation.Url(
                                url = cleanUrl,
                                styles = linkStyles,
                            )
                        }
                        pushLink(annotation)
                        append(cleanUrl)
                        pop()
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
    val annotated = remember(text) {
        MarkdownFormatter.toAnnotatedString(
            rawText = text,
            onUrlClick = { url ->
                if (UrlMetadataParser.isSafeHttpUrl(url)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    Text(
        text = annotated,
        modifier = modifier,
        style = if (color != Color.Unspecified) style.copy(color = color) else style,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout,
    )
}
