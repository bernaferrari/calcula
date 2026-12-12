package com.bernaferrari.calculator.domain.input

import com.bernaferrari.calculator.domain.model.Notation
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.DecimalError
import com.bernaferrari.calculator.domain.math.MathContext
import kotlinx.serialization.Serializable
import com.bernaferrari.calculator.domain.math.RoundingMode

import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.toDecimalOrNull
import com.bernaferrari.calculator.domain.math.CalcError
import com.bernaferrari.calculator.domain.math.CalcException
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.math.Tokenizer
import com.bernaferrari.calculator.domain.math.Fractions
import com.bernaferrari.calculator.domain.model.AUTO_DECIMALS
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.domain.model.CalculationHistory

enum class Key {
    D0, D1, D2, D3, D4, D5, D6, D7, D8, D9, DOT,
    PLUS, MINUS, TIMES, DIVIDE, PERCENT,
    PARENS, LPAREN, RPAREN,
    CLEAR, DELETE, EQUALS,
    SQRT, PI, E, POWER, FACTORIAL, SQUARE,
    SIN, COS, TAN, LN, LOG,
    ASIN, ACOS, ATAN, EXP, POW10, CBRT, CUBE, RECIPROCAL, ABS,
    /** The y-th root of what's before it: `8`, ʸ√x, `3` is `8^(1÷3)`. */
    ROOT,
    DOUBLE_ZERO, TRIPLE_ZERO,
    INVERSE,
    /** The graph's variables `x` and `y`, and the `=` of an equation. */
    VARIABLE,
    VARIABLE_Y,
    EQUATION,
    /** The graph's slider parameters. */
    PARAM_A,
    PARAM_B,
    PARAM_C,
    PARAM_D,
    /** RPN's change sign (CHS); algebraic entry types a minus instead. */
    NEGATE,
    /** Step back or forward through the edits; the view model keeps that history. */
    UNDO,
    REDO,
}

/** A selected stretch of the expression, [start, end) in its raw text; empty when only a spot is picked. */
data class Span(val start: Int, val end: Int) {
    val isEmpty: Boolean get() = start == end
}

data class CalcState(
    val editor: Editor = Editor(),
    /** Text picked in the display (double-tap, hold): the next key acts on it, like in any text field. */
    val selection: Span? = null,
    /** The editor holds the result of the last `=`; typing a digit starts over, an operator continues. */
    val resultShown: Boolean = false,
    val inverse: Boolean = false,
    val angleUnit: AngleUnit = AngleUnit.DEGREES,
    val error: CalcError? = null,
    /** The trailing `+3` of the last calculation, so pressing `=` again repeats it. */
    val repeatTail: String? = null,
    /** Decimals to round results to, or [AUTO_DECIMALS]. */
    val decimalPlaces: Int = AUTO_DECIMALS,
    /** The last result as a simple fraction (`³⁄₈`), when it is one; shown while [resultShown]. */
    val fraction: String? = null,
    val notation: Notation = Notation.NORMAL,
    /** The person's own functions, part of the language this expression is read in. */
    val functions: List<UserFunction> = emptyList(),
)

@Serializable
data class NumericDisplay(
    val text: String,
    val approximate: Boolean,
    val significantDigits: Int? = null,
    internal val unrounded: String? = null,
)

data class ResultDisplay(val decimal: NumericDisplay, val exactForm: String?, val canRefine: Boolean)

sealed interface Outcome {
    data object None : Outcome
    data object Cleared : Outcome
    data class Evaluated(val expression: String, val result: String, val answerOperand: String? = null, val approximate: Boolean = false) : Outcome
    data class Failed(val error: CalcError) : Outcome
}

/** The calculator's state machine: a key press in, the next state (and what happened) out. */
object Calculator {
    fun press(state: CalcState, key: Key, checkCancelled: () -> Unit = {}): Pair<CalcState, Outcome> {
        state.selection?.let { return pressOnSelection(state.copy(selection = null), key, it, checkCancelled) }
        if (key == Key.EQUALS) return evaluate(state, checkCancelled)
        if (key == Key.CLEAR) return state.copy(editor = Editor(), resultShown = false, error = null) to Outcome.Cleared
        if (key == Key.INVERSE) return state.copy(inverse = !state.inverse) to Outcome.None

        val continues = key in CONTINUING_KEYS
        var editor = state.editor
        if (state.resultShown && !continues && key != Key.DELETE) editor = Editor()
        if (state.resultShown && continues && editor.text.startsWith("−") && key != Key.PLUS && key != Key.MINUS &&
            key != Key.TIMES && key != Key.DIVIDE
        ) {
            // (−5)² rather than −5², which would square first.
            editor = editor.wrapAnswer()
        }

        val edited = edit(editor, key, state.inverse, state.functions)
        return state.copy(editor = edited, resultShown = false, error = null) to Outcome.None
    }

