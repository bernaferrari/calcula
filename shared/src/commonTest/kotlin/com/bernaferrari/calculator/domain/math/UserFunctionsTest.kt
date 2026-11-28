package com.bernaferrari.calculator.domain.math

import com.bernaferrari.calculator.domain.library.CONSTANTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UserFunctionsTest {
    private fun eval(text: String, functions: List<UserFunction> = emptyList()) =
        CalcEngine.evaluate(text, functions = functions).stripTrailingZeros().toPlainString()

    @Test fun callsExpandIntoTheirBodies() {
        val functions = listOf(UserFunction("tip", "x×0.18"), UserFunction("hyp", "√(x²+16)"))
        assertEquals("9", eval("tip(50)", functions))
        assertEquals("59", eval("50+tip(50)", functions))
        assertEquals("5", eval("hyp(3)", functions))
        // Unclosed at the end, like any function while typing.
        assertEquals("9", eval("tip(50", functions))
        // Implicit multiplication still works around them.
        assertEquals("18", eval("2tip(50)", functions))
        // Unknown names stay unknown without the list.
        assertTrue(CalcEngine.evaluateOrNull("tip(50)") == null)
    }

    @Test fun functionsCanUseEachOther() {
        val functions = listOf(UserFunction("sq", "x×x"), UserFunction("quad", "sq(sq(x))"))
        assertEquals("81", eval("quad(3)", functions))
    }

    @Test fun selfReferenceIsAnErrorNotAHang() {
        val functions = listOf(UserFunction("loop", "loop(x)+1"))
        assertTrue(CalcEngine.evaluateOrNull("loop(1)", functions = functions) == null)
    }

    @Test fun namesStayClearOfTheLanguage() {
        assertTrue(UserFunctions.isValidName("tip"))
        assertFalse(UserFunctions.isValidName("sin"))
        assertFalse(UserFunctions.isValidName("x"))
        assertFalse(UserFunctions.isValidName("Tip"))
        assertFalse(UserFunctions.isValidName("tip", taken = listOf("tip")))
    }

    @Test fun everyConstantParses() {
        CONSTANTS.forEach { assertTrue(CalcEngine.evaluateOrNull(it.value) != null, it.id) }
    }
}
