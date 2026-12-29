package com.localvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextPrimary
import kotlinx.coroutines.delay

enum class MarkdownAction(val label: String, val contentDescription: String) {
    HEADING("H", "Heading"),
    BOLD("B", "Bold"),
    ITALIC("I", "Italic"),
    STRIKETHROUGH("S", "Strikethrough"),
    CODE("</>", "Inline code"),
    QUOTE(">", "Blockquote"),
    LINK("🔗", "Link"),
    TABLE("⊞", "Table"),
    BULLET("•", "Bullet list"),
    NUMBERED("1.", "Numbered list"),
    CHECKLIST("☑", "Checklist"),
}

/**
 * Applies a Markdown formatting action to a [TextFieldValue]:
 * - Inline styles (bold/italic/strikethrough/code) wrap the selected text or insert delimiters with the cursor centered inside.
 * - Line prefixes (quote/bullet/numbered/checklist) prefix each selected line or the current line.
 * - Heading cycles `# ` -> `## ` -> `### ` -> none on the current line.
 * - Link inserts `[Link Text](https://)` (or wraps selection) and selects `https://`.
 * - Table inserts a clean 2x2 Markdown table template.
 */
fun applyMarkdownAction(value: TextFieldValue, action: MarkdownAction): TextFieldValue {
    val text = value.text
    val selStart = value.selection.min.coerceIn(0, text.length)
    val selEnd = value.selection.max.coerceIn(0, text.length)

    return when (action) {
        MarkdownAction.BOLD -> wrapSelection(text, selStart, selEnd, "**", "**")
        MarkdownAction.ITALIC -> wrapSelection(text, selStart, selEnd, "*", "*")
        MarkdownAction.STRIKETHROUGH -> wrapSelection(text, selStart, selEnd, "~~", "~~")
        MarkdownAction.CODE -> wrapSelection(text, selStart, selEnd, "`", "`")
        MarkdownAction.HEADING -> cycleLineHeading(text, selStart, selEnd)
        MarkdownAction.QUOTE -> applyLinePrefix(text, selStart, selEnd, "> ")
        MarkdownAction.LINK -> insertMarkdownLink(text, selStart, selEnd)
        MarkdownAction.TABLE -> insertMarkdownTable(text, selStart, selEnd)
        MarkdownAction.BULLET -> applyLinePrefix(text, selStart, selEnd, "- ")
        MarkdownAction.NUMBERED -> applyNumberedPrefix(text, selStart, selEnd)
        MarkdownAction.CHECKLIST -> applyLinePrefix(text, selStart, selEnd, "- [ ] ")
    }
}

private fun insertMarkdownLink(text: String, start: Int, end: Int): TextFieldValue {
    val selected = text.substring(start, end)
    val label = if (selected.isNotEmpty()) selected else "Link Text"
    val urlPlaceholder = "https://"
    val insertion = "[$label]($urlPlaceholder)"
    val newText = text.replaceRange(start, end, insertion)
    val urlStart = start + label.length + 3 // "[label]("
    return TextFieldValue(
        text = newText,
        selection = TextRange(urlStart, urlStart + urlPlaceholder.length),
    )
}

private fun insertMarkdownTable(text: String, start: Int, end: Int): TextFieldValue {
    val needsLeadingNewline = start > 0 && text[start - 1] != '\n'
    val needsTrailingNewline = end < text.length && text[end] != '\n'
    val template = "| Column 1 | Column 2 |\n| :--- | :--- |\n| Value 1 | Value 2 |"
    val prefix = if (needsLeadingNewline) "\n" else ""
    val suffix = if (needsTrailingNewline) "\n" else ""
    val insertion = "$prefix$template$suffix"
    val newText = text.replaceRange(start, end, insertion)
    return TextFieldValue(
        text = newText,
        selection = TextRange(start + prefix.length + 2, start + prefix.length + 10), // selects "Column 1"
    )
}