    /**
     * A key with text selected does what it would in a text field, made calculator-shaped: `( )`
     * and functions wrap it, powers and postfixes apply to it as a whole, ⌫ deletes it, and
     * anything else types over it.
     */
    private fun pressOnSelection(state: CalcState, key: Key, selection: Span, checkCancelled: () -> Unit): Pair<CalcState, Outcome> {
        val text = state.editor.text
        val start = selection.start.coerceIn(0, text.length)
        val end = selection.end.coerceIn(start, text.length)
        val inner = text.substring(start, end)
        if (inner.isEmpty() || key in SELECTION_IGNORED) return press(state, key, checkCancelled)
        fun edited(editor: Editor) = state.copy(editor = editor, resultShown = false, error = null) to Outcome.None
        fun wrap(prefix: String, suffix: String) = edited(ExpressionEditor.wrap(state.editor, start, end, prefix, suffix))
        return when (key) {
            Key.PARENS, Key.LPAREN, Key.RPAREN -> wrap("(", ")")
            Key.DELETE -> edited(ExpressionEditor.replaceRange(state.editor, start, end, ""))
            in WRAP_PREFIX -> {
                val name = edit(Editor(), key, state.inverse, state.functions).text
                wrap(if (name.endsWith("(")) name else "$name(", ")")
            }
            in WRAP_POSTFIX -> {
                val suffix = edit(Editor("1"), key, state.inverse, state.functions).text.removePrefix("1")
                if ((isPlainNumber(inner) && !inner.startsWith("−")) || isWrapped(inner)) wrap("", suffix)
                else wrap("(", ")$suffix")
            }
            else -> press(state.copy(editor = ExpressionEditor.replaceRange(state.editor, start, end, ""), resultShown = false), key)
        }
    }

    /** True for `(…)` where the first parenthesis closes at the very end. */
    private fun isWrapped(text: String): Boolean {
        if (!text.startsWith("(") || !text.endsWith(")")) return false
        var depth = 0
        text.forEachIndexed { i, c ->
            if (c == '(') depth++
            if (c == ')') depth--
            if (depth == 0 && i < text.lastIndex) return false
        }
        return true
    }

    private val SELECTION_IGNORED = setOf(Key.EQUALS, Key.CLEAR, Key.INVERSE)
    private val WRAP_PREFIX = setOf(
        Key.SIN, Key.COS, Key.TAN, Key.ASIN, Key.ACOS, Key.ATAN, Key.LN, Key.LOG, Key.ABS,
        Key.SQRT, Key.CBRT, Key.EXP, Key.POW10,
    )
    private val WRAP_POSTFIX = setOf(Key.SQUARE, Key.CUBE, Key.FACTORIAL, Key.RECIPROCAL, Key.PERCENT, Key.POWER, Key.ROOT)

    /**
     * Keys that would leave the expression as it is right now, like `1/x` with nothing to invert.
     * Asking the editor itself keeps this exact: it is the same rule that ignores the key.
     */
    fun inertKeys(state: CalcState): Set<Key> =
        Key.entries.filterTo(mutableSetOf()) { key ->
            key !in NEVER_INERT && press(state, key).first.editor == state.editor
        }

    private val NEVER_INERT = setOf(Key.EQUALS, Key.CLEAR, Key.INVERSE)

    /** Puts a number (a previous result) at the cursor, replacing a just-shown result. */
    fun insertNumber(state: CalcState, number: String): CalcState = insertNumber(state, number, null)

