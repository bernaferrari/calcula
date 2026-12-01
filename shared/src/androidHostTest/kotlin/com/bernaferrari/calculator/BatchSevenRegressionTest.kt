package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.programmer.*
import com.bernaferrari.calculator.ui.calculator.*
import com.bernaferrari.calculator.ui.converter.ConverterViewModel
import com.bernaferrari.calculator.ui.graph.GraphViewModel
import com.bernaferrari.calculator.ui.graph.Viewport
import com.bernaferrari.calculator.ui.graph.label
import com.bernaferrari.calculator.ui.graph.toState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import kotlin.test.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BatchSevenRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    // 1. Underflow: a product smaller than 1E-10000 collapses cleanly to 0 instead of crashing.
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

    @Test fun rpnUnderflowCollapsesToZero() {
        val state = RpnState(stack = listOf(CalcEngine.Value(Decimal("1E-5001")), CalcEngine.Value(Decimal("1E-5000"))), decimalPlaces = 2)
        val (next, outcome) = Rpn.press(state, Key.TIMES)
        assertNull(next.error)
        assertEquals(Decimal.ZERO, next.stack.first().displayValue)
        assertEquals("0", (outcome as? RpnOutcome.Evaluated)?.result)
    }

    // 2. Operators can't follow a prefix minus where a fresh operand is expected.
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

    // 3. insertText wraps a selection even while a result is shown.
    @Test fun insertTextWrapsSelectionOnResult() {
        val state = CalcState(editor = Editor("42"), selection = Span(0, 2), resultShown = true)
        assertEquals("sinh(42)", Calculator.insertText(state, "sinh(").editor.text)
        assertEquals("tip(42)", Calculator.insertText(state, "tip(").editor.text)
    }

    // 4. Programmer formatting and arithmetic edge cases.
    @Test fun signedDecimalFormatWrapsIntoWord() {
        assertEquals("-1", Programmer.format(255L, Base.DEC, WordSize.BYTE, signed = true))
        assertEquals("255", Programmer.format(255L, Base.DEC, WordSize.BYTE, signed = false))
    }

    @Test fun unsignedRotateUsesBitCount() {
        // ROL by the word size is a no-op; the huge unsigned count must reduce modulo the width.
        val rolled = ProgState(tokens = listOf("1", "ROL", "8"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        assertEquals(1L, Programmer.value(rolled))
        val rotated = ProgState(tokens = listOf("1", "ROL", "1"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        assertEquals(2L, Programmer.value(rotated))
        val ror = ProgState(tokens = listOf("1", "ROR", "1"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        // Bits 0x80, held in the word's two's complement: read back as the unsigned byte they are.
        assertEquals(128L, Programmer.value(ror)!! and 0xFF)
    }

    @Test fun signedQwordMinValueDivisionDoesNotTrap() {
        val bits = "9223372036854775808" // unsigned bits of Long.MIN_VALUE in a qword
        val div = ProgState(tokens = listOf(bits, "÷", "−u", "1"), word = WordSize.QWORD, signed = true)
        assertEquals(Long.MIN_VALUE, Programmer.value(div))
        val mod = ProgState(tokens = listOf(bits, "mod", "−u", "1"), word = WordSize.QWORD, signed = true)
        assertEquals(0L, Programmer.value(mod))
    }

    // 5. Graph state validation.
    @Test fun graphDocumentSanitizesViewportAndParameters() {
        val doc = GraphDocument(
            centerX = Double.NaN, centerY = Double.POSITIVE_INFINITY, span = -3.0,
            parameters = mapOf(
                "a" to StoredParameter(value = 5.0, min = 10.0, max = -10.0), // inverted: dropped
                "b" to StoredParameter(value = Double.NaN, min = -10.0, max = 10.0), // NaN: dropped
                "c" to StoredParameter(value = 99.0, min = -10.0, max = 10.0), // out of range: clamped
            ),
        )
        val state = doc.toState()
        val default = Viewport()
        assertEquals(default.span, state.viewport.span)
        assertFalse('a' in state.parameters)
        assertFalse('b' in state.parameters)
        assertEquals(10.0, state.parameters['c']?.value)
    }

    @Test fun graphViewModelIgnoresNonFiniteInput() = runTest {
        val store = object : GraphStore {
            override fun load() = null
            override fun save(document: GraphDocument) {}
        }
        val vm = GraphViewModel(store, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("gvm", vm)
        val viewport = vm.state.value.viewport
        vm.onViewport(viewport.copy(centerX = Double.NaN))
        assertEquals(viewport, vm.state.value.viewport)
        vm.onViewport(viewport.copy(span = 0.0))
        assertEquals(viewport, vm.state.value.viewport)
        val before = vm.state.value.parameters
        vm.onParameter('a', Double.NaN, snapped = false)
        assertEquals(before, vm.state.value.parameters)
    }

    // 6. Axis labels never render negative zero, and non-finite values read as a dash.
    @Test fun labelAvoidsNegativeZero() {
        assertEquals("0.00", label(-0.00001, 2))
        assertEquals("—", label(Double.NaN, 2))
        assertEquals("−1.50", label(-1.5, 2))
    }

    // 7. Exact recognition only fires for small multiples.
    @Test fun exactRecognitionIgnoresLargeNumbers() {
        assertNull(Exact.recognize(10_000_000.5))
        assertEquals("π/2", Exact.recognize(Math.PI / 2))
    }

    // 8. Converter keeps huge inputs in E-notation so digit entry starts fresh.
    @Test fun converterHugeInputStaysEditable() = runTest {
        val vm = ConverterViewModel(SavedStateHandle())
        vm.seed("1E20")
        vm.onDigit('5')
        assertEquals("5", vm.state.value.input)

        val vm2 = ConverterViewModel(SavedStateHandle())
        vm2.seed("1E3")
        vm2.onDigit('5')
        assertEquals("10005", vm2.state.value.input)
    }
}
