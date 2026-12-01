package com.bernaferrari.calculator.domain.input

import com.bernaferrari.calculator.domain.model.Notation
import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.toDecimalOrNull
import com.bernaferrari.calculator.domain.math.CalcError
import com.bernaferrari.calculator.domain.math.CalcException
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.model.AUTO_DECIMALS
import com.bernaferrari.calculator.domain.model.AngleUnit

/**
 * Reverse Polish entry, the HP way: numbers go on a stack, ↵ (the `=` key) pushes, operators take
 * their operands off the top. The stack has no fixed depth; X is the top and is what's shown big.
 */
internal data class RpnState(
    /** X first, then Y, Z, T… */
    val stack: List<CalcEngine.Value> = emptyList(),
    /** The number being typed into X, as typed (`12.`), or null when X holds a finished value. */
    val entry: String? = null,
    /** Whether typing a number pushes X up first: off right after ↵ and after clearing X. */
    val lift: Boolean = true,
    val error: CalcError? = null,
    val angleUnit: AngleUnit = AngleUnit.DEGREES,
    val decimalPlaces: Int = AUTO_DECIMALS,
    val notation: Notation = Notation.NORMAL,
    /** The person's own functions, part of the language operations are evaluated in. */
    val functions: List<UserFunction> = emptyList(),
)

sealed interface RpnOutcome {
    data object None : RpnOutcome
    data object Cleared : RpnOutcome
    /** An operation ran: [expression] is how it reads in the expression language, for the tape. */
    data class Evaluated(val expression: String, val result: String, val approximate: Boolean = false, val answerOperand: String? = null) : RpnOutcome
    data class Failed(val error: CalcError) : RpnOutcome
}

internal object Rpn {
    private val zero = CalcEngine.Value(Decimal.ZERO)
    fun storedNumber(value: CalcEngine.Value) = NumberFormatter.exact(value.displayValue).replace('−', '-')

    fun storedOperand(value: CalcEngine.Value): String? =
        if (value.exact) null else Editor.result(storedNumber(value), value.copy(tree = null)).saveAnswer()

    fun restoreStack(numbers: List<String>, operands: List<String?>): List<CalcEngine.Value> =
        numbers.mapIndexedNotNull { index, text ->
            text.toDecimalOrNull()?.let { Editor(text).restoreAnswer(operands.getOrNull(index)).answer?.value ?: CalcEngine.Value(it) }
        }

    fun requiresEvaluation(key: Key): Boolean = key in BINARY || key in UNARY ||
        key == Key.PERCENT || key == Key.E || key == Key.PI

    fun press(state: RpnState, key: Key, checkCancelled: () -> Unit = {}): Pair<RpnState, RpnOutcome> {
        val s = state.copy(error = null)
        return when (key) {
            in DIGITS -> typed(s, DIGITS.getValue(key)) to RpnOutcome.None
            Key.DOUBLE_ZERO -> typed(typed(s, "0"), "0") to RpnOutcome.None
            Key.TRIPLE_ZERO -> typed(typed(typed(s, "0"), "0"), "0") to RpnOutcome.None
            Key.DOT -> typed(s, ".") to RpnOutcome.None
            Key.EQUALS -> {
                val c = commit(s)
                val x = c.stack.firstOrNull() ?: zero
                c.copy(stack = listOf(x) + c.stack.ifEmpty { listOf(zero) }, lift = false) to RpnOutcome.None
            }
            Key.CLEAR -> RpnState(angleUnit = s.angleUnit, decimalPlaces = s.decimalPlaces, notation = s.notation, functions = s.functions) to RpnOutcome.Cleared
            Key.DELETE -> delete(s) to RpnOutcome.None
            Key.PARENS -> commit(s).let { c -> c.copy(stack = swap(c.stack), lift = true) } to RpnOutcome.None
            Key.LPAREN -> commit(s).let { c -> c.copy(stack = c.stack.drop(1) + c.stack.take(1), lift = true) } to RpnOutcome.None
            Key.RPAREN -> commit(s).let { c -> c.copy(stack = c.stack.takeLast(1) + c.stack.dropLast(1), lift = true) } to RpnOutcome.None
            Key.NEGATE -> negate(s) to RpnOutcome.None
            Key.PI -> push(s, "π", checkCancelled)
            Key.E -> push(s, "e", checkCancelled)
            in BINARY -> run(commit(s), BINARY.getValue(key), 2, checkCancelled)
            in UNARY -> run(commit(s), UNARY.getValue(key), 1, checkCancelled)
            Key.PERCENT -> {
                // y × x%, keeping y: 200 ↵ 10 % gives 20 with 200 still there to add it to.
                val c = commit(s)
                if (c.stack.size < 2) return c to RpnOutcome.None
                run(c, "Y×X÷100", consumed = 1, checkCancelled)
            }
            else -> s to RpnOutcome.None
        }
    }

