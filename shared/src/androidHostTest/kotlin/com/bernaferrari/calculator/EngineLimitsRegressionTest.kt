package com.bernaferrari.calculator

import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import kotlin.test.*

class EngineLimitsRegressionTest {
    @Test fun expandHandlesImplicitMultiplicationAndBuiltins() {
        val fns = listOf(UserFunction("tip", "x×0.18"))
        // xtip(x) expands through implicit multiplication exactly like 2tip(3) does.
        val implicit = CalcEngine.evaluateOrNull("2tip(3)", functions = fns)
        val explicit = CalcEngine.evaluateOrNull("2×tip(3)", functions = fns)
        assertNotNull(implicit)
        assertEquals(explicit, implicit)
        // A user function named `in` must never reach inside the built-in sin(.
        val withIn = listOf(UserFunction("in", "x×2.54"))
        assertEquals("sin(5)", UserFunctions.expand("sin(5)", withIn).replace(" ", ""))
        val evaluated = CalcEngine.evaluateOrNull("sin(0)", functions = withIn)
        assertEquals(0.0, evaluated?.toDouble() ?: 1.0, 1e-9)
        // The x/a prefix is implicit multiplication, not part of the name: xtip(x) is x×tip(x).
        assertEquals(18.0, Plot.compile("xtip(x)", functions = fns)?.at(10.0) ?: 0.0, 1e-9)
        assertEquals(3.6, Plot.compile("atip(x)", params = mapOf('a' to 2.0), functions = fns)?.at(10.0) ?: 0.0, 1e-9)
    }

    @Test fun fractionsHugeScaleReturnsNullQuickly() {
        assertNull(Fractions.of(Decimal("1E-10000")))
        assertNull(Fractions.of(Decimal("1E10000")))
        val half = Decimal("0.5000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000")
        val f = Fractions.of(half)
        assertNotNull(f)
        assertEquals("1", f.numerator.toString())
        assertEquals("2", f.denominator.toString())
    }

    private fun errorOf(expression: String): CalcError = try {
        CalcEngine.evaluate(expression)
        error("$expression did not throw")
    } catch (e: CalcException) {
        e.error
    }

    @Test fun hyperbolicInverseDomainChecks() {
        for (expression in listOf("cosh⁻¹(-1E100)", "cosh⁻¹(-2)", "cosh⁻¹(0.5)")) {
            assertEquals(CalcError.DOMAIN, errorOf(expression), expression)
        }
        for (expression in listOf("tanh⁻¹(1)", "tanh⁻¹(-1)", "tanh⁻¹(2)", "tanh⁻¹(1E100)")) {
            assertEquals(CalcError.DOMAIN, errorOf(expression), expression)
        }
    }

    @Test fun underflowCollapsesToZero() {
        assertEquals(Decimal.ZERO, CalcEngine.evaluate("1E−5000×1E−5001"))
        // Just at the boundary it still evaluates exactly.
        assertEquals(Decimal("1E-10000"), CalcEngine.evaluate("1E−10000×1"))
    }

    @Test fun underflowSurvivesFixedDecimalFormatting() {
        val state = CalcState(editor = Editor("1E−5000×1E−5001"), decimalPlaces = 2)
        val (next, _) = Calculator.press(state, Key.EQUALS)
        assertEquals("0", next.editor.text)
        assertNull(next.error)
    }

    @Test fun savedFunctionDoesNotTurnEmptyArgumentIntoZero() {
        assertNull(CalcEngine.evaluateOrNull("double()", functions = listOf(UserFunction("double", "x*2"))))
    }

    @Test fun expressionBudgetsCoverUnaryPowersAndExpansion() {
        for (text in listOf("−".repeat(1000) + "1", "1^".repeat(1000) + "1")) {
            assertNull(CalcEngine.evaluateOrNull(text))
            assertNull(Plot.compile(text))
        }
        assertFailsWith<CalcException> {
            UserFunctions.expand("double(".repeat(8) + "1" + ")".repeat(8), listOf(UserFunction("double", "x+x+x+x+x+x+x+x")))
        }
    }

    @Test fun decimalScaleMustNotWrap() {
        assertFailsWith<IllegalArgumentException> { Decimal("1.0E-2147483648") }
    }

    @Test fun deepExpressionIsRejectedWithoutStackOverflow() {
        assertFailsWith<CalcException> { CalcEngine.evaluate("(".repeat(5000) + "1" + ")".repeat(5000)) }
    }

    @Test fun implicitMultiplicationSubstitutesEveryVariable() {
        val functions = listOf(UserFunction("sq", "xx"), UserFunction("wave", "xsin(x)"), UserFunction("tax", "x*2"), UserFunction("total", "tax(x)+x"))
        assertEquals(Decimal(9), CalcEngine.evaluate("sq(3)", functions = functions))
        assertEquals("15", NumberFormatter.format(CalcEngine.evaluate("wave(30)", functions = functions)))
        assertEquals(Decimal(9), CalcEngine.evaluate("total(3)", functions = functions))
    }

    @Test fun eightFunctionLevelsAreAllowed() {
        val names = listOf("aa", "bb", "cc", "dd", "ff", "gg", "hh", "ii")
        val functions = names.mapIndexed { i, name -> UserFunction(name, if (i == 7) "x" else "${names[i + 1]}(x)") }
        assertEquals(Decimal(2), CalcEngine.evaluate("aa(2)", functions = functions))
    }
}