    internal fun insertNumber(state: CalcState, number: String, operand: String?): CalcState {
        val editor = if (state.resultShown) Editor() else state.selection?.let {
            ExpressionEditor.replaceRange(state.editor, it.start, it.end, "")
        } ?: state.editor
        val result = Editor(number).restoreAnswer(operand).answer
        val inserted = if (result == null) ExpressionEditor.insertNumber(editor, number)
            else insertBoundNumber(state, editor, number, result) ?: return state
        return state.copy(editor = inserted, resultShown = false, error = null, selection = null)
    }

    internal fun insertHistoryResult(state: CalcState, entry: CalculationHistory): CalcState {
        val result = Editor(entry.result).restoreAnswer(entry.resultOperand).answer
        val editor = if (state.resultShown) Editor() else state.selection?.let {
            ExpressionEditor.replaceRange(state.editor, it.start, it.end, "")
        } ?: state.editor
        if (result == null) {
            val exact = entry.exactResult?.replace('⁄', '÷') ?: return insertNumber(state, entry.result)
            val inserted = ExpressionEditor.insertFactor(editor, "($exact)", state.functions)
            return state.copy(editor = inserted, selection = null, error = null, resultShown = false)
        }
        val inserted = insertBoundNumber(state, editor, entry.result, result) ?: return state
        return state.copy(editor = inserted, selection = null, error = null, resultShown = false)
    }

    private fun insertBoundNumber(state: CalcState, editor: Editor, text: String, operand: AnswerOperand): Editor? {
        val factor = if (text.startsWith("−") || text.startsWith("-")) "($text)" else text
        val inserted = ExpressionEditor.insertFactor(editor, factor, state.functions)
        val bindings = inserted.operands
        if (bindings.size >= 256) return null
        val offset = inserted.cursor - factor.length + factor.indexOf(text)
        return inserted.copy(operands = (bindings + operand.shift(offset)).sortedBy { it.start })
    }

    /** Puts text (a constant's value, a function's `name(`) at the cursor, replacing a just-shown result. */
    fun insertText(state: CalcState, text: String): CalcState {
        val number = isPlainNumber(text)
        if (number) return insertNumber(state, text)
        // A function opening over a selection wraps it, like the keypad keys do: `2+3` → `sin(2+3)`.
        val selection = state.selection
        if (selection != null && text.endsWith("(")) {
            val start = selection.start.coerceIn(0, state.editor.text.length)
            val end = selection.end.coerceIn(start, state.editor.text.length)
            val inner = state.editor.text.substring(start, end)
            if (inner.isNotEmpty()) {
                val wrapped = ExpressionEditor.wrap(state.editor, start, end, text, ")")
                return state.copy(editor = wrapped, resultShown = false, error = null, selection = null)
            }
        }
        val editor = if (state.resultShown) Editor() else state.editor
        return state.copy(editor = ExpressionEditor.insertRaw(state.selection?.let { ExpressionEditor.replaceRange(editor, it.start, it.end, "") } ?: editor, text), resultShown = false, error = null, selection = null)
    }

    /** The value shown under the expression while typing, or null when it would add nothing. */
    fun preview(
        text: String, angleUnit: AngleUnit, decimalPlaces: Int = AUTO_DECIMALS, notation: Notation = Notation.NORMAL,
        functions: List<UserFunction> = emptyList(),
    ): String? = preview(Editor(text), angleUnit, decimalPlaces, notation, functions = functions)

    fun preview(
        editor: Editor, angleUnit: AngleUnit, decimalPlaces: Int, notation: Notation, checkCancelled: () -> Unit = {},
        functions: List<UserFunction> = emptyList(),
    ): String? = previewDisplay(editor, angleUnit, decimalPlaces, notation, checkCancelled, functions)?.text

    internal const val PREVIEW_BUDGET_MILLIS = 220L

