package com.bernaferrari.calculator.domain.input

import com.bernaferrari.calculator.domain.math.CalcError
import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.domain.model.CalculationHistory
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.Test

class CalculatorTest {
    private fun type(vararg keys: Key, from: CalcState = CalcState()): CalcState =
        keys.fold(from) { state, key -> Calculator.press(state, key).first }

    private fun text(vararg keys: Key) = type(*keys).editor.text

    @Test fun inertKeysAreTheOnesThatWouldDoNothing() {
        // Nothing typed: postfix functions have nothing to act on; prefix ones and constants do.
        val empty = Calculator.inertKeys(CalcState())
        assertTrue(Key.RECIPROCAL in empty && Key.FACTORIAL in empty && Key.SQUARE in empty && Key.CUBE in empty)
        assertTrue(Key.SIN !in empty && Key.SQRT !in empty && Key.PI !in empty && Key.LOG !in empty)
        // After a number they all work.
        val five = Calculator.inertKeys(type(Key.D5))
        assertTrue(Key.RECIPROCAL !in five && Key.FACTORIAL !in five && Key.SQUARE !in five)
        // Right after an operator, a postfix function would be dropped again.
        assertTrue(Key.RECIPROCAL in Calculator.inertKeys(type(Key.D5, Key.PLUS)))
        // A shown result can be squared: it continues.
        assertTrue(Key.SQUARE !in Calculator.inertKeys(type(Key.D5, Key.EQUALS)))
    }

