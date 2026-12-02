package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.text.buildAnnotatedString
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.math.radicalRanges

internal data class RadicalExpression(val formatted: DisplayFormatter.Formatted, val roots: List<RadicalSpan>)

private class Radical(val range: IntRange) {
    val children = mutableListOf<Radical>()
    val height: Int get() = 1 + (children.maxOfOrNull { it.height } ?: 0)
}

private fun radicalTrees(ranges: List<IntRange>): List<Radical> {
    val trees = mutableListOf<Radical>()
    val ancestors = ArrayDeque<Radical>()
    for (range in ranges.sortedBy { it.first }) {
        while (ancestors.lastOrNull()?.let { range.first > it.range.last } == true) ancestors.removeLast()
        val node = Radical(range)
        (ancestors.lastOrNull()?.children ?: trees).add(node)
        ancestors.addLast(node)
    }
    return trees
}

/** Keep ordinary notation for the inner roots in a deep tree. The editor still owns the raw text. */
internal fun DisplayFormatter.Formatted.withRadicals(
    raw: String,
    ghostParens: Int,
    functions: List<UserFunction>,
): RadicalExpression {
    if (raw.none { it == '√' || it == '∛' }) return RadicalExpression(this, emptyList())

    val source = raw + ")".repeat(ghostParens)
    val trees = radicalTrees(radicalRanges(source, functions))
    val roots = mutableListOf<RadicalSpan>()
    val grouping = mutableListOf<IntRange>()
    fun offset(index: Int) =
        if (index <= raw.length) rawToDisplay[index] else rawToDisplay.last() + index - raw.length

    fun choose(radical: Radical, barsRemaining: Int): Int {
        val childHeight = radical.children.maxOfOrNull { choose(it, barsRemaining - 1) } ?: 0
        val range = radical.range
        val mark = offset(range.first)
        val cube = source[range.first] == '∛'
        if (barsRemaining <= 0) {
            if (!source.hasGroupedOperand(range)) grouping += offset(range.first + 1) until offset(range.last + 1)
            roots += RadicalSpan(mark, mark + 1, 0, cube)
            return 0
        }
        roots += RadicalSpan(mark, offset(range.last + 1), childHeight, cube)
        return childHeight + 1
    }
    for (tree in trees) {
        val height = tree.height
        choose(tree, if (height <= 3) height else 2)
    }
    // Use the same stroke for a root that is still waiting for its operand.
    val drawn = roots.mapTo(mutableSetOf()) { it.mark }
    for ((index, glyph) in raw.withIndex()) {
        if (glyph != '√' && glyph != '∛') continue
        val mark = offset(index)
        if (mark !in drawn) roots += RadicalSpan(mark, mark + 1, 0, glyph == '∛')
    }
    if (grouping.isEmpty()) return RadicalExpression(this, roots)
    return addDisplayParentheses(grouping, roots)
}

/** An existing pair must cover the whole operand. In `√(x)²`, for example, ² is inside the root. */
private fun String.hasGroupedOperand(range: IntRange): Boolean {
    val first = (range.first + 1..range.last).firstOrNull { !this[it].isWhitespace() } ?: return false
    if (this[first] != '(') return false
    var depth = 0
    for (index in first..range.last) {
        when (this[index]) {
            '(' -> depth++
            ')' -> if (--depth == 0) return index == range.last
        }
    }
    return true
}

private fun DisplayFormatter.Formatted.addDisplayParentheses(
    groups: List<IntRange>,
    roots: List<RadicalSpan>,
): RadicalExpression {
    val opens = IntArray(text.length + 1)
    val closes = IntArray(text.length + 1)
    for (group in groups) {
        opens[group.first]++
        closes[group.last + 1]++
    }
    val before = IntArray(text.length + 1)
    val after = IntArray(text.length + 1)
    val toRaw = IntArray(text.length + 2 * groups.size + 1)
    val decorated = buildAnnotatedString {
        var start = 0
        var added = 0
        for (i in 0..text.length) {
            before[i] = i + added
            if (opens[i] + closes[i] > 0) {
                append(text, start, i)
                append(")".repeat(closes[i]))
                append("(".repeat(opens[i]))
                start = i
                repeat(opens[i] + closes[i]) { toRaw[i + added++] = displayToRaw[i] }
            }
            after[i] = i + added
            toRaw[after[i]] = displayToRaw[i]
        }
        append(text, start, text.length)
    }
    val toDisplay = IntArray(rawToDisplay.size) { index ->
        val i = rawToDisplay[index]
        // Leave the cursor before the display-only closing parentheses at the end of the draft.
        if (index == rawToDisplay.lastIndex) before[i] else after[i]
    }
    return RadicalExpression(
        DisplayFormatter.Formatted(decorated, toDisplay, toRaw),
        roots.map { root ->
            val mark = after[root.mark]
            val end = if (root.hasBar) before[root.end] + closes[root.end] else mark + 1
            root.copy(mark = mark, end = end)
        },
    )
}
