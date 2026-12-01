package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.stats.Statistics
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.calculator.MemoryOp
import com.bernaferrari.calculator.ui.stats.StatisticsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class BatchSixRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    private fun errorOf(expression: String): CalcError = try {
        CalcEngine.evaluate(expression)
        error("$expression did not throw")
    } catch (e: CalcException) {
        e.error
    }

    // 1-2. hyperbolic inverse domain errors, never precision limits.
    @Test fun hyperbolicInverseDomainChecks() {
        for (expression in listOf("cosh⁻¹(-1E100)", "cosh⁻¹(-2)", "cosh⁻¹(0.5)")) {
            assertEquals(CalcError.DOMAIN, errorOf(expression), expression)
        }
        for (expression in listOf("tanh⁻¹(1)", "tanh⁻¹(-1)", "tanh⁻¹(2)", "tanh⁻¹(1E100)")) {
            assertEquals(CalcError.DOMAIN, errorOf(expression), expression)
        }
    }

    // 3. repeat `=` keeps the operator AND the sign of the operand.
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

    // 4. insertText wraps a selection in the function call.
    @Test fun insertTextWrapsSelection() {
        val state = CalcState(editor = Editor("2+3"), selection = Span(0, 3))
        assertEquals("tip(2+3)", Calculator.insertText(state, "tip(").editor.text)
        assertEquals("sinh(2+3)", Calculator.insertText(state, "sinh(").editor.text)
    }

    // 5. statistics at extreme scales complete without allocating kilometers of digits.
    @Test fun statisticsExtremeScales() {
        val summary = Statistics.summarize(listOf(Decimal("1E5000"), Decimal("1E-5000")))
        assertNotNull(summary)
        assertEquals(0, summary.mean.compareTo(Decimal("5E4999")))
        assertEquals(0, summary.max.compareTo(Decimal("1E5000")))
        assertEquals(0, summary.min.compareTo(Decimal("1E-5000")))
    }

    // 6. StatisticsViewModel load race, merge, and −0 digit entry.
    @Test fun statsEarlyClearSurvivesLoad() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(statsData = listOf("1", "2")) }
        val gate = CompletableDeferred<Unit>()
        val slow = object : PreferencesRepository by prefs {
            override fun getUserPreferences() = flow {
                gate.await()
                emit(prefs.getUserPreferences().first())
            }
        }
        val vm = StatisticsViewModel(slow, CoroutineScope(backgroundScope.coroutineContext))
        models.put("stats1", vm)
        vm.onClear()
        gate.complete(Unit)
        yield(); yield()
        assertEquals(emptyList(), vm.state.value.values)
    }

    @Test fun statsEarlyAddMergesBehindLoaded() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(statsData = listOf("1", "2")) }
        val gate = CompletableDeferred<Unit>()
        val slow = object : PreferencesRepository by prefs {
            override fun getUserPreferences() = flow {
                gate.await()
                emit(prefs.getUserPreferences().first())
            }
        }
        val vm = StatisticsViewModel(slow, CoroutineScope(backgroundScope.coroutineContext))
        models.put("stats2", vm)
        vm.onDigit('9')
        vm.onAdd()
        gate.complete(Unit)
        yield(); yield()
        assertEquals(listOf("1", "2", "9"), vm.state.value.values)
        assertEquals(listOf("1", "2", "9"), prefs.getUserPreferences().first().statsData)
    }

    @Test fun statsEarlyTypingKeepsEntryAndLoadsValues() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(statsData = listOf("1", "2")) }
        val gate = CompletableDeferred<Unit>()
        val slow = object : PreferencesRepository by prefs {
            override fun getUserPreferences() = flow {
                gate.await()
                emit(prefs.getUserPreferences().first())
            }
        }
        val vm = StatisticsViewModel(slow, CoroutineScope(backgroundScope.coroutineContext))
        models.put("stats4", vm)
        // Typing is not adding: the half-finished entry must survive the load exactly as typed.
        vm.onDigit('7')
        gate.complete(Unit)
        yield(); yield()
        assertEquals("7", vm.state.value.entry)
        assertEquals(listOf("1", "2"), vm.state.value.values)
    }

    @Test fun statsNegativeZeroDigitEntry() {
        val vm = StatisticsViewModel(
            StoredPreferencesRepository(MemoryStringStore(), UnconfinedTestDispatcher()),
            CoroutineScope(UnconfinedTestDispatcher()),
        )
        models.put("stats3", vm)
        vm.onNegate()
        vm.onDigit('0')
        vm.onDigit('5')
        assertEquals("−5", vm.state.value.entry)
    }

    // 7. graph store sanitizes non-finite doubles and recovers entries individually.
    @Test fun graphStoreSanitizesNonFinite() {
        val store = MemoryStringStore()
        val graphs = StoredGraphStore(store)
        val document = GraphDocument(
            functions = listOf("x"),
            centerX = Double.NaN,
            centerY = Double.POSITIVE_INFINITY,
            span = Double.NaN,
            parameters = mapOf("a" to StoredParameter(value = Double.NaN, min = Double.NEGATIVE_INFINITY, max = Double.POSITIVE_INFINITY)),
        )
        graphs.save(document)
        val loaded = graphs.load()
        assertNotNull(loaded)
        assertEquals(0.0, loaded.centerX)
        assertEquals(0.0, loaded.centerY)
        assertEquals(0.0, loaded.span)
        assertEquals(StoredParameter(1.0, -10.0, 10.0), loaded.parameters["a"])
    }

    @Test fun graphRecentRecoversValidEntries() {
        val store = MemoryStringStore()
        store.put("graph_recent", """[{"id":1,"document":{"functions":["x"],"active":0,"centerX":0.0,"centerY":0.0,"span":0.0,"parameters":{}},"savedAt":5,"pinned":true},{"broken":true}]""")
        val loaded = StoredGraphStore(store).loadRecent()
        assertEquals(1, loaded.size)
        assertEquals(1L, loaded.first().id)
        assertTrue(loaded.first().pinned)
    }

    // 8. history deletion durable + memory math at extreme scales.
    @Test fun deleteEntrySurvivesCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val history = StoredHistoryRepository(store, UnconfinedTestDispatcher())
        val scope = CoroutineScope(backgroundScope.coroutineContext)
        val vm = CalculatorViewModel(history, prefs, SavedStateHandle(), UnconfinedTestDispatcher(), scope)
        models.put("calc1", vm)
        listOf(Key.D2, Key.PLUS, Key.D2, Key.EQUALS).forEach(vm::onKey)
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
        val entry = history.getRecentHistory(10).first().first()
        vm.onDeleteEntry(entry)
        vm.viewModelScope.cancel()
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
        assertTrue(history.getRecentHistory(10).first().none { it.id == entry.id })
    }

    @Test fun clearHistorySurvivesCancellation() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val history = StoredHistoryRepository(store, UnconfinedTestDispatcher())
        val scope = CoroutineScope(backgroundScope.coroutineContext)
        val vm = CalculatorViewModel(history, prefs, SavedStateHandle(), UnconfinedTestDispatcher(), scope)
        models.put("calc2", vm)
        listOf(Key.D2, Key.PLUS, Key.D2, Key.EQUALS).forEach(vm::onKey)
        vm.onClearHistory()
        vm.viewModelScope.cancel()
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
        assertTrue(history.getRecentHistory(10).first().isEmpty())
    }

    @Test fun memoryAddAtExtremeScales() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        prefs.update { it.copy(memories = listOf(Memory("1E5000"))) }
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, SavedStateHandle(), UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc3", vm)
        // 1E-5000 as the current value, added onto a stored 1E5000: dominated, but instant.
        vm.insertNumber("1E-5000")
        withTimeout(5_000) { vm.onMemory(MemoryOp.ADD) }
    }
}
