package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.programmer.*
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.converter.ConverterViewModel
import com.bernaferrari.calculator.ui.graph.GraphViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewAuditTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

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

    @Test fun removingEarlierGraphKeepsLastFunctionSelected() {
        val store = object : GraphStore {
            override fun load() = GraphDocument(functions = listOf("x", "x²", "x³"), active = 2)
            override fun save(document: GraphDocument) {}
        }
        val vm = GraphViewModel(store, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("graph", vm)
        vm.onRemove(0)
        assertEquals("x³", vm.state.value.activeFunction.text)
    }

    @Test fun converterActivatingOutputPreservesSmallValue() {
        val vm = ConverterViewModel(SavedStateHandle())
        vm.seed("0.000000001")
        val before = vm.state.value.output
        assertTrue(before.contains('E'))
        vm.onActivate(false)
        assertEquals(before, vm.state.value.input)
    }

    @Test fun unsignedDivisionUsesUnsignedOperands() {
        val s = ProgState(tokens = listOf("255", "÷", "2"), word = WordSize.BYTE, signed = false)
        assertEquals(127L, Programmer.value(s))
    }

    @Test fun sameBasePreservesNegativeHighBitLiteral() {
        val s = ProgState(tokens = listOf("−u", "255"), word = WordSize.BYTE)
        assertEquals(Programmer.value(s), Programmer.value(Programmer.withBase(s, Base.DEC)))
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

    @Test fun savedFunctionDoesNotTurnEmptyArgumentIntoZero() {
        assertNull(CalcEngine.evaluateOrNull("double()", functions = listOf(UserFunction("double", "x*2"))))
    }

    @Test fun usageFlushesWhenViewModelIsCleared() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        vm.onKey(Key.D7)
        models.clear()
        assertEquals(1, prefs.getUserPreferences().first().usage.keys["D7"])
    }

    @Test fun shortcutScientificNotationPreservesExponent() {
        assertEquals(Decimal(1000), CalcEngine.evaluate(SpokenMath.normalize("1E3")))
    }

    @Test fun statisticsWritesSurviveViewModelCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val persist = CoroutineScope(UnconfinedTestDispatcher())
        val vm = com.bernaferrari.calculator.ui.stats.StatisticsViewModel(prefs, persist)
        models.put("stats", vm)
        vm.onDigit('4')
        vm.onAdd()
        // Leaving the screen cancels the view model's scope; the write must already be out the door.
        vm.viewModelScope.cancel()
        assertEquals(listOf("4"), prefs.getUserPreferences().first().statsData)
    }

    @Test fun statisticsDeleteSkipsHugeExponents() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(statsData = listOf("1E+500")) }
        val vm = com.bernaferrari.calculator.ui.stats.StatisticsViewModel(prefs, CoroutineScope(UnconfinedTestDispatcher()))
        models.put("stats", vm)
        kotlinx.coroutines.yield()
        vm.onDelete()
        // The 10^500 value can't become a plain string, so the raw text comes back for editing.
        assertEquals("1E+500", vm.state.value.entry)
        assertEquals(emptyList(), vm.state.value.values)
    }

    @Test fun statisticsLoadDoesNotClobberTyping() = runTest {
        val store = MemoryStringStore()
        val inner = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val prefs = object : com.bernaferrari.calculator.domain.repository.PreferencesRepository by inner {
            override fun getUserPreferences() = flow<UserPreferences> {
                gate.await()
                emitAll(inner.getUserPreferences())
            }
        }
        prefs.update { it.copy(statsData = listOf("7")) }
        val vm = com.bernaferrari.calculator.ui.stats.StatisticsViewModel(prefs, CoroutineScope(UnconfinedTestDispatcher()))
        models.put("stats", vm)
        // The person starts typing before the stored list arrives.
        vm.onDigit('3')
        gate.complete(Unit)
        kotlinx.coroutines.yield()
        assertEquals("3", vm.state.value.entry)
        // Typing isn't adding: the stored list still loads beside the half-finished entry.
        assertEquals(listOf("7"), vm.state.value.values)
    }

    @Test fun settingsWritesSurviveViewModelCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val persist = CoroutineScope(UnconfinedTestDispatcher())
        val vm = com.bernaferrari.calculator.ui.settings.SettingsViewModel(prefs, StoredHistoryRepository(store, UnconfinedTestDispatcher()), persist)
        models.put("settings", vm)
        vm.setHaptics(false)
        vm.viewModelScope.cancel()
        assertEquals(false, prefs.getUserPreferences().first().hapticFeedback)
    }
}