    fun previewDisplay(
        editor: Editor, angleUnit: AngleUnit, decimalPlaces: Int, notation: Notation, checkCancelled: () -> Unit = {},
        functions: List<UserFunction> = emptyList(), timeBudgetMillis: Long = PREVIEW_BUDGET_MILLIS,
    ): NumericDisplay? {
        val text = editor.text
        if (isPlainNumber(text)) return null
        var candidate = text
        // While an operator is dangling ("5+3×"), preview what's complete so far.
        while (candidate.isNotEmpty() && (candidate.last() in "+−×÷^(" || candidate.last() in "√∛")) {
            candidate = candidate.dropLast(1)
        }
        if (candidate.isEmpty() || isPlainNumber(candidate)) return null
        val value = try {
            editor.evaluate(candidate, angleUnit, checkCancelled,
                displaySettled = { settles(it, decimalPlaces, notation) }, timeBudgetMillis = timeBudgetMillis, functions = functions)
        } catch (e: CalcException) {
            return null
        } catch (e: ArithmeticException) {
            return null
        }
        val formatted = formatAnswer(value, editor.answer?.value, decimalPlaces, notation)
        return NumericDisplay(formatted, !representsExactly(value, formatted), unrounded = NumberFormatter.exact(value.displayValue))
    }

    fun resultDisplay(editor: Editor): ResultDisplay? {
        val answer = editor.answer?.value ?: return null
        val approximate = !representsExactly(answer, editor.text)
        val usefulFraction = answer.symbolic?.fraction?.let(Fractions::worthShowing) != null
        val exactForm = if (answer.provenExact && (approximate || usefulFraction)) {
            (answer.symbolic?.exactText() ?: answer.v.takeIf { it.precision() <= 120 }?.let(NumberFormatter::exact))
                ?.takeIf { it.length <= 120 }
        } else null
        return ResultDisplay(NumericDisplay(editor.text, approximate), exactForm,
            approximate && answer.retryable && answer.error != null && answer.tree != null)
    }

    internal fun exactResultForCopy(entry: CalculationHistory): String? {
        val exact = entry.exactResult
            ?: resultDisplay(Editor(entry.result).restoreAnswer(Editor.withoutTree(entry.resultOperand)))?.exactForm
        return exact?.replace('⁄', '/')
    }

    fun moreDigits(editor: Editor, digits: Int, afterDigits: Int = 15, checkCancelled: () -> Unit = {}): NumericDisplay? {
        val answer = editor.answer?.value ?: return null
        if (!answer.retryable || answer.error == null || answer.tree == null) return null
        val requested = digits.coerceIn(16, CalcEngine.MAX_REFINEMENT_DIGITS)
        val previous = afterDigits.coerceIn(15, requested)
        val additional = requested - previous
        val first = if (additional <= 120) requested
            else maxOf(120, previous + minOf(500, additional / 2))
        val refined = try {
            CalcEngine.evaluateValue(Tokenizer.BOUND_ANSWER.toString(), AngleUnit.DEGREES, answer, checkCancelled,
                displaySettled = { settlesAtPrecision(it, requested) },
                timeBudgetMillis = 2_000, requestedDigits = requested, startingDigits = first)
        } catch (_: CalcException) {
            return null
        } catch (_: ArithmeticException) {
            return null
        }
        val radius = refined.error ?: return null
        val available = if (radius.signum() == 0) requested else {
            val center = refined.v
            if (center.abs() <= radius) return null
            // An interval wider than the last significant place cannot round to one result.
            val span = center.precision() - center.scale() - (radius.precision() - radius.scale())
            minOf(requested, span + 1)
        }
        for (precision in available downTo previous + 1) {
            checkCancelled()
            if (settlesAtPrecision(refined, precision)) {
                val text = NumberFormatter.format(refined.displayValue, precision)
                return NumericDisplay(text, !representsExactly(refined, text), significantDigits = precision)
            }
        }
        return null
    }

    private fun representsExactly(value: CalcEngine.Value, text: String): Boolean =
        value.provenExact && value.exact && runCatching { Decimal(text.replace('−', '-')) == value.v }.getOrDefault(false)

    private fun settles(value: CalcEngine.Value, decimals: Int, notation: Notation): Boolean =
        intervalAgrees(value, maxOf(15, decimals + 17)) { formatResult(it, decimals, notation) }

    private fun settlesAtPrecision(value: CalcEngine.Value, digits: Int): Boolean {
        val context = MathContext(digits)
        return intervalAgrees(value, digits) { it.round(context) }
    }

    private fun <T> intervalAgrees(value: CalcEngine.Value, digits: Int, rounded: (Decimal) -> T): Boolean {
        val radius = value.error ?: return false
        if (radius.signum() == 0) return true
        if (value.v.signum() == 0 || value.v.abs() <= radius) return false
        // Widen tiny radii before aligning scales. The wider interval is still conservative.
        val guard = DecimalError.roundingUnit(value.v, MathContext(digits + 4))
        val width = maxOf(radius, guard)
        return rounded(value.v.subtract(width)) == rounded(value.v.add(width))
    }