    /** The library uses the same operation path as a keypad function. */
    fun applyFunction(state: RpnState, function: String, checkCancelled: () -> Unit = {}): Pair<RpnState, RpnOutcome> {
        val current = commit(state.copy(error = null))
        return run(current, "$function(X)", consumed = 1, checkCancelled)
    }

    /** Puts a number (a result from the tape, memory) on the stack. */
    fun pushNumber(
        state: RpnState,
        number: String,
        answer: String? = null,
        checkCancelled: () -> Unit = {},
        replaceX: Boolean = false,
    ): RpnState {
        val value = try {
            Editor(number).restoreAnswer(answer).answer?.value ?: CalcEngine.evaluateValue(number, state.angleUnit, checkCancelled = checkCancelled, functions = state.functions)
        } catch (_: CalcException) {
            return state
        } catch (_: ArithmeticException) {
            return state
        }
        val c = commit(state)
        val base = if (c.lift && !replaceX) c.stack else c.stack.drop(1)
        return c.copy(stack = listOf(value) + base, lift = true, error = null)
    }

    /** The finished value of X, for memory and the converter. */
    fun x(state: RpnState): CalcEngine.Value? = state.stack.firstOrNull()

    private fun typed(s: RpnState, c: String): RpnState {
        val entry = s.entry
        if (entry == null) {
            val base = if (s.lift) s.stack else s.stack.drop(1)
            val text = if (c == ".") "0." else c
            return s.copy(stack = listOf(parse(text)) + base, entry = text)
        }
        val next = when {
            c == "." && '.' in entry -> return s
            entry == "0" && c != "." -> c
            entry == "−0" && c != "." -> "−$c"
            else -> entry + c
        }
        if (next.count { it.isDigit() } > 40) return s
        return s.copy(stack = listOf(parse(next)) + s.stack.drop(1), entry = next)
    }

    private fun delete(s: RpnState): RpnState {
        val entry = s.entry
        if (entry == null) {
            // CLx: X becomes 0, and the next number takes its place.
            if (s.stack.isEmpty()) return s
            return s.copy(stack = listOf(zero) + s.stack.drop(1), lift = false)
        }
        val next = entry.dropLast(1).let { if (it == "−") "" else it }
        if (next.isEmpty()) return s.copy(stack = listOf(zero) + s.stack.drop(1), entry = null, lift = false)
        return s.copy(stack = listOf(parse(next)) + s.stack.drop(1), entry = next)
    }

    private fun negate(s: RpnState): RpnState {
        val entry = s.entry
        if (entry != null) {
            // Changing the sign mid-entry keeps typing going, like CHS on an HP.
            val next = if (entry.startsWith("−")) entry.drop(1) else "−$entry"
            return s.copy(stack = listOf(parse(next)) + s.stack.drop(1), entry = next)
        }
        val x = s.stack.firstOrNull() ?: return s
        return s.copy(stack = listOf(x.negate().copy(tree = null)) + s.stack.drop(1))
    }

