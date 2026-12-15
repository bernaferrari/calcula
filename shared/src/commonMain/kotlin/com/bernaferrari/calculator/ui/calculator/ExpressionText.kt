package com.bernaferrari.calculator.ui.calculator

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.bernaferrari.calculator.resources.Res
import com.bernaferrari.calculator.resources.tape_copy_result
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlinx.coroutines.delay

internal fun entryStyle(size: TextUnit, family: FontFamily) = TextStyle(
    fontFamily = family,
    fontSize = size,
    letterSpacing = (-0.02).em,
    lineHeight = size * 1.1f,
    fontWeight = FontWeight.Normal,
    textAlign = TextAlign.End,
)

internal val EntrySteps = listOf(1f, 0.78f, 0.62f, 0.5f)

@Composable
private fun Modifier.copyAction(copy: (() -> Unit)?): Modifier {
    if (copy == null) return this
    val label = stringResource(Res.string.tape_copy_result)
    return semantics { onLongClick(label) { copy(); true } }
}

@Composable
internal fun Modifier.copyOnHold(copy: () -> Unit): Modifier {
    val currentCopy by rememberUpdatedState(copy)
    return copyAction(copy).pointerInput(Unit) {
        detectTapGestures(onLongPress = { currentCopy() })
    }
}

/**
 * The expression in the largest size that fits on one line, stepping down to a minimum and
 * wrapping beyond that. Draws its own blinking cursor; tap to move it.
 */
@Composable
internal fun ExpressionText(
    text: AnnotatedString,
    cursor: Int?,
    maxFontSize: TextUnit,
    color: Color,
    onTap: (Int) -> Unit,
    selection: TextRange?,
    onSelect: (TextRange) -> Unit,
    /** Where the selection sits on screen, for the copy/paste bar. */
    onAnchor: (Rect) -> Unit,
    radicals: List<RadicalSpan> = emptyList(),
    onCopy: (() -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    val rendered = remember(text, radicals) {
        if (radicals.isEmpty()) text else buildAnnotatedString {
            append(text)
            for (radical in radicals) addStyle(SpanStyle(color = Color.Transparent), radical.mark, radical.mark + 1)
        }
    }
    val cursorColor = MaterialTheme.colorScheme.primary
    val blink = remember { Animatable(1f) }
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(text, cursor, reduceMotion) {
        blink.snapTo(1f)
        if (reduceMotion || cursor == null) return@LaunchedEffect
        while (true) {
            delay(550)
            blink.animateTo(0f, tween(150))
            delay(350)
            blink.animateTo(1f, tween(150))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val family = GoogleSansFlex
        // A few steady sizes rather than a shrink on every key: the number holds still while you
        // type and only steps down when a step is needed, then wraps past the smallest.
        val level = radicals.maxOfOrNull { it.level }
        fun style(size: TextUnit): TextStyle = entryStyle(size, family).let {
            if (level == null) it else it.copy(
                lineBreak = LineBreak.Paragraph,
                lineHeight = size * (1.24f + RadicalLevelStep * level),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Bottom, LineHeightStyle.Trim.None),
                textDirection = TextDirection.Ltr,
            )
        }
        // Fit the new text before its first layout. Interpolating from the previous size
        // can briefly wrap a digit group and push the history tape up by a whole line.
        val fontSize = remember(measurer, rendered, width, maxFontSize, family, level) {
            val steps = EntrySteps.map { maxFontSize.value * it }
            val singleLine = steps.firstOrNull { size ->
                measurer.measure(rendered, style(size.sp), maxLines = 1, softWrap = false, constraints = Constraints()).size.width <= width
            }
            val minimum = steps.last()
            if (singleLine != null) singleLine
            else if (level == null) minimum
            else {
                // Give a wrapped expression one smaller step to keep a tail of closing parens with its operand.
                val constraints = Constraints(maxWidth = width)
                val wrapped = measurer.measure(rendered, style(minimum.sp), constraints = constraints)
                if (!wrapped.hasClosingParensOnSeparateLine()) minimum
                else {
                    val smaller = minimum * 0.9f
                    val compact = measurer.measure(rendered, style(smaller.sp), constraints = constraints)
                    if (compact.hasClosingParensOnSeparateLine()) minimum else smaller
                }
            }
        }.sp
        val cubeIndex = if (radicals.any { it.cube }) remember(measurer, fontSize, family) {
            measurer.measure("3", TextStyle(fontFamily = family, fontSize = fontSize * 0.3f))
        } else null
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val currentCopy by rememberUpdatedState(onCopy)
        val currentOnTap by rememberUpdatedState(onTap)
        val currentOnSelect by rememberUpdatedState(onSelect)
        var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val selectionColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        LaunchedEffect(selection, layout, coordinates) {
            val l = layout ?: return@LaunchedEffect
            val c = coordinates ?: return@LaunchedEffect
            if (selection == null) return@LaunchedEffect
            val len = l.layoutInput.text.length
            val min = selection.min.coerceIn(0, len)
            val max = selection.max.coerceIn(min, len)
            val bounds = if (min == max) l.getCursorRect(min)
            else l.getPathForRange(min, max).getBounds()
            onAnchor(bounds.translate(c.positionInRoot()))
        }
        Text(
            text = rendered,
            style = style(fontSize),
            color = color,
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .copyAction(onCopy)
                .onGloballyPositioned { coordinates = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { position -> layout?.let { currentOnTap(it.getOffsetForPosition(position)) } },
                        onDoubleTap = { position -> layout?.let { currentOnSelect(it.wordAt(position)) } },
                        onLongPress = {
                            currentCopy?.invoke() ?: layout?.let { currentOnSelect(TextRange(0, it.layoutInput.text.length)) }
                        },
                    )
                }
                .pointerInput(Unit) {
                    // Drag along the expression and the cursor follows the finger to that exact spot.
                    detectHorizontalDragGestures(
                        onDragStart = { position -> layout?.let { currentOnTap(it.getOffsetForPosition(position)) } },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            layout?.let { currentOnTap(it.getOffsetForPosition(change.position)) }
                        },
                    )
                }
                .drawWithContent {
                    val l = layout?.takeIf { it.layoutInput.text == rendered }
                    if (l != null && selection != null) {
                        val len = l.layoutInput.text.length
                        val min = selection.min.coerceIn(0, len)
                        val max = selection.max.coerceIn(min, len)
                        if (min != max) drawPath(l.getPathForRange(min, max), selectionColor)
                    }
                    drawContent()
                    if (l == null) return@drawWithContent
                    if (radicals.isNotEmpty()) drawRadicals(l, radicals, fontSize.toPx(), color, cubeIndex)
                    if (selection != null) return@drawWithContent
                    if (cursor == null || cursor > l.layoutInput.text.length) return@drawWithContent
                    val rect = l.getCursorRect(cursor)
                    val w = 2.5.dp.toPx()
                    drawRect(
                        color = cursorColor.copy(alpha = blink.value),
                        topLeft = Offset(rect.left - w / 2, rect.top + rect.height * 0.12f),
                        size = androidx.compose.ui.geometry.Size(w, rect.height * 0.76f),
                    )
                },
        )
    }
}

