package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.programmer.*
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.calculator.MemoryOp
import com.bernaferrari.calculator.ui.programmer.ProgrammerViewModel
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class PersistenceLifecycleRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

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

    @Test fun usageFlushesWhenViewModelIsCleared() = runTest {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val vm = CalculatorViewModel(StoredHistoryRepository(store, UnconfinedTestDispatcher()), prefs, persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("calc", vm)
        vm.onKey(Key.D7)
        models.clear()
        assertEquals(1, prefs.getUserPreferences().first().usage.keys["D7"])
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
