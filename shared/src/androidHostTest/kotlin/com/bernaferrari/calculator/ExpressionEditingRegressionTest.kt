package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.Separators
import com.bernaferrari.calculator.ui.calculator.pastable
import com.bernaferrari.calculator.ui.calculator.usesAngleUnit
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class ExpressionEditingRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    @Test fun pastableStripsZeroWidthSpace() {
        assertEquals("1234567", pastable("1,234,567", '.'))
        assertEquals("1234567", pastable("1,234,567".replace(",", ",​"), '.'))
        assertEquals("1234567", pastable("1\u2009234\u2009567", '.'))
    }

    private fun functionColored(raw: String, functionsCover: String): Boolean {
        val formatter = DisplayFormatter(Separators('.', ','))
        val colors = DisplayFormatter.Colors(androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Gray)
        val formatted = formatter.format(raw, 0, colors)
        val text = formatted.text.text
        return functionsCover.all { wanted ->
            val at = text.indexOf(wanted)
            at >= 0 && formatted.text.spanStyles.any { span -> span.item.color == colors.function && at in span.start until span.end }
        }
    }

    @Test fun functionNamesColorUniformly() {
        assertTrue(functionColored("ceil(3.2)", "ceil"))
        assertTrue(functionColored("sec(60)", "sec"))
        assertTrue(functionColored("exp(2)", "exp"))
        assertTrue(functionColored("area(5)", "area"))
    }

    @Test fun variablesMultiplyingFunctionsStayUncolored() {
        val formatter = DisplayFormatter(Separators('.', ','))
        val colors = DisplayFormatter.Colors(androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Gray)
        for (raw in listOf("xsin(x)", "asin(x)", "ab(x)")) {
            val formatted = formatter.format(raw, 0, colors)
            assertFalse(formatted.text.spanStyles.any { span ->
                span.item.color == colors.function && span.start == 0
            }, "index 0 of $raw was function-colored")
        }
        val sin = formatter.format("xsin(x)", 0, colors)
        val sinAt = sin.text.text.indexOf("sin")
        assertTrue(sin.text.spanStyles.any { span ->
            span.item.color == colors.function && sinAt in span.start until span.end
        }, "sin in xsin(x) was not function-colored")
    }

    @Test fun standaloneLettersStayUncolored() {
        val formatter = DisplayFormatter(Separators('.', ','))
        val colors = DisplayFormatter.Colors(androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Gray)
        for (raw in listOf("e+2", "x×3", "a+1")) {
            val formatted = formatter.format(raw, 0, colors)
            assertTrue(formatted.text.spanStyles.none { span ->
                span.item.color == colors.function && span.start == 0 && raw[0] in "exa"
            }, "standalone ${raw[0]} in $raw was function-colored")
        }
    }

    @Test fun angleUnitDetection() {
        for (yes in listOf("sin(30)", "sec(60)", "csc(45)", "cot(30)", "sin⁻¹(0.5)", "cos(45)+2")) {
            assertTrue(usesAngleUnit(yes), "$yes should use angles")
        }
        for (no in listOf("sinh(1)", "cosh(2)", "tanh(3)", "2+2")) {
            assertFalse(usesAngleUnit(no), "$no should not use angles")
        }
    }

    @Test fun spokenMathCurlyApostrophe() {
        val normalized = SpokenMath.normalize("what’s negative 5 times 3 = ?")
        assertTrue('−' in normalized, "missing minus in $normalized")
        assertTrue('×' in normalized, "missing times in $normalized")
        assertFalse(normalized.contains("what"), "prefix survived in $normalized")
    }

    private fun repeatSequence(first: String): Pair<String, String> {
        var state = CalcState(editor = Editor(first))
        val (one, _) = Calculator.press(state, Key.EQUALS)
        val firstResult = one.editor.text
        val (two, _) = Calculator.press(one, Key.EQUALS)
        return firstResult to two.editor.text
    }

    @Test fun repeatKeepsNegativeOperand() {
        assertEquals("−15" to "45", repeatSequence("5×−3"))
        assertEquals("−5" to "2.5", repeatSequence("10÷−2"))
        assertEquals("0.04" to "625", repeatSequence("5^−2"))
    }

    @Test fun insertTextWrapsSelection() {
        val state = CalcState(editor = Editor("2+3"), selection = Span(0, 3))
        assertEquals("tip(2+3)", Calculator.insertText(state, "tip(").editor.text)
        assertEquals("sinh(2+3)", Calculator.insertText(state, "sinh(").editor.text)
    }

    @Test fun insertOperatorGuardsPrefixContexts() {
        fun op(text: String, c: Char) = ExpressionEditor.insertOperator(Editor(text).let { it.copy(cursor = text.length) }, c).text
        val rootMinus = Editor("√−").copy(cursor = 2)
        assertEquals("√−", ExpressionEditor.insertOperator(rootMinus, '+').text)
        assertEquals("√−", ExpressionEditor.insertOperator(rootMinus, '×').text)
        val eq = Editor("y=").copy(cursor = 2)
        assertEquals("y=", ExpressionEditor.insertOperator(eq, '+').text)
        assertEquals("y=", ExpressionEditor.insertOperator(eq, '×').text)
        assertEquals("y=−", ExpressionEditor.insertOperator(eq, '−').text)
        val eqMinus = Editor("y=−").copy(cursor = 3)
        assertEquals("y=−", ExpressionEditor.insertOperator(eqMinus, '×').text)
    }

    @Test fun insertTextWrapsSelectionOnResult() {
        val state = CalcState(editor = Editor("42"), selection = Span(0, 2), resultShown = true)
        assertEquals("sinh(42)", Calculator.insertText(state, "sinh(").editor.text)
        assertEquals("tip(42)", Calculator.insertText(state, "tip(").editor.text)
    }

    @Test fun shortcutScientificNotationPreservesExponent() {
        assertEquals(Decimal(1000), CalcEngine.evaluate(SpokenMath.normalize("1E3")))
    }

    @Test fun squareSelectedNegative() {
        val original = CalcState(editor = Editor("−2"), selection = Span(0, 2))
        val edited = Calculator.press(original, Key.SQUARE).first
        assertEquals(Decimal(4), CalcEngine.evaluate(edited.editor.text), edited.editor.text)
    }

    @Test fun insertingNumberReplacesSelectedText() {
        val original = CalcState(editor = Editor("123"), selection = Span(0, 3))
        val edited = Calculator.insertNumber(original, "5")
        assertEquals("5", edited.editor.text)
        assertNull(edited.selection)
    }

    @Test fun editingHistoryClearsOldSelection() = runTest {
        val store = MemoryStringStore()
        val saved = SavedStateHandle()
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), StoredPreferencesRepository(store, UnconfinedTestDispatcher()), saved, persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calculator", vm)
        vm.loadExpression("12345")
        vm.onSelect(Span(0, 5))
        vm.onEditExpression(CalculationHistory(expression = "2+3", result = "5"))
        vm.onKey(Key.D4)
        assertEquals("2+34", saved.get<String>("text"))
    }
}
