package com.bernaferrari.calculator

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.domain.stats.Statistics
import com.bernaferrari.calculator.ui.stats.StatisticsViewModel
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsEditingRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    @Test fun statisticsExtremeScales() {
        val summary = Statistics.summarize(listOf(Decimal("1E5000"), Decimal("1E-5000")))
        assertNotNull(summary)
        assertEquals(0, summary.mean.compareTo(Decimal("5E4999")))
        assertEquals(0, summary.max.compareTo(Decimal("1E5000")))
        assertEquals(0, summary.min.compareTo(Decimal("1E-5000")))
    }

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

    @Test fun statisticsReopensScientificValuesForDecimalEditing() {
        val prefs = StoredPreferencesRepository(MemoryStringStore())
        runTest { prefs.update { it.copy(statsData = listOf("1E−10")) } }
        val vm = StatisticsViewModel(prefs)
        models.put("statistics", vm)
        vm.onDelete()
        assertEquals("0.0000000001", vm.state.value.entry)
        vm.onDelete(); vm.onDigit('2')
        assertTrue(vm.onAdd())
        assertEquals("2E−10", vm.state.value.values.single())
    }
}
