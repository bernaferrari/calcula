package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.bernaferrari.calculator.domain.math.Tokenizer
import com.bernaferrari.calculator.domain.model.DecimalSeparator
import com.bernaferrari.calculator.platform.systemSeparators

/**
 * Turns the internal expression (`1234.5×1E20`) into what people read (`1,234.5 × 10²⁰` with
 * their locale's separators), keeping a map between the two so taps can place the cursor.
 */
class DisplayFormatter(separators: Separators = systemSeparators()) {
    val decimal: Char = separators.decimal
    // Spacey locales (fr, pt-PT…) group with a thin space, which reads better in the big display.
    private val grouping: Char = separators.grouping.let { if (it == '\u00A0' || it == '\u202F') '\u2009' else it }

    class Formatted(
        val text: AnnotatedString,
        /** rawToDisplay[i] is the display offset right before raw character i. */
        val rawToDisplay: IntArray,
        val displayToRaw: IntArray,
    )

    data class Colors(val operator: Color, val function: Color, val ghost: Color)

    /** Formats a plain number, e.g. a result on the tape. */
    fun number(raw: String): String = format(raw, ghostParens = 0, colors = null).text.text

    /**
     * [breakable] lets a long number wrap between its digit groups (`123,456,|789`) instead of
     * anywhere, through an invisible break after each separator. Only for the big display: the
     * break would ride along into copied text elsewhere.
     */
    fun format(raw: String, ghostParens: Int, colors: Colors?, breakable: Boolean = false): Formatted {
        val rawToDisplay = IntArray(raw.length + 1)
        val displayToRaw = ArrayList<Int>(raw.length * 2)
        val text = buildAnnotatedString {
            fun emit(rawIndex: Int, s: String, style: SpanStyle? = null) {
                if (style != null) withStyle(style) { append(s) } else append(s)
                repeat(s.length) { displayToRaw += rawIndex }
            }

            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                rawToDisplay[i] = length
                when {
                    c.isDigit() || c == '.' -> {
                        // Group the integer part of this number run.
                        var end = i
                        while (end < raw.length && (raw[end].isDigit() || raw[end] == '.')) end++
                        val dot = raw.indexOf('.', i).takeIf { it in i until end } ?: end
                        val groupable = raw.getOrNull(i - 1) != 'E'
                        for (j in i until end) {
                            rawToDisplay[j] = length
                            val digitsLeft = dot - j
                            if (groupable && j in (i + 1) until dot && digitsLeft % 3 == 0) {
                                emit(j, grouping.toString())
                                if (breakable) emit(j, "\u200B")
                            }
                            emit(j, if (raw[j] == '.') decimal.toString() else raw[j].toString())
                        }
                        i = end
                        continue
                    }
                    c == 'E' -> {
                        emit(i, "×10", colors?.let { SpanStyle(color = it.operator) })
                        var j = i + 1
                        while (j < raw.length && (raw[j].isDigit() || (j == i + 1 && raw[j] in "−-+"))) {
                            rawToDisplay[j] = length
                            emit(j, SUPERSCRIPT[raw[j]] ?: raw[j].toString())
                            j++
                        }
                        i = j
                        continue
                    }
                    c in "+−×÷" -> emit(i, c.toString(), colors?.let { SpanStyle(color = it.operator) })
                    // A graph's equation: spaced so both sides read on their own.
                    c == '=' -> emit(i, " = ", colors?.let { SpanStyle(color = it.operator) })
                    c in "()^" -> emit(i, c.toString(), colors?.let { SpanStyle(color = it.operator) })
                    // A built-in call (`sin(`, `ceil(`, `exp(`): the whole name in the function color.
                    Tokenizer.functionAt(raw, i)?.takeIf { it != "exp" || raw.getOrNull(i + it.length) == '(' } != null -> {
                        val end = i + Tokenizer.functionAt(raw, i)!!.length
                        for (j in i until end) {
                            rawToDisplay[j] = length
                            emit(j, raw[j].toString(), colors?.let { SpanStyle(color = it.function) })
                        }
                        i = end
                        continue
                    }
                    // One of the person's own functions (`area(`, `tip(`): never split at e, x or a
                    // parameter letter — but `xsin(x)` is a variable times sin, and `ab(x)` two parameters.
                    isCustomFunctionRunAt(raw, i) -> {
                        val end = functionRunEnd(raw, i)
                        for (j in i until end) {
                            rawToDisplay[j] = length
                            emit(j, raw[j].toString(), colors?.let { SpanStyle(color = it.function) })
                        }
                        i = end
                        continue
                    }
                    // A graph's slider parameter standing alone (`a`, not the `a` of `abs(`).
                    c in Tokenizer.PARAMETERS && Tokenizer.functionAt(raw, i) == null -> emit(i, c.toString())
                    isNameChar(c) -> {
                        var end = i
                        while (end < raw.length && (isNameChar(raw[end]) || raw[end] in "⁻¹")) end++
                        for (j in i until end) {
                            rawToDisplay[j] = length
                            emit(j, raw[j].toString(), colors?.let { SpanStyle(color = it.function) })
                        }
                        i = end
                        continue
                    }
                    else -> emit(i, c.toString())
                }
                i++
            }
            rawToDisplay[raw.length] = length
            displayToRaw += raw.length
            if (ghostParens > 0) {
                val ghost = ")".repeat(ghostParens)
                if (colors != null) withStyle(SpanStyle(color = colors.ghost)) { append(ghost) } else append(ghost)
                repeat(ghostParens) { displayToRaw += raw.length }
            }
        }
        return Formatted(text, rawToDisplay, displayToRaw.toIntArray())
    }

    /** Function names (`sin`, `log`…) never contain `e`, `x` or `y`, so those always stand alone. */
    private fun isNameChar(c: Char) = c in 'a'..'z' && c != 'e' && c != 'x' && c != 'y'


    /** The end of the letter run at [i], a trailing `⁻¹` or `₂` belonging to the same name. */
    private fun functionRunEnd(raw: String, i: Int): Int {
        var end = i
        while (end < raw.length && raw[end] in 'a'..'z') end++
        when {
            raw.getOrNull(end) == '₂' -> end++
            raw.getOrNull(end) == '⁻' && raw.getOrNull(end + 1) == '¹' -> end += 2
        }
        return end
    }

    /**
     * A custom function's name opens at [i] — but not when it's really a variable multiplying a
     * built-in (`xsin(x)`, `asin(x)`) or a run of nothing but variables and parameters (`ab(x)`).
     */
    private fun isCustomFunctionRunAt(raw: String, i: Int): Boolean {
        if (raw[i] !in 'a'..'z') return false
        if (!(i == 0 || raw[i - 1] !in 'a'..'z' || raw[i - 1] in "exyabcd")) return false
        val end = functionRunEnd(raw, i)
        if (end - i < 2 || raw.getOrNull(end) != '(') return false
        if (raw[i] in "exyabcd" && Tokenizer.functionAt(raw, i + 1) != null) return false
        if ((i until end).all { raw[it] in "exyabcd" }) return false
        return true
    }

    private companion object {
        val SUPERSCRIPT = mapOf(
            '0' to "⁰", '1' to "¹", '2' to "²", '3' to "³", '4' to "⁴", '5' to "⁵", '6' to "⁶", '7' to "⁷",
            '8' to "⁸", '9' to "⁹", '−' to "⁻", '-' to "⁻", '+' to "",
        )
    }
}

/** A locale's decimal and grouping marks. */
data class Separators(val decimal: Char, val grouping: Char) {
    companion object {
        val Dot = Separators('.', ',')
        val Comma = Separators(',', '.')
    }
}

/** The separators to use: the system's, or forced `1,234.5` or `1.234,5`. */
fun DecimalSeparator.separators(): Separators = when (this) {
    DecimalSeparator.AUTO -> systemSeparators()
    DecimalSeparator.DOT -> Separators.Dot
    DecimalSeparator.COMMA -> Separators.Comma
}
