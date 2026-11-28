package com.bernaferrari.calculator.domain.math

import com.bernaferrari.calculator.domain.model.AngleUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlotTest {
    private fun at(expr: String, x: Double, angle: AngleUnit = AngleUnit.RADIANS) = assertNotNull(Plot.compile(expr, angle), expr).at(x)

    private fun near(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 1e-9, "expected $expected, got $actual")

    @Test fun polynomialsWithImplicitMultiplication() {
        near(9.0, at("2x²+1", 2.0))
        near(9.0, at("x²", 3.0))
        near(27.0, at("x³", 3.0))
        near(-6.0, at("−2x", 3.0))
        near(6.0, at("2(x+1)", 2.0))
    }

    @Test fun stepsAndReciprocalsFromTheLibrary() {
        near(-3.0, at("floor(x)", -2.5))
        near(3.0, at("ceil(x)", 2.1))
        near(-1.0, at("sgn(x)", -0.5))
        near(3.0, at("round(x)", 2.5))
        near(5.0, at("log₂(x)", 32.0))
        near(2.0, at("sec(x)", 60.0, AngleUnit.DEGREES))
        near(1.0, at("tanh⁻¹(tanh(x))", 1.0))
    }

    @Test fun functionsAndConstants() {
        near(0.0, at("sin(x)", 0.0))
        near(1.0, at("sin(x)", 90.0, AngleUnit.DEGREES))
        near(kotlin.math.PI * 2, at("2π", 0.0))
        near(2.0, at("√x", 4.0))
        near(-2.0, at("∛x", -8.0))
        near(1.0, at("log(x)", 10.0))
        near(0.25, at("x⁻¹", 4.0))
    }

    @Test fun undefinedPointsAreNaN() {
        assertTrue(at("√x", -1.0).isNaN())
        assertTrue(at("ln(x)", -1.0).isNaN())
        assertTrue(at("1÷x", 0.0).isInfinite())
    }

    @Test fun autoClosesAndRejectsGarbage() {
        near(1.0, at("cos(x", 0.0))
        assertNull(Plot.compile(""))
        assertNull(Plot.compile("2+"))
        assertNull(Plot.compile("×3"))
    }

    @Test fun calculatorStillRejectsX() {
        assertNull(CalcEngine.evaluateOrNull("2x"))
    }

    @Test fun equationsWithYAloneAreFunctions() {
        val curve = Curve.compile("y=x²")
        assertTrue(curve is Curve.Explicit)
        near(9.0, curve.plot.at(3.0))
        assertTrue(Curve.compile("x+1=y") is Curve.Explicit)
        assertTrue(Curve.compile("x²") is Curve.Explicit)
    }

    @Test fun otherEquationsAreImplicit() {
        val circle = Curve.compile("x²+y²=9")
        assertTrue(circle is Curve.Implicit)
        near(0.0, circle.field.at(3.0, 0.0))
        near(-9.0, circle.field.at(0.0, 0.0))
        assertTrue(Curve.compile("x=3") is Curve.Implicit)
        assertTrue(Curve.compile("2y=x") is Curve.Implicit)
    }

    @Test fun unfinishedEquationsDontCompile() {
        assertNull(Curve.compile("x²+y²"))
        assertNull(Curve.compile("x²+y²="))
        assertNull(Curve.compile("=4"))
        assertNull(Curve.compile("x=y=1"))
        assertNull(Plot.compile("x+y"))
    }
}

class PlotPowerTest {
    private fun at(expr: String, x: Double) = assertNotNull(Plot.compile(expr), expr).at(x)

    private fun near(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 1e-9, "expected $expected, got $actual")

    @Test fun rationalOddDenominatorPowersOfNegativeBasesAreReal() {
        near(4.0, at("(−8)^(2÷3)", 0.0))
        near(-2.0, at("(−8)^(1÷3)", 0.0))
        near(-0.5, at("(−8)^(−1÷3)", 0.0))
    }

    @Test fun evenDenominatorPowersOfNegativeBasesAreUndefined() {
        assertTrue(at("(−8)^(1÷2)", 0.0).isNaN())
    }

    @Test fun smartPercentFollowsCalculatorArithmetic() {
        near(220.0, at("200+10%", 0.0))
        near(200.1, at("200+(10%)", 0.0))
        near(180.0, at("200−10%", 0.0))
        near(20.0, at("200×10%", 0.0))
    }
}

class ParameterTest {
    @Test fun parametersMultiplyAndTakeTheirValues() {
        val plot = Plot.compile("ax²+bx+c", params = mapOf('a' to 2.0, 'b' to 0.0, 'c' to -1.0))!!
        kotlin.test.assertEquals(7.0, plot.at(2.0))
    }

    @Test fun functionNamesStillWin() {
        kotlin.test.assertEquals(3.0, Plot.compile("abs(x)")!!.at(-3.0))
        // `a` then `cos(`: a parameter times cosine, not a typo for arccos.
        kotlin.test.assertEquals(2.0, Plot.compile("acos(x)", params = mapOf('a' to 2.0))!!.at(0.0))
        kotlin.test.assertEquals(listOf('a', 'b'), Curve.parameters("absin(x)"))
    }

    @Test fun calculatorStillRejectsParameters() {
        kotlin.test.assertNull(CalcEngine.evaluateOrNull("2a"))
    }
}