    @Test fun wrappingPreservesWholeOperandsButEditingDigitsRemovesThem() {
        val third = type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS, from = CalcState(decimalPlaces = 2))
        val selected = third.copy(selection = Span(0, third.editor.text.length))
        for (key in listOf(Key.PARENS, Key.ABS)) {
            assertEquals("3", type(key, Key.RECIPROCAL, Key.EQUALS, from = selected).editor.text)
        }
        assertEquals("3", type(Key.RECIPROCAL, Key.EQUALS, from = selected).editor.text)
        assertNotNull(Calculator.insertText(selected, "custom(").editor.answer)
        val pair = Calculator.insertNumber(type(Key.PLUS, from = third), third.editor.text, third.editor.saveAnswer())
        val both = pair.copy(selection = Span(0, pair.editor.text.length))
        assertEquals("2", type(Key.PARENS, Key.TIMES, Key.D3, Key.EQUALS, from = both).editor.text)
        assertNull(type(Key.PARENS, from = third.copy(selection = Span(1, 3))).editor.answer)
        assertNull(type(Key.D5, from = selected).editor.answer)
    }

    @Test fun keysActOnTheSelection() {
        fun on(text: String, start: Int, end: Int, key: Key) =
            Calculator.press(CalcState(editor = Editor(text), selection = Span(start, end)), key).first
        assertEquals("1+(2+3)", on("1+2+3", 2, 5, Key.PARENS).editor.text)
        assertEquals("√(2+3)", on("2+3", 0, 3, Key.SQRT).editor.text)
        assertEquals("sin(30)", on("30", 0, 2, Key.SIN).editor.text)
        assertEquals("abs(2−5)", on("2−5", 0, 3, Key.ABS).editor.text)
        assertEquals("(2+3)²", on("2+3", 0, 3, Key.SQUARE).editor.text)
        assertEquals("5²", on("5", 0, 1, Key.SQUARE).editor.text)
        assertEquals("(2+3)²", on("(2+3)", 0, 5, Key.SQUARE).editor.text)
        assertEquals("1+", on("1+23", 2, 4, Key.DELETE).editor.text)
        assertEquals("1+7", on("1+23", 2, 4, Key.D7).editor.text)
        // The selection is used once, then gone; = still evaluates the whole thing.
        assertNull(on("2+3", 0, 3, Key.PARENS).selection)
        assertEquals("5", on("2+3", 0, 1, Key.EQUALS).editor.text)
    }

    @Test fun generalRoot() {
        assertEquals("8^(1÷3", text(Key.D8, Key.ROOT, Key.D3))
        assertEquals("2", type(Key.D8, Key.ROOT, Key.D3, Key.EQUALS).editor.text)
        // Nothing to take the root of yet: the key does nothing (and is shown dimmed).
        assertEquals("", text(Key.ROOT))
        assertTrue(Key.ROOT in Calculator.inertKeys(CalcState()))
        // On a selection, the whole selection is the radicand.
        val wrapped = Calculator.press(CalcState(editor = Editor("2+6"), selection = Span(0, 3)), Key.ROOT).first
        assertEquals("(2+6)^(1÷", wrapped.editor.text)
    }

    @Test fun absoluteValue() {
        assertEquals("abs(", text(Key.ABS))
        val shown = type(Key.ABS, Key.MINUS, Key.D3, Key.EQUALS)
        assertEquals("3", shown.editor.text)
    }

    @Test fun digitsAndOperators() {
        assertEquals("12+3", text(Key.D1, Key.D2, Key.PLUS, Key.D3))
        assertEquals("5", text(Key.D0, Key.D5))
        assertEquals("0.5", text(Key.DOT, Key.D5))
        assertEquals("1.5", text(Key.D1, Key.DOT, Key.DOT, Key.D5))
    }

    @Test fun operatorReplacesOperator() {
        assertEquals("5×", text(Key.D5, Key.PLUS, Key.TIMES))
        assertEquals("5×−", text(Key.D5, Key.TIMES, Key.MINUS))
        assertEquals("5+", text(Key.D5, Key.TIMES, Key.MINUS, Key.PLUS))
        assertEquals("", text(Key.TIMES))
        assertEquals("−", text(Key.MINUS))
    }

    @Test fun smartParenthesis() {
        assertEquals("(2+3)", text(Key.PARENS, Key.D2, Key.PLUS, Key.D3, Key.PARENS))
        assertEquals("2(", text(Key.D2, Key.PARENS))
    }

    @Test fun deleteRemovesFunctionNamesWhole() {
        assertEquals("2", text(Key.D2, Key.SIN, Key.DELETE))
        assertEquals("", text(Key.SIN, Key.D3, Key.DELETE, Key.DELETE))
    }

    @Test fun equalsShowsResultAndContinues() {
        val done = type(Key.D1, Key.D2, Key.D0, Key.MINUS, Key.D2, Key.D5, Key.PERCENT, Key.EQUALS)
        assertEquals("90", done.editor.text)
        assertTrue(done.resultShown)
        assertEquals("90+1", type(Key.PLUS, Key.D1, from = done).editor.text)
        assertEquals("7", type(Key.D7, from = done).editor.text)
    }

    @Test fun chainingUsesTheUnroundedResult() {
        val third = type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS)
        val one = type(Key.TIMES, Key.D3, Key.EQUALS, from = third)
        assertEquals("1", one.editor.text)
        assertEquals("0", type(Key.MINUS, Key.D1, Key.EQUALS, from = one).editor.text)
    }

    @Test fun fixedDecimalPlacesOnlyRoundTheDisplay() {
        val third = type(Key.D1, Key.D0, Key.DIVIDE, Key.D3, Key.EQUALS, from = CalcState(decimalPlaces = 2))
        assertEquals("3.33", third.editor.text)
        assertEquals("10", type(Key.TIMES, Key.D3, Key.EQUALS, from = third).editor.text)
    }

    @Test fun subtractingOneChangesTheDisplayedLargeInteger() {
        val large = type(Key.D2, Key.POWER, Key.D6, Key.D4, Key.EQUALS)
        val expression = type(Key.MINUS, Key.D1, from = large)
        val expected = "1.8446744073709551615E19"
        assertEquals(expected, Calculator.preview(expression.editor, expression.angleUnit, expression.decimalPlaces, expression.notation))
        val less = type(Key.EQUALS, from = expression)
        assertEquals(expected, less.editor.text)
        assertEquals("1.8446744073709551614E19", type(Key.EQUALS, from = less).editor.text)
    }

    @Test fun editingTheContinuedOperandUsesTheEditedText() {
        val third = type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS, from = CalcState(decimalPlaces = 2))
        val expression = type(Key.TIMES, Key.D3, from = third)
        val edited = ExpressionEditor.replaceRange(expression.editor, 3, 4, "2")
        assertEquals("0.32×3", edited.text)
        assertEquals("0.96", type(Key.EQUALS, from = expression.copy(editor = edited)).editor.text)
    }

    @Test fun repeatedEqualsUsesTheUnroundedResult() {
        val rounded = type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS, from = CalcState(decimalPlaces = 2))
        val ninth = type(Key.EQUALS, from = rounded)
        assertEquals("0.11", ninth.editor.text)
        assertEquals("1", type(Key.TIMES, Key.D9, Key.EQUALS, from = ninth).editor.text)
    }

    @Test fun retriesWhenDifferentExponentialTreesLoseDisplayDigits() {
        val (state, outcome) = Calculator.press(CalcState(editor = Editor("exp(110.125)+42−exp(55.0625)²")), Key.EQUALS)
        assertEquals("42", state.editor.text)
        assertEquals(true, (outcome as Outcome.Evaluated).approximate)
    }

    @Test fun chainingReplaysTheSavedExpressionWithItsOriginalFunction() {
        val original = listOf(com.bernaferrari.calculator.domain.math.UserFunction("testfn", "exp(x)+42"))
        val (first, _) = Calculator.press(CalcState(editor = Editor("testfn(100)"), functions = original), Key.EQUALS)
        // The function has since changed, but the saved tree keeps what it meant.
        val changed = listOf(com.bernaferrari.calculator.domain.math.UserFunction("testfn", "0"))
        val restored = first.copy(
            editor = Editor(first.editor.text).restoreAnswer(first.editor.saveAnswer()),
            functions = changed,
        )
        val subtract = Calculator.press(restored, Key.MINUS).first
        val (result, outcome) = Calculator.press(Calculator.insertText(subtract, "exp(100)"), Key.EQUALS)
        assertEquals("42", result.editor.text)
        assertEquals(false, (outcome as Outcome.Evaluated).approximate)
    }

    @Test fun chainedTrigRetainsItsOriginalAngleMode() {
        val (result, _) = Calculator.press(CalcState(editor = Editor("sin(45)")), Key.EQUALS)
        val restored = result.copy(
            editor = Editor(result.editor.text).restoreAnswer(result.editor.saveAnswer()),
            angleUnit = com.bernaferrari.calculator.domain.model.AngleUnit.RADIANS,
        )
        val continued = Calculator.press(restored, Key.TIMES).first
        assertEquals("1", Calculator.press(Calculator.insertText(continued, "√2"), Key.EQUALS).first.editor.text)
    }

    @Test fun decimalAndExactViewsHaveDifferentPrecisionLabels() {
        val third = type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS)
        val display = Calculator.resultDisplay(third.editor)
        assertEquals(NumericDisplay("0.333333333333333", approximate = true), display?.decimal)
        assertEquals("1⁄3", display?.exactForm)
        assertEquals(NumericDisplay("0." + "3".repeat(60), approximate = true, significantDigits = 60), Calculator.moreDigits(third.editor, 60))
        val two = type(Key.D1, Key.PLUS, Key.D1, Key.EQUALS)
        assertEquals(NumericDisplay("2", approximate = false), Calculator.resultDisplay(two.editor)?.decimal)
    }

    @Test fun tapeCopyRecoversExactResultsFromOlderSavedAnswers() {
        fun entryFor(expression: String): CalculationHistory {
            val result = Calculator.press(CalcState(editor = Editor(expression)), Key.EQUALS).first.editor
            return CalculationHistory(expression = expression, result = result.text, resultOperand = result.saveAnswer())
        }

        val radical = entryFor("1÷√2")
        val copied = assertNotNull(Calculator.exactResultForCopy(radical))
        assertEquals("√2/2", copied)
        assertEquals(CalcEngine.evaluate(radical.expression), CalcEngine.evaluate(copied))
        assertNull(Calculator.exactResultForCopy(radical.copy(resultOperand = null)))
        assertNull(Calculator.exactResultForCopy(entryFor("sin(10)")))
        assertNull(Calculator.exactResultForCopy(entryFor("2+2")))
    }

    @Test fun moreDigitsRetriesUntilSmallNonzeroResultsCanBeShown() {
        val input = CalcState(editor = Editor("cos(1E−200)−1"), angleUnit = AngleUnit.RADIANS)
        val result = Calculator.press(input, Key.EQUALS).first
        assertEquals(NumericDisplay("0", approximate = true), Calculator.resultDisplay(result.editor)?.decimal)
        assertEquals(
            NumericDisplay("−5E−401", approximate = true, significantDigits = 120),
            Calculator.moreDigits(result.editor, 120),
        )
    }

    @Test fun moreDigitsRefinesBeyondTheOldConstantAndDisplayLimits() {
        val result = Calculator.press(CalcState(editor = Editor("2^π")), Key.EQUALS).first
        val restored = Editor(result.editor.text).restoreAnswer(result.editor.saveAnswer())
        val first = requireNotNull(Calculator.moreDigits(restored, 120))
        val second = requireNotNull(Calculator.moreDigits(restored, 210))
        assertEquals(121, first.text.length)
        assertEquals(211, second.text.length)
        assertEquals(first.text.dropLast(1), second.text.take(120))
        assertEquals(true, second.approximate)
    }

    @Test fun negativeResultIsParenthesizedForPowers() {
        val done = type(Key.D2, Key.MINUS, Key.D7, Key.EQUALS)
        assertEquals("(−5)²", type(Key.SQUARE, from = done).editor.text)
        assertEquals("−5+", type(Key.PLUS, from = done).editor.text)
    }

    @Test fun failedEqualsKeepsExpression() {
        val failed = Calculator.press(type(Key.D1, Key.DIVIDE, Key.D0), Key.EQUALS)
        assertEquals(Outcome.Failed(CalcError.DIVIDE_BY_ZERO), failed.second)
        assertEquals("1÷0", failed.first.editor.text)
    }

    @Test fun evaluatedExpressionAutoClosesParentheses() {
        val (_, outcome) = Calculator.press(type(Key.SIN, Key.D3, Key.D0), Key.EQUALS)
        assertEquals(Outcome.Evaluated("sin(30)", "0.5"), outcome)
    }

    @Test fun preview() {
        assertNull(Calculator.preview("12", com.bernaferrari.calculator.domain.model.AngleUnit.DEGREES))
        assertEquals("5", Calculator.preview("2+3", com.bernaferrari.calculator.domain.model.AngleUnit.DEGREES))
        assertEquals("5", Calculator.preview("2+3×", com.bernaferrari.calculator.domain.model.AngleUnit.DEGREES))
        assertNull(Calculator.preview("2+", com.bernaferrari.calculator.domain.model.AngleUnit.DEGREES))
    }

    @Test fun insertingPreviousResult() {
        val state = type(Key.D2, Key.TIMES)
        assertEquals("2×(−3)", Calculator.insertNumber(state, "−3").editor.text)
        assertEquals("2×90", Calculator.insertNumber(type(Key.D2), "90").editor.text)
    }

    @Test fun swipeFunctions() {
        assertEquals("sin⁻¹(", text(Key.ASIN))
        assertEquals("2×10^(", text(Key.D2, Key.POW10))
        assertEquals("4⁻¹", text(Key.D4, Key.RECIPROCAL))
        assertEquals("100", text(Key.D1, Key.DOUBLE_ZERO))
        assertEquals("∛", text(Key.CBRT))
    }

    @Test fun nudgeHopsOverFunctionNames() {
        val e = Editor("2sin(30)", 8)
        val left = (1..3).fold(e) { acc, _ -> ExpressionEditor.nudge(acc, -1) }
        assertEquals(5, left.cursor)
        assertEquals(1, ExpressionEditor.nudge(left, -1).cursor)
        assertEquals(5, ExpressionEditor.nudge(Editor("2sin(30)", 1), 1).cursor)
    }

    @Test fun repeatingEqualsNeverReplaysAnExponentSign() {
        for (literal in listOf("1E−4", "√1E−4", "1E+4")) {
            val first = type(Key.EQUALS, from = CalcState(editor = Editor(literal)))
            assertEquals(null, first.error, literal)
            assertEquals(null, first.repeatTail, literal)
            assertEquals(first.editor.text, type(Key.EQUALS, from = first).editor.text, literal)
        }
    }

    @Test fun repeatedEqualsRepeatsLastOperation() {
        val first = type(Key.D5, Key.PLUS, Key.D3, Key.EQUALS)
        assertEquals("8", first.editor.text)
        assertEquals("11", type(Key.EQUALS, from = first).editor.text)
        assertEquals("14", type(Key.EQUALS, Key.EQUALS, from = first).editor.text)
        // Nothing sensible to repeat after a function call.
        val trig = type(Key.SIN, Key.D3, Key.D0, Key.EQUALS)
        assertEquals("0.5", type(Key.EQUALS, from = trig).editor.text)
    }

    @Test fun fixedDecimalPlaces() {
        val state = CalcState(decimalPlaces = 2)
        assertEquals("0.33", type(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS, from = state).editor.text)
        assertEquals("2", type(Key.D4, Key.DIVIDE, Key.D2, Key.EQUALS, from = state).editor.text)
        assertEquals("0.67", Calculator.preview("2÷3", com.bernaferrari.calculator.domain.model.AngleUnit.DEGREES, 2))
    }
}
