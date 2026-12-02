package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

/** An outer root has a higher bar than any root in its operand. Offsets refer to the laid-out text. */
internal data class RadicalSpan(val mark: Int, val end: Int, val level: Int, val cube: Boolean) {
    val hasBar: Boolean get() = end > mark + 1

    fun shift(amount: Int) = copy(mark = mark + amount, end = end + amount)
}

internal const val RadicalLevelStep = 0.13f

internal data class RadicalSegment(val left: Float, val right: Float, val top: Float, val hook: Rect?, val baseline: Float, val cube: Boolean)

internal fun TextLayoutResult.radicalSegments(span: RadicalSpan, em: Float, inset: Float): List<RadicalSegment> {
    val firstLine = getLineForOffset(span.mark)
    val lastLine = getLineForOffset(span.end - 1)
    return (firstLine..lastLine).mapNotNull { line ->
        val start = maxOf(span.mark, getLineStart(line))
        val end = minOf(span.end, getLineEnd(line, visibleEnd = true))
        if (start >= end) return@mapNotNull null
        val begin = getBoundingBox(start)
        val last = getBoundingBox(end - 1)
        val baseline = getLineBaseline(line)
        // Inline hooks sit below even the lowest full bar, so nested hooks don't meet it.
        val rise = if (span.hasBar) 0.85f + RadicalLevelStep * span.level else 0.72f
        RadicalSegment(
            left = begin.left,
            right = last.right,
            top = maxOf(getLineTop(line) + inset, baseline - em * rise),
            hook = begin.takeIf { line == firstLine },
            baseline = baseline,
            cube = span.cube,
        )
    }
}

internal fun DrawScope.drawRadicals(
    layout: TextLayoutResult,
    radicals: List<RadicalSpan>,
    em: Float,
    color: Color,
    cubeIndex: TextLayoutResult?,
) {
    // Match the horizontal stroke of the display font's plus sign at the same size.
    val weight = maxOf(1.dp.toPx(), em * 0.082f)
    for (radical in radicals) {
        for (segment in layout.radicalSegments(radical, em, weight / 2f)) {
            val hook = segment.hook
            if (hook == null) {
                drawLine(color, Offset(segment.left, segment.top), Offset(segment.right, segment.top), weight, StrokeCap.Round)
                continue
            }
            val path = Path().apply {
                moveTo(hook.left + hook.width * 0.1f, segment.baseline - em * 0.33f)
                lineTo(hook.left + hook.width * 0.26f, segment.baseline - em * 0.39f)
                lineTo(hook.left + hook.width * 0.49f, segment.baseline - em * 0.03f)
                lineTo(hook.left + hook.width * 0.89f, segment.top)
                lineTo(segment.right, segment.top)
            }
            drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (segment.cube && cubeIndex != null) {
                drawText(cubeIndex, color, topLeft = Offset(hook.left, segment.baseline - em * 0.76f))
            }
        }
    }
}
