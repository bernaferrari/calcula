package com.bernaferrari.calculator

import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.Plot
import com.bernaferrari.calculator.domain.model.AngleUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The one contract every evaluator of the expression language — exact engine, plot compiler and
 * the web demo — agrees on. Rows live in resources/expression-contract.tsv.
 */
class ExpressionContractTest {
    @Test fun contract() {
        val rows = checkNotNull(javaClass.getResourceAsStream("/expression-contract.tsv"))
            .bufferedReader().readLines().filter { it.isNotBlank() }
        assertTrue(rows.size >= 15, "the contract fixture should not silently shrink")
        for (line in rows) {
            val (expression, expected) = line.split('\t')
            if (expected == "invalid") {
                assertNull(CalcEngine.evaluateOrNull(expression), expression)
                assertNull(Plot.compile(expression, AngleUnit.DEGREES), expression)
            } else if (expected == "undefined") {
                // A valid expression without a real value: the exact engine refuses it, the plot
                // compiles but samples NaN.
                assertNull(CalcEngine.evaluateOrNull(expression), expression)
                assertTrue(assertNotNull(Plot.compile(expression, AngleUnit.DEGREES), expression).at(0.0).isNaN(), expression)
            } else {
                val wanted = expected.toDouble()
                val exact = CalcEngine.evaluate(expression).toDouble()
                assertTrue(abs(exact - wanted) < 1e-10, "$expression = $exact, expected $wanted")
                val plotted = assertNotNull(Plot.compile(expression, AngleUnit.DEGREES), expression).at(0.0)
                assertTrue(abs(plotted - wanted) < 1e-10, "$expression plotted = $plotted, expected $wanted")
            }
        }
    }
}