    fun isPlainNumber(text: String): Boolean {
        return text.isEmpty() || PLAIN_NUMBER.matches(text)
    }

    private val PLAIN_NUMBER = Regex("""−?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)(?:E[+−-]?[0-9]+)?""")

    private val CONTINUING_KEYS = setOf(
        Key.PLUS, Key.MINUS, Key.TIMES, Key.DIVIDE, Key.PERCENT, Key.POWER, Key.FACTORIAL, Key.SQUARE, Key.RPAREN,
        Key.CUBE, Key.RECIPROCAL, Key.ROOT,
    )

    private fun evaluate(state: CalcState, checkCancelled: () -> Unit): Pair<CalcState, Outcome> {
        val text = state.editor.text
        if (state.resultShown && state.repeatTail != null) {
            val editor = if (text.startsWith("−")) state.editor.wrapAnswer() else state.editor
            return evaluate(state.copy(editor = ExpressionEditor.insertRaw(editor, state.repeatTail), resultShown = false), checkCancelled)
        }
        if (text.isEmpty() || state.resultShown || isPlainNumber(text)) return state to Outcome.None
        val closed = text + ")".repeat(ExpressionEditor.openParentheses(text).coerceAtLeast(0))
        return try {
            val answer = state.editor.evaluate(closed, state.angleUnit, checkCancelled,
                displaySettled = { settles(it, state.decimalPlaces, state.notation) }, functions = state.functions)
            val value = answer.displayValue
            val result = formatAnswer(answer, state.editor.answer?.value, state.decimalPlaces, state.notation)
            // Explicit rounding can change the value, so its original fraction would contradict the display.
            val fraction = when {
                state.decimalPlaces >= 0 && result.replace('−', '-').toDecimalOrNull() != value -> null
                answer.symbolic != null -> answer.symbolic.fraction?.let(Fractions::worthShowing)
                else -> Fractions.worthShowing(value)
            }?.let(Fractions::format)
            val editor = Editor.result(result, answer)
            state.copy(editor = editor, resultShown = true, error = null, repeatTail = repeatTail(closed), fraction = fraction) to
                Outcome.Evaluated(closed, result, state.editor.saveAnswer(), approximate = !representsExactly(answer, result))
        } catch (e: CalcException) {
            state.copy(error = e.error) to Outcome.Failed(e.error)
        } catch (e: ArithmeticException) {
            state.copy(error = CalcError.OVERFLOW) to Outcome.Failed(CalcError.OVERFLOW)
        }
    }

    /** Rounds to the chosen number of decimals (keeping very large/small values in E notation). */
    fun formatResult(value: Decimal, decimalPlaces: Int, notation: Notation = Notation.NORMAL): String {
        if (notation != Notation.NORMAL) return NumberFormatter.scientific(value, notation == Notation.ENGINEERING, decimalPlaces)
        if (decimalPlaces < 0 || value.signum() == 0) return NumberFormatter.format(value)
        val magnitude = value.precision() - value.scale() - 1
        if (magnitude >= 16 || magnitude <= -10) return NumberFormatter.format(value)
        return NumberFormatter.format(value.setScale(decimalPlaces, RoundingMode.HALF_UP))
    }

    /** `2×(1+2)+3` → `+3`: a final top-level operator and plain number, if there is one. */
    private fun repeatTail(expression: String): String? {
        val match = Regex("([+−×÷^])(−?(?:\\d+(?:\\.\\d+)?|\\.\\d+)(?:E[+−-]?\\d+)?)$").find(expression) ?: return null
        val before = expression.substring(0, match.range.first)
        if (before.isEmpty() || before.last() in "+−×÷^√∛E" || ExpressionEditor.openParentheses(before) != 0) return null
        return match.value
    }

    private fun formatAnswer(
        answer: CalcEngine.Value,
        previous: CalcEngine.Value?,
        decimalPlaces: Int,
        notation: Notation,
    ): String {
        val value = answer.displayValue
        val formatted = formatResult(value, decimalPlaces, notation)
        if (previous == null) return formatted
        // Show a small exact integer change even when both values round to the same display.
        return if (notation == Notation.NORMAL && answer.exact && previous.exact &&
            value != previous.v && value.isInteger() && previous.v.isInteger() &&
            formatted == formatResult(previous.v, decimalPlaces, notation)
        ) NumberFormatter.exact(value) else formatted
    }