private fun wrapSelection(
    text: String,
    start: Int,
    end: Int,
    prefix: String,
    suffix: String,
): TextFieldValue {
    val selected = text.substring(start, end)
    val replacement = "$prefix$selected$suffix"
    val newText = text.replaceRange(start, end, replacement)
    val newSelection = if (selected.isEmpty()) {
        TextRange(start + prefix.length)
    } else {
        TextRange(start + prefix.length, start + prefix.length + selected.length)
    }
    return TextFieldValue(text = newText, selection = newSelection)
}

private fun cycleLineHeading(text: String, start: Int, end: Int): TextFieldValue {
    val lineStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0))
        .let { if (it < 0 || start == 0) 0 else it + 1 }
    val lineEnd = text.indexOf('\n', start).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val updatedLine = when {
        line.startsWith("### ") -> line.removePrefix("### ")
        line.startsWith("## ") -> "### " + line.removePrefix("## ")
        line.startsWith("# ") -> "## " + line.removePrefix("# ")
        else -> "# $line"
    }
    val delta = updatedLine.length - line.length
    val newText = text.replaceRange(lineStart, lineEnd, updatedLine)
    val newStart = (start + delta).coerceIn(lineStart, newText.length)
    val newEnd = (end + delta).coerceIn(newStart, newText.length)
    return TextFieldValue(text = newText, selection = TextRange(newStart, newEnd))
}

private fun applyLinePrefix(
    text: String,
    start: Int,
    end: Int,
    prefix: String,
): TextFieldValue {
    val blockStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0))
        .let { if (it < 0 || start == 0) 0 else it + 1 }
    val blockEnd = text.indexOf('\n', end).let { if (it < 0) text.length else it }
    val block = text.substring(blockStart, blockEnd)
    val lines = block.split('\n')
    val updatedLines = lines.map { line ->
        if (line.startsWith(prefix)) line.removePrefix(prefix) else "$prefix$line"
    }
    val replacement = updatedLines.joinToString("\n")
    val newText = text.replaceRange(blockStart, blockEnd, replacement)
    val newCursor = if (start == end) {
        (start + (replacement.length - block.length)).coerceIn(blockStart, newText.length)
    } else {
        blockStart + replacement.length
    }
    return TextFieldValue(
        text = newText,
        selection = if (start == end) TextRange(newCursor) else TextRange(blockStart, newCursor),
    )
}

private fun applyNumberedPrefix(text: String, start: Int, end: Int): TextFieldValue {
    val blockStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0))
        .let { if (it < 0 || start == 0) 0 else it + 1 }
    val blockEnd = text.indexOf('\n', end).let { if (it < 0) text.length else it }
    val block = text.substring(blockStart, blockEnd)
    val lines = block.split('\n')
    val numberedRegex = Regex("""^\d+\.\s+""")
    val allNumbered = lines.all { numberedRegex.containsMatchIn(it) }
    val updatedLines = if (allNumbered) {
        lines.map { it.replaceFirst(numberedRegex, "") }
    } else {
        lines.mapIndexed { idx, line ->
            val stripped = line.replaceFirst(numberedRegex, "")
            "${idx + 1}. $stripped"
        }
    }
    val replacement = updatedLines.joinToString("\n")
    val newText = text.replaceRange(blockStart, blockEnd, replacement)
    val newCursor = if (start == end) {
        (start + (replacement.length - block.length)).coerceIn(blockStart, newText.length)
    } else {
        blockStart + replacement.length
    }
    return TextFieldValue(
        text = newText,
        selection = if (start == end) TextRange(newCursor) else TextRange(blockStart, newCursor),
    )
}