internal fun TextLayoutResult.hasClosingParensOnSeparateLine(): Boolean {
    if (lineCount < 2) return false
    val last = lineCount - 1
    val tail = layoutInput.text.text.substring(getLineStart(last), getLineEnd(last, visibleEnd = true)).trim()
    return tail.isNotEmpty() && tail.all { it == ')' }
}

/** The number or function name under [position], or the single symbol there. */
internal fun TextLayoutResult.wordAt(position: Offset): TextRange {
    val text = layoutInput.text.text
    if (text.isEmpty()) return TextRange(0)
    val at = getOffsetForPosition(position).coerceIn(0, text.length - 1)
    fun numeric(c: Char) = c.isDigit() || c == '.' || c == ',' || c == '\u00A0' || c == '\u202F' || c == '\u2009' || c == '\u200B' || c == ' '
    fun named(c: Char) = c.isLetter() || c == '⁻' || c == '¹'
    val kind: ((Char) -> Boolean)? = when {
        numeric(text[at]) -> ::numeric
        named(text[at]) -> ::named
        else -> null
    }
    if (kind == null) return TextRange(at, at + 1)
    var start = at
    while (start > 0 && kind(text[start - 1])) start--
    var end = at + 1
    while (end < text.length && kind(text[end])) end++
    return TextRange(start, end)
}

/** Clipboard text as the calculator writes it: its own symbols, no grouping, `.` for decimals. */
// Pasted scientific notation uses lowercase e in spreadsheets and many programming languages.
private val lowercaseExponent = Regex("""e[+−–-]?[0-9]""")

internal fun pastable(text: String, decimal: Char): String {
    var s = text.trim().filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' || it == '\u200B' }
    s = if (decimal == ',' && ',' in s) s.replace(".", "").replace(',', '.') else s.replace(",", "")
    s = lowercaseExponent.replace(s) { match ->
        val before = match.range.first - 1
        val mantissaEnd = if (s.getOrNull(before) == '.') before - 1 else before
        if (s.getOrNull(mantissaEnd)?.let { it in '0'..'9' } == true) "E" + match.value.drop(1) else match.value
    }
    return s.map {
        when (it) {
            '*' -> '×'
            '/', ':' -> '÷'
            '-', '–' -> '−'
            else -> it
        }
    }.joinToString("")
}
