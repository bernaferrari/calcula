package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.programmer.*
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.Separators
import com.bernaferrari.calculator.ui.calculator.usesAngleUnit
import com.bernaferrari.calculator.ui.calculator.pastable
import com.bernaferrari.calculator.ui.converter.ConverterViewModel
import com.bernaferrari.calculator.ui.graph.GraphViewModel
import com.bernaferrari.calculator.ui.programmer.ProgrammerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class BatchFiveRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    // 1. pastable strips zero-width spaces (wordAt itself is covered in ComposeSmokeTest).
    @Test fun pastableStripsZeroWidthSpace() {
        assertEquals("1234567", pastable("1,234,567", '.'))
        assertEquals("1234567", pastable("1,234,567".replace(",", ",​"), '.'))
        assertEquals("1234567", pastable("1\u2009234\u2009567", '.'))
    }

    // 2. function-run coloring.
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

    // 3. usesAngleUnit.
    @Test fun angleUnitDetection() {
        for (yes in listOf("sin(30)", "sec(60)", "csc(45)", "cot(30)", "sin⁻¹(0.5)", "cos(45)+2")) {
            assertTrue(usesAngleUnit(yes), "$yes should use angles")
        }
        for (no in listOf("sinh(1)", "cosh(2)", "tanh(3)", "2+2")) {
            assertFalse(usesAngleUnit(no), "$no should not use angles")
        }
    }

    // 4. GraphViewModel passes user functions into editor operations.
    private fun graphVm(functions: List<UserFunction>, initial: String = ""): GraphViewModel {
        val store = object : GraphStore {
            override fun load() = if (initial.isEmpty()) null else GraphDocument(functions = listOf(initial), active = 0)
            override fun save(document: GraphDocument) {}
        }
        val prefs = StoredPreferencesRepository(MemoryStringStore(), UnconfinedTestDispatcher())
        runBlocking { prefs.update { it.copy(functions = functions) } }
        val vm = GraphViewModel(store, prefs, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("graph-${System.nanoTime()}", vm)
        return vm
    }

    @Test fun graphDeleteRemovesWholeCustomFunctionCall() = runTest {
        val vm = graphVm(listOf(UserFunction("tip", "x×0.18")), "tip(")
        vm.state.first { it.userFunctions.isNotEmpty() }
        // Deleting right after `tip(` must eat the whole call, not just one letter.
        vm.onKey(Key.DELETE)
        assertEquals("", vm.state.value.activeFunction.text)
    }

    @Test fun graphCursorSnapsOutOfCustomFunctionName() = runTest {
        val vm = graphVm(listOf(UserFunction("tip", "x×0.18")), "tip(5)")
        vm.state.first { it.userFunctions.isNotEmpty() }
        // ti|p( is inside the name: the cursor snaps past it rather than splitting the call.
        vm.onCursorMoved(2)
        val cursor = vm.state.value.activeFunction.editor.cursor
        assertTrue(cursor == 0 || cursor >= 4, "cursor landed inside the name at $cursor")
    }

    // 5. UserFunctions expansion around variables and built-ins.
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

    // 6. ProgrammerViewModel persistence + non-clobbering load.
    @Test fun programmerWritesSurviveViewModelCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val scope = CoroutineScope(backgroundScope.coroutineContext)
        val vm = ProgrammerViewModel(prefs, scope)
        models.put("prog", vm)
        vm.onBase(Base.HEX)
        vm.viewModelScope.cancel()
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
        assertEquals(Base.HEX, prefs.getUserPreferences().first().programmerBase)
    }

    @Test fun programmerLoadDoesNotClobberEarlyEdits() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(programmerBase = Base.HEX) }
        val gate = CompletableDeferred<Unit>()
        val slow = object : PreferencesRepository by prefs {
            override fun getUserPreferences() = flow {
                gate.await()
                emit(prefs.getUserPreferences().first())
            }
        }
        val vm = ProgrammerViewModel(slow, CoroutineScope(backgroundScope.coroutineContext))
        models.put("prog2", vm)
        // The person switches to octal before the stored preferences arrive.
        vm.onBase(Base.OCT)
        gate.complete(Unit)
        kotlinx.coroutines.yield(); kotlinx.coroutines.yield()
        assertEquals(Base.OCT, vm.state.value.base)
    }

    // 7. CalculatorViewModel corrupted saved state + persistence.
    @Test fun corruptedRpnStackDoesNotCrash() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true) }
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("3", "garbage!!", "9")))
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        val state = vm.state.first { it.stack.isNotEmpty() }
        assertEquals(2, state.stack.size)
    }

    @Test fun calculatorHistorySurvivesViewModelCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val history = StoredHistoryRepository(store, UnconfinedTestDispatcher())
        val scope = CoroutineScope(backgroundScope.coroutineContext)
        val vm = CalculatorViewModel(history, prefs, SavedStateHandle(), UnconfinedTestDispatcher(), scope)
        models.put("calc", vm)
        listOf(Key.D2, Key.PLUS, Key.D2, Key.EQUALS).forEach(vm::onKey)
        vm.viewModelScope.cancel()
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
        assertTrue(history.getRecentHistory(10).first().any { it.expression.contains("2+2") || it.result == "4" })
    }

    // 8. ConverterViewModel huge exponents.
    @Test fun converterHugeExponentTyping() {
        val digit = ConverterViewModel(SavedStateHandle())
        digit.seed("1E50")
        digit.onDigit('5')
        assertEquals("5", digit.state.value.input)
        val decimal = ConverterViewModel(SavedStateHandle())
        decimal.seed("1E50")
        decimal.onDecimal()
        assertEquals("0.", decimal.state.value.input)
        val delete = ConverterViewModel(SavedStateHandle())
        delete.seed("1E−50")
        delete.onDelete()
        assertEquals("", delete.state.value.input)
    }

    // 9. KeyPoints degenerate input and exact-zero bisection.
    @Test fun keyPointsDegenerateRanges() {
        val f = Plot.compile("x")!!
        assertTrue(KeyPoints.of(f, Double.NaN, 10.0).isEmpty())
        assertTrue(KeyPoints.of(f, 10.0, 10.0).isEmpty())
        assertTrue(KeyPoints.of(f, 10.0, 5.0).isEmpty())
    }

    @Test fun keyPointsExactZeroBisection() {
        val f = Plot.compile("x-2") ?: Plot.compile("x−2")!!
        val points = KeyPoints.of(f, 0.0, 10.0)
        assertTrue(points.any { kotlin.math.abs(it.x - 2.0) < 1e-6 }, "root at 2 missing: $points")
    }

    // 10. SpokenMath curly apostrophe + "negative".
    @Test fun spokenMathCurlyApostrophe() {
        val normalized = SpokenMath.normalize("what’s negative 5 times 3 = ?")
        assertTrue('−' in normalized, "missing minus in $normalized")
        assertTrue('×' in normalized, "missing times in $normalized")
        assertFalse(normalized.contains("what"), "prefix survived in $normalized")
    }

    // 11. Fractions huge scales.
    @Test fun fractionsHugeScaleReturnsNullQuickly() {
        assertNull(Fractions.of(Decimal("1E-10000")))
        assertNull(Fractions.of(Decimal("1E10000")))
        val half = Decimal("0.5000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000")
        val f = Fractions.of(half)
        assertNotNull(f)
        assertEquals("1", f.numerator.toString())
        assertEquals("2", f.denominator.toString())
    }
}