@Composable
fun MarkdownToolbar(
    onAction: (MarkdownAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MarkdownAction.entries.forEach { action ->
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(VaultSurfaceVariant)
                        .clickable { onAction(action) }
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = action.label,
                        style = when (action) {
                            MarkdownAction.HEADING -> MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = VaultPrimary,
                            )
                            MarkdownAction.BOLD -> MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = VaultTextPrimary,
                            )
                            MarkdownAction.ITALIC -> MaterialTheme.typography.labelLarge.copy(
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.SemiBold,
                                color = VaultTextPrimary,
                            )
                            MarkdownAction.STRIKETHROUGH -> MaterialTheme.typography.labelLarge.copy(
                                textDecoration = TextDecoration.LineThrough,
                                fontWeight = FontWeight.SemiBold,
                                color = VaultTextPrimary,
                            )
                            MarkdownAction.CODE -> MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = VaultPrimary,
                                fontSize = 12.sp,
                            )
                            else -> MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = VaultTextPrimary,
                            )
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Material 3 styled outlined multi-line text field backed by [BasicTextField] so it has exact
 * [TextLayoutResult] cursor tracking via [BringIntoViewRequester] to keep the active line visible
 * above the on-screen keyboard.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MarkdownOutlinedTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    shape: Shape = OutlinedTextFieldDefaults.shape,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
    textStyle: TextStyle = LocalTextStyle.current.copy(color = VaultTextPrimary),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    extraBottomPaddingPx: Float = 84f,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val innerScrollState = rememberScrollState()
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var innerViewportHeightPx by remember { mutableIntStateOf(0) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value.selection, value.text, isFocused, textLayoutResult, innerViewportHeightPx) {
        if (isFocused) {
            val layout = textLayoutResult ?: return@LaunchedEffect
            delay(50)
            val cursorOffset = value.selection.end.coerceIn(0, layout.layoutInput.text.length)
            val cursorRect = layout.getCursorRect(cursorOffset)

            // 1. Scroll the inner text field viewport so the active cursor line is visible inside constrained heights
            if (innerViewportHeightPx > 0 && innerScrollState.maxValue > 0) {
                val margin = 28f
                val visibleTop = innerScrollState.value.toFloat()
                val visibleBottom = visibleTop + innerViewportHeightPx.toFloat()
                val targetScroll = when {
                    cursorRect.bottom + margin > visibleBottom ->
                        (cursorRect.bottom + margin - innerViewportHeightPx).toInt()
                    cursorRect.top - margin < visibleTop ->
                        (cursorRect.top - margin).toInt()
                    else -> null
                }
                if (targetScroll != null) {
                    runCatching {
                        innerScrollState.animateScrollTo(targetScroll.coerceIn(0, innerScrollState.maxValue))
                    }
                }
            }

            // 2. Scroll the outer container so the active cursor line stays above the keyboard + Markdown toolbar
            val scrolledOffset = innerScrollState.value.toFloat()
            val visibleTopInField = (cursorRect.top - scrolledOffset - 24f).coerceAtLeast(0f)
            val visibleBottomInField = (cursorRect.bottom - scrolledOffset + extraBottomPaddingPx).coerceAtLeast(visibleTopInField + 24f)
            val paddedRect = Rect(
                left = cursorRect.left,
                top = visibleTopInField,
                right = cursorRect.right,
                bottom = visibleBottomInField,
            )
            runCatching { bringIntoViewRequester.bringIntoView(paddedRect) }
        }
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle,
        cursorBrush = SolidColor(VaultPrimary),
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        interactionSource = interactionSource,
        onTextLayout = { textLayoutResult = it },
        modifier = modifier
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                onFocusChanged(state.isFocused)
            },
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value.text,
                innerTextField = {
                    Box(
                        modifier = Modifier
                            .onSizeChanged { innerViewportHeightPx = it.height }
                            .verticalScroll(innerScrollState),
                    ) {
                        innerTextField()
                    }
                },
                enabled = true,
                singleLine = false,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                label = label,
                placeholder = placeholder,
                colors = colors,
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = false,
                        interactionSource = interactionSource,
                        colors = colors,
                        shape = shape,
                    )
                },
            )
        },
    )
}