    private fun edit(e: Editor, key: Key, inverse: Boolean, functions: List<UserFunction> = emptyList()): Editor = with(ExpressionEditor) {
        when (key) {
            Key.D0 -> insertDigit(e, '0')
            Key.D1 -> insertDigit(e, '1')
            Key.D2 -> insertDigit(e, '2')
            Key.D3 -> insertDigit(e, '3')
            Key.D4 -> insertDigit(e, '4')
            Key.D5 -> insertDigit(e, '5')
            Key.D6 -> insertDigit(e, '6')
            Key.D7 -> insertDigit(e, '7')
            Key.D8 -> insertDigit(e, '8')
            Key.D9 -> insertDigit(e, '9')
            Key.DOT -> insertDecimal(e)
            Key.PLUS -> insertOperator(e, '+')
            Key.MINUS -> insertOperator(e, '−')
            Key.TIMES -> insertOperator(e, '×')
            Key.DIVIDE -> insertOperator(e, '÷')
            Key.PERCENT -> insertPostfix(e, "%")
            Key.PARENS -> insertParenthesis(e)
            Key.LPAREN -> insertRaw(e, "(")
            Key.RPAREN -> insertClosingParenthesis(e)
            Key.DELETE -> delete(e, functions)
            Key.SQRT -> insertRaw(e, if (inverse) "∛" else "√")
            Key.PI -> insertRaw(e, "π")
            Key.VARIABLE -> insertRaw(e, "x")
            Key.VARIABLE_Y -> insertRaw(e, "y")
            Key.PARAM_A -> insertRaw(e, "a")
            Key.PARAM_B -> insertRaw(e, "b")
            Key.PARAM_C -> insertRaw(e, "c")
            Key.PARAM_D -> insertRaw(e, "d")
            Key.EQUATION -> if ('=' in e.text) e else insertRaw(e, "=")
            Key.E -> insertRaw(e, "e")
            Key.POWER -> if (inverse) insertPostfix(e, "⁻¹") else insertOperator(e, '^')
            Key.FACTORIAL -> insertPostfix(e, "!")
            Key.SQUARE -> insertPostfix(e, if (inverse) "³" else "²")
            Key.SIN -> insertFunction(e, if (inverse) "sin⁻¹" else "sin")
            Key.COS -> insertFunction(e, if (inverse) "cos⁻¹" else "cos")
            Key.TAN -> insertFunction(e, if (inverse) "tan⁻¹" else "tan")
            Key.LN -> if (inverse) insertRaw(e, "e^(") else insertFunction(e, "ln")
            Key.LOG -> if (inverse) insertRaw(e, if (e.left?.isDigit() == true || e.left == '.') "×10^(" else "10^(") else insertFunction(e, "log")
            Key.ASIN -> insertFunction(e, "sin⁻¹")
            Key.ACOS -> insertFunction(e, "cos⁻¹")
            Key.ATAN -> insertFunction(e, "tan⁻¹")
            Key.EXP -> insertRaw(e, "e^(")
            Key.POW10 -> insertRaw(e, if (e.left?.isDigit() == true || e.left == '.') "×10^(" else "10^(")
            Key.CBRT -> insertRaw(e, "∛")
            Key.CUBE -> insertPostfix(e, "³")
            Key.RECIPROCAL -> insertPostfix(e, "⁻¹")
            Key.ABS -> insertFunction(e, "abs")
            // Written as the power it is; the open parenthesis closes itself at `=`.
            Key.ROOT -> if (endsOperand(e.left) && e.left != '.') insertRaw(e, "^(1÷") else e
            Key.DOUBLE_ZERO -> insertDigit(insertDigit(e, '0'), '0')
            Key.TRIPLE_ZERO -> insertDigit(insertDigit(insertDigit(e, '0'), '0'), '0')
            Key.EQUALS, Key.CLEAR, Key.INVERSE, Key.NEGATE, Key.UNDO, Key.REDO -> e
        }
    }
}
