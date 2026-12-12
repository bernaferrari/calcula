package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class RpnOperationRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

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

    @Test fun rpnUnderflowCollapsesToZero() {
        val state = RpnState(stack = listOf(CalcEngine.Value(Decimal("1E-5001")), CalcEngine.Value(Decimal("1E-5000"))), decimalPlaces = 2)
        val (next, outcome) = Rpn.press(state, Key.TIMES)
        assertNull(next.error)
        assertEquals(Decimal.ZERO, next.stack.first().displayValue)
        assertEquals("0", (outcome as? RpnOutcome.Evaluated)?.result)
    }

    @Test fun customRpnFunctionPreservesY() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true, functions = listOf(UserFunction("double", "x*2"))) }
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("3", "7", "9")))
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        vm.onInsertText("double(")
        assertEquals(listOf("6", "7", "9"), saved.get<Array<String>>("rpn_stack")!!.toList())
    }

    @Test fun customRpnFunctionUsesRadians() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true, angleUnit = AngleUnit.RADIANS, functions = listOf(UserFunction("wave", "sin(x)"))) }
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("1")))
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        vm.onInsertText("wave(")
        val actual = saved.get<Array<String>>("rpn_stack")!!.first().toDouble()
        assertEquals(kotlin.math.sin(1.0), actual, 1e-12)
    }

    @Test fun rpnFormattingHonorsScientificPreference() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true, notation = Notation.SCIENTIFIC) }
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, SavedStateHandle(), UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        listOf(Key.D2, Key.EQUALS, Key.D3, Key.PLUS).forEach(vm::onKey)
        val state = vm.state.first { it.rpn }
        assertTrue(state.stack.first().contains('E'), "Scientific stack display was ${state.stack}")
    }

    @Test fun clearingRpnPreservesNotation() {
        assertEquals(Notation.SCIENTIFIC, Rpn.press(RpnState(stack = listOf(CalcEngine.Value(Decimal(2))), notation = Notation.SCIENTIFIC), Key.CLEAR).first.notation)
    }

    @Test fun rpnCanOperateOnLargePreciseNumbers() {
        val value = Decimal("1.234567890123456E5000")
        val (state, outcome) = Rpn.press(RpnState(stack = listOf(CalcEngine.Value(value))), Key.ABS)
        assertTrue(outcome is RpnOutcome.Evaluated, "$outcome")
        assertNull(state.error)
    }

    @Test fun libraryFunctionsRoundRpnLikeKeypadOperations() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true, decimalPlaces = 2) }
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("2")))
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calculator", vm)
        vm.onInsertText("√(")
        assertEquals("1.41", vm.state.first { it.rpn }.stack.first())
        assertTrue(Decimal(saved.get<Array<String>>("rpn_stack")!!.first()) > Decimal("1.41"))
    }

    @Test fun libraryRpnOperationsRecordHistoryAndReportDomainErrors() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true) }
        val history = StoredHistoryRepository(store, UnconfinedTestDispatcher())
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("9")))
        val vm = CalculatorViewModel(history, prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calculator", vm)
        vm.onInsertText("√(")
        assertEquals("3", history.getAllHistory().first().single().result)
        vm.onKey(Key.NEGATE)
        vm.onInsertText("√(")
        assertEquals(CalcError.DOMAIN, vm.state.first { it.rpn }.error)
        assertEquals(1, history.getAllHistory().first().size)
        assertEquals("-3", saved.get<Array<String>>("rpn_stack")!!.first())
    }

    @Test fun libraryFunctionsAcceptLargeRpnArguments() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(rpn = true) }
        val saved = SavedStateHandle(mapOf("rpn_stack" to arrayOf("1.234567890123456E5000")))
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, saved, UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calculator", vm)
        vm.onInsertText("abs(")
        assertEquals(Decimal("1.234567890123456E5000"), Decimal(saved.get<Array<String>>("rpn_stack")!!.first()))
    }
}