    private fun push(s: RpnState, constant: String, checkCancelled: () -> Unit): Pair<RpnState, RpnOutcome> {
        val c = commit(s)
        val base = if (c.lift) c.stack else c.stack.drop(1)
        return c.copy(stack = listOf(CalcEngine.evaluateValue(constant, s.angleUnit, checkCancelled = checkCancelled)) + base, lift = true) to RpnOutcome.None
    }

    /** Evaluates [expression] and replaces the [consumed] top values with its result. */
    private fun run(c: RpnState, template: String, consumed: Int, checkCancelled: () -> Unit): Pair<RpnState, RpnOutcome> = try {
        val x = c.stack.getOrElse(0) { zero }
        val y = c.stack.getOrElse(1) { zero }
        val operands = mutableListOf<AnswerOperand>()
        val expression = buildString {
            for (symbol in template) {
                if (symbol != 'X' && symbol != 'Y') {
                    append(symbol)
                    continue
                }
                val operand = if (symbol == 'X') x else y
                val label = Calculator.formatResult(operand.displayValue, c.decimalPlaces, c.notation)
                val negative = label.startsWith('−')
                if (negative) append('(')
                val start = length
                append(label)
                if (!operand.exact || label.replace('−', '-').toDecimalOrNull() != operand.v) {
                    operands += AnswerOperand(start, length, operand)
                }
                if (negative) append(')')
            }
        }
        val editor = Editor(expression, operands = operands)
        val value = editor.evaluate(expression, c.angleUnit, checkCancelled, functions = c.functions)
        val result = Calculator.formatResult(value.displayValue, c.decimalPlaces, c.notation)
        val shown = result.replace('−', '-').toDecimalOrNull() ?: value.displayValue
        val approximate = !value.provenExact || !value.exact || shown != value.v
        c.copy(stack = listOf(value) + c.stack.drop(consumed), lift = true) to RpnOutcome.Evaluated(expression, result, approximate, editor.saveAnswer())
    } catch (e: CalcException) {
        c.copy(error = e.error) to RpnOutcome.Failed(e.error)
    } catch (e: ArithmeticException) {
        c.copy(error = CalcError.OVERFLOW) to RpnOutcome.Failed(CalcError.OVERFLOW)
    }

    /** Ends typing: X keeps the value it shows. */
    private fun commit(s: RpnState): RpnState = if (s.entry == null) s else s.copy(entry = null, lift = true)

    private fun swap(stack: List<CalcEngine.Value>): List<CalcEngine.Value> =
        if (stack.size < 2) stack else listOf(stack[1], stack[0]) + stack.drop(2)

    private fun parse(text: String): CalcEngine.Value =
        CalcEngine.Value(Decimal(text.replace('−', '-').let { if (it.endsWith(".")) it.dropLast(1) else it }.ifEmpty { "0" }.let { if (it == "-") "0" else it }))

    private val DIGITS = mapOf(
        Key.D0 to "0", Key.D1 to "1", Key.D2 to "2", Key.D3 to "3", Key.D4 to "4",
        Key.D5 to "5", Key.D6 to "6", Key.D7 to "7", Key.D8 to "8", Key.D9 to "9",
    )

    private val BINARY = mapOf(
        Key.PLUS to "Y+X", Key.MINUS to "Y−X", Key.TIMES to "Y×X", Key.DIVIDE to "Y÷X",
        Key.POWER to "Y^X", Key.ROOT to "Y^(1÷X)",
    )

    private val UNARY = mapOf(
        Key.SIN to "sin(X)", Key.COS to "cos(X)", Key.TAN to "tan(X)",
        Key.ASIN to "sin⁻¹(X)", Key.ACOS to "cos⁻¹(X)", Key.ATAN to "tan⁻¹(X)",
        Key.LN to "ln(X)", Key.LOG to "log(X)", Key.EXP to "e^(X)", Key.POW10 to "10^(X)",
        Key.SQRT to "√(X)", Key.CBRT to "∛(X)", Key.SQUARE to "(X)²", Key.CUBE to "(X)³",
        Key.FACTORIAL to "(X)!", Key.RECIPROCAL to "1÷(X)", Key.ABS to "abs(X)",
    )
}
