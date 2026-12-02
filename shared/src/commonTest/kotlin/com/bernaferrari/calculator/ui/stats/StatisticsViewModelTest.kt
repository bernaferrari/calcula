package com.bernaferrari.calculator.ui.stats

import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun unfinishedCorrectionSurvivesReopening() = runTest {
        val prefs = MemoryPreferences(listOf("12", "34"))
        val first = StatisticsViewModel(prefs, backgroundScope)
        first.onDelete()
        first.onDelete()
        first.viewModelScope.cancel()
        val reopened = StatisticsViewModel(prefs, backgroundScope)
        assertEquals(StatsState(listOf("12"), "3"), reopened.state.value)
        reopened.onDigit('5')
        reopened.onAdd()
        assertEquals(listOf("12", "35"), prefs.state.value.statsData)
        assertEquals("", prefs.state.value.statsEntry)
        reopened.viewModelScope.cancel()
    }

    @Test fun deletingAnEntryReopensThePreviousValueOnlyOnTheNextPress() {
        val prefs = MemoryPreferences(listOf("12", "34"))
        val vm = StatisticsViewModel(prefs, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        vm.onDigit('5')
        vm.onDelete()
        assertEquals(StatsState(listOf("12", "34"), ""), vm.state.value)
        vm.onDelete()
        assertEquals(StatsState(listOf("12"), "34"), vm.state.value)
        assertEquals(listOf("12"), prefs.state.value.statsData)
        vm.onDelete()
        assertEquals("3", vm.state.value.entry)
        assertEquals(listOf("12"), vm.state.value.values)
    }

    @Test fun reopenedValuesCanBeCorrectedAndAddedWithoutDuplicates() {
        val prefs = MemoryPreferences(listOf("12", "−34.5"))
        val vm = StatisticsViewModel(prefs, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        vm.onDelete()
        assertEquals("−34.5", vm.state.value.entry)
        vm.onDelete()
        vm.onDigit('6')
        assertTrue(vm.onAdd())
        assertEquals(StatsState(listOf("12", "−34.6"), ""), vm.state.value)
        assertEquals(vm.state.value.values, prefs.state.value.statsData)
    }

    @Test fun repeatedBackspaceWalksThroughTheListAndStopsAtEmpty() {
        val vm = StatisticsViewModel(MemoryPreferences(listOf("1", "2")), kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        repeat(6) { vm.onDelete() }
        assertEquals(StatsState(), vm.state.value)
    }
    @Test fun editsBeforeLoadAndDuringWritesAreRebasedNotLost() = runTest {
        val prefs = GatedMemoryPreferences(listOf("12", "34"))
        val vm = StatisticsViewModel(prefs, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        // The stored list has not arrived yet: add 9, reopen it for editing, turn it into 8, add.
        vm.onDigit('9')
        assertTrue(vm.onAdd())
        assertEquals(listOf("9"), vm.state.value.values)
        vm.onDelete()
        assertEquals("9", vm.state.value.entry)
        assertEquals(emptyList(), vm.state.value.values)
        vm.onDelete()
        vm.onDigit('8')
        assertTrue(vm.onAdd())
        // Cancelling the screen must not cancel the durable writes.
        vm.viewModelScope.cancel()
        prefs.readGate.complete(Unit)
        // A screen opened now can only see what has been committed so far.
        val fresh = StatisticsViewModel(prefs, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("12", "34"), fresh.state.value.values)
        prefs.writeGate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("12", "34", "8"), prefs.state.value.statsData)
        // …and the already open screen follows the durable commits as they land.
        assertEquals(listOf("12", "34", "8"), fresh.state.value.values)
        fresh.viewModelScope.cancel()
    }

    @Test fun clearWinsOverEverythingBeforeIt() = runTest {
        val prefs = GatedMemoryPreferences(listOf("12", "34"))
        val vm = StatisticsViewModel(prefs, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        vm.onDigit('9')
        assertTrue(vm.onAdd())
        vm.onClear()
        prefs.readGate.complete(Unit)
        prefs.writeGate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(emptyList(), prefs.state.value.statsData)
        assertEquals(StatsState(), vm.state.value)
    }

    @Test fun undoDelayedClearRestoresStoredRowsAndPreservesNewInput() = runTest {
        val prefs = GatedMemoryPreferences(listOf("11", "22"))
        val vm = StatisticsViewModel(prefs, backgroundScope)
        vm.onDigit('7')
        vm.onClear()
        val undo = vm.undo.value!!
        vm.onDigit('3')
        vm.onAdd()
        vm.undoRemoval(undo)
        prefs.readGate.complete(Unit)
        prefs.writeGate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("11", "22", "3"), prefs.state.value.statsData)
        assertEquals("7", vm.state.value.entry)
        vm.viewModelScope.cancel()
    }

    @Test fun undoRemovedDuplicateKeepsItsPosition() = runTest {
        val prefs = MemoryPreferences(listOf("1", "4", "1"))
        val vm = StatisticsViewModel(prefs, backgroundScope)
        vm.onRemove(0)
        val undo = vm.undo.value!!
        vm.onDigit('2')
        vm.onAdd()
        vm.undoRemoval(undo)
        vm.undoRemoval(undo)
        assertEquals(listOf("1", "4", "1", "2"), prefs.state.value.statsData)
        vm.viewModelScope.cancel()
    }

    @Test fun removingOutOfRangeIndexIsIgnored() = runTest {
        val vm = StatisticsViewModel(MemoryPreferences(listOf("1", "2")), kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        vm.onRemove(5)
        vm.onRemove(-1)
        assertEquals(listOf("1", "2"), vm.state.value.values)
    }
}

/** Memory preferences whose first read and whose writes can be held until the test releases them;
 * writes are serialized through a lock, as the real repository's are. */
private class GatedMemoryPreferences(
    values: List<String>,
    private val backing: MemoryPreferences = MemoryPreferences(values),
) : PreferencesRepository by backing {
    val state get() = backing.state
    val readGate = CompletableDeferred<Unit>()
    val writeGate = CompletableDeferred<Unit>()
    private val writes = Mutex()

    override fun getUserPreferences() = flow {
        readGate.await()
        emitAll(state)
    }

    override suspend fun update(change: (UserPreferences) -> UserPreferences) {
        writes.withLock {
            writeGate.await()
            backing.update(change)
        }
    }
}

private class MemoryPreferences(values: List<String>) : PreferencesRepository {
    val state = MutableStateFlow(UserPreferences(statsData = values))
    override fun getUserPreferences() = state
    override suspend fun update(change: (UserPreferences) -> UserPreferences) { state.value = change(state.value) }
    override suspend fun updateThemeMode(themeMode: ThemeMode) = update { it.copy(themeMode = themeMode) }
    override suspend fun updatePalette(palette: AppPalette) = update { it.copy(palette = palette) }
    override suspend fun updateColorStyle(style: ColorStyle) = update { it.copy(colorStyle = style) }
    override suspend fun updateAngleUnit(angleUnit: AngleUnit) = update { it.copy(angleUnit = angleUnit) }
    override suspend fun updateDecimalPlaces(decimalPlaces: Int) = update { it.copy(decimalPlaces = decimalPlaces) }
    override suspend fun updateHapticFeedback(enabled: Boolean) = update { it.copy(hapticFeedback = enabled) }
    override suspend fun updateShowHistory(enabled: Boolean) = update { it.copy(showHistory = enabled) }
    override suspend fun updateDecimalSeparator(separator: DecimalSeparator) = update { it.copy(decimalSeparator = separator) }
    override suspend fun updateFlickHints(hints: FlickHints?) = update { it.copy(flickHints = hints) }
    override suspend fun updateSoundEnabled(enabled: Boolean) = update { it.copy(soundEnabled = enabled) }
    override suspend fun updateReduceMotion(enabled: Boolean) = update { it.copy(reduceMotion = enabled) }
    override suspend fun markSwipeHintSeen() = update { it.copy(swipeHintSeen = true) }
    override suspend fun updateKeypadScale(scale: Float) = update { it.copy(keypadScale = scale) }
    override suspend fun updateGraphKeypadScale(scale: Float) = update { it.copy(graphKeypadScale = scale) }
}
