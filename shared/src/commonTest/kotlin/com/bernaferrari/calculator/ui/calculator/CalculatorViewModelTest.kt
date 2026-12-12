package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.clearAndAwait
import com.bernaferrari.calculator.platform.localEpochDay
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.input.CalculatorWork
import com.bernaferrari.calculator.domain.input.Key
import com.bernaferrari.calculator.domain.convert.Category
import com.bernaferrari.calculator.ui.converter.ConverterViewModel
import com.bernaferrari.calculator.domain.model.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModelTest {
    private val models = ViewModelStore()
    private var count = 0
    private val store = MemoryStringStore()
    private val preferences = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
    private val history = StoredHistoryRepository(store, UnconfinedTestDispatcher())
    @BeforeTest fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun tearDown() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }
    private fun vm(
        saved: SavedStateHandle = SavedStateHandle(),
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(),
    ) = CalculatorViewModel(history, preferences, saved, dispatcher, kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher())).also { models.put("vm${count++}", it) }
    private fun snapshot(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

    @Test fun eitherConstantFlickCompletesTheFirstRunTip() = runTest {
        for ((key, text) in listOf(Key.PI to "π", Key.E to "e")) {
            preferences.update { it.copy(swipeHintSeen = false) }
            val calculator = vm()
            calculator.state.first { !it.swipeHintSeen }
            calculator.onSwipeKey(key)
            assertEquals(text, calculator.state.first { it.swipeHintSeen }.text)
            assertTrue(StoredPreferencesRepository(store).getUserPreferences().first().swipeHintSeen)
        }
    }

    @Test fun seededConversionReplacesExpressionAndSupportsUndo() = runTest {
        val saved = SavedStateHandle()
        val calculator = vm(saved)
        calculator.loadExpression("5+5")
        calculator.insertNumber("6.21371192237", replaceCurrent = true)
        assertEquals("6.21371192237", saved.get<String>("text"))
        calculator.onKey(Key.UNDO)
        assertEquals("5+5", saved.get<String>("text"))
    }

    @Test fun seededConversionReplacesOnlyXInRpn() = runTest {
        preferences.update { it.copy(rpn = true) }
        val saved = SavedStateHandle()
        val calculator = vm(saved)
        calculator.insertNumber("7")
        calculator.insertNumber("10")
        calculator.insertNumber("6.21371192237", replaceCurrent = true)
        assertEquals(listOf("6.21371192237", "7"), saved.get<Array<String>>("rpn_stack")?.toList())
    }

    @Test fun initialHintStyleMatchesDefaultPreferences() {
        assertEquals(UserPreferences().hints, vm().state.value.flickHints)
    }

    @Test fun fullHistoryAndExportIncludeTheSameEntries() = runTest {
        repeat(205) { history.insertCalculation(CalculationHistory(expression = "$it+1", result = "${it + 1}")) }
        val calculator = vm()
        val visible = calculator.state.first { it.history.isNotEmpty() }.history
        assertEquals(205, visible.size)
        assertEquals(calculator.historyForExport(), visible)
    }

    @Test fun conversionUsesTheUnderlyingPreviewResultAndRpnRegister() = runTest {
        preferences.updateDecimalPlaces(2)
        val calculator = vm()
        val converter = ConverterViewModel(SavedStateHandle()).apply { onCategory(Category.TIME) }
        calculator.loadExpression("1÷3")
        assertEquals("0.33", calculator.state.first { it.preview != null }.preview)
        converter.seed(assertNotNull(calculator.numberForConverter()))
        assertEquals("20", converter.state.value.output)

        calculator.onKey(Key.EQUALS)
        converter.seed(assertNotNull(calculator.numberForConverter()))
        assertEquals("20", converter.state.value.output)

        preferences.update { it.copy(rpn = true) }
        listOf(Key.D1, Key.EQUALS, Key.D3, Key.DIVIDE).forEach(calculator::onKey)
        converter.seed(assertNotNull(calculator.numberForConverter()))
        assertEquals("20", converter.state.value.output)
    }

    @Test fun namedMemoryKeepsAnExactIntegerAndASymbolicFractionAfterReload() = runTest {
        val calculator = vm()
        calculator.loadExpression("1000000000000001")
        calculator.onStoreMemory()
        calculator.loadExpression("1÷3")
        calculator.onStoreMemory()
        val reopenedPreferences = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val reopened = CalculatorViewModel(history, reopenedPreferences, SavedStateHandle(), UnconfinedTestDispatcher(),
            kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()))
        models.put("reopened", reopened)

        reopened.onRecallMemory(0)
        assertEquals("1000000000000001", reopened.state.first().text)
        reopened.onKey(Key.CLEAR)
        reopened.onRecallMemory(1)
        listOf(Key.TIMES, Key.D3, Key.EQUALS).forEach(reopened::onKey)
        val result = reopened.state.first { it.resultShown }.resultDisplay
        assertEquals("1", result?.decimal?.text)
        assertFalse(assertNotNull(result).decimal.approximate)
    }

    @Test fun memoryAdditionKeepsTheLowDigitsAndReadsLegacyMemories() = runTest {
        preferences.update { it.copy(memories = listOf(Memory("1000000000000001", "Running total"))) }
        val calculator = vm()
        calculator.loadExpression("2")
        calculator.onMemory(MemoryOp.ADD)
        assertEquals(Memory("1000000000000003", "Running total"), preferences.getUserPreferences().first().memories.single())
    }

    @Test fun editingHistoryInRpnDoesNotReplaceTheStandardDraft() = runTest {
        val saved = SavedStateHandle()
        val calculator = vm(saved)
        calculator.loadExpression("5+5")
        preferences.update { it.copy(rpn = true) }
        calculator.state.first { it.rpn }
        calculator.onEditExpression(CalculationHistory(expression = "2+3", result = "5"))
        assertEquals("5+5", saved.get<String>("text"))
    }

    @Test fun repeatedEqualsSurvivesRecreation() = runTest {
        val saved = SavedStateHandle()
        val original = vm(saved)
        listOf(Key.D2, Key.PLUS, Key.D3, Key.EQUALS).forEach(original::onKey)
        val restored = vm(snapshot(saved))
        restored.onKey(Key.EQUALS)
        assertEquals("8", restored.state.first { it.resultShown }.text)
    }

    @Test fun chainedOperandSurvivesRecreationAndHistoryEditing() = runTest {
        preferences.updateDecimalPlaces(2)
        val saved = SavedStateHandle()
        val original = vm(saved)
        listOf(Key.D1, Key.D0, Key.DIVIDE, Key.D3, Key.EQUALS, Key.TIMES, Key.D3).forEach(original::onKey)

        val restored = vm(snapshot(saved))
        val preview = restored.state.first { it.preview != null }
        assertEquals("3.33×3", preview.text)
        assertEquals("10", preview.preview)
        restored.onKey(Key.EQUALS)
        assertEquals("10", restored.state.first { it.resultShown }.text)

        val entry = history.getAllHistory().first().single { it.result == "10" }
        restored.onEditExpression(entry)
        restored.onKey(Key.EQUALS)
        assertEquals("10", restored.state.first { it.resultShown }.text)
    }

    @Test fun keysContinueFromPendingEqualsAndClearCancelsIt() = runTest {
        val saved = SavedStateHandle()
        val calculator = vm(saved, StandardTestDispatcher(testScheduler))
        listOf(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS).forEach(calculator::onKey)
        assertEquals("1÷3", saved.get<String>("text"))
        listOf(Key.TIMES, Key.D3, Key.EQUALS).forEach(calculator::onKey)
        runCurrent()
        assertEquals("1", saved.get<String>("text"))

        calculator.loadExpression("3000!")
        calculator.onKey(Key.EQUALS)
        calculator.onKey(Key.CLEAR)
        calculator.onKey(Key.D7)
        runCurrent()
        assertEquals("7", saved.get<String>("text"))
        assertEquals(2, history.getHistoryCount())
    }

    @Test fun tapePersistsTheExactResultAlongsideTheDisplayedDecimal() = runTest {
        val calculator = vm()
        calculator.loadExpression("1÷3")
        calculator.onKey(Key.EQUALS)

        val entry = StoredHistoryRepository(store).getAllHistory().first().single()
        assertEquals("0.333333333333333", entry.result)
        assertEquals("1⁄3", entry.exactResult)
        assertEquals("1/3", Calculator.exactResultForCopy(entry.copy(resultOperand = null)))
    }

    @Test fun recallingTwoRoundedHistoryEntriesSurvivesRecreation() = runTest {
        preferences.updateDecimalPlaces(2)
        val saved = SavedStateHandle()
        val calculator = vm(saved)
        calculator.loadExpression("1÷3")
        calculator.onKey(Key.EQUALS)
        val entry = history.getAllHistory().first().single()
        assertEquals("0.33", entry.result)
        calculator.onKey(Key.CLEAR)
        calculator.onUseResult(entry)
        calculator.onKey(Key.PLUS)
        calculator.onUseResult(entry)
        val restored = vm(snapshot(saved))
        restored.onKey(Key.EQUALS)
        restored.onKey(Key.TIMES)
        restored.onKey(Key.D3)
        restored.onKey(Key.EQUALS)
        assertEquals("2", restored.state.first { it.resultShown }.text)
    }

    @Test fun moreDigitsRequestsProgressivelyLargerBatches() = runTest {
        val calculator = vm()
        calculator.loadExpression("1÷3")
        calculator.onKey(Key.EQUALS)

        for (digits in listOf(120, 500, 1_000)) {
            calculator.onMoreDigits()
            val result = calculator.state.first().extendedDisplay
            assertEquals(digits, result?.significantDigits)
            assertEquals("0." + "3".repeat(digits), result?.text)
        }
    }

    @Test fun reopeningUnchangedHistoryRetainsItsOriginalAngleMode() = runTest {
        val calculator = vm()
        calculator.loadExpression("sin(30)")
        calculator.onKey(Key.EQUALS)
        val entry = history.getAllHistory().first().single()
        assertNotNull(entry.resultOperand)

        preferences.updateAngleUnit(AngleUnit.RADIANS)
        calculator.onEditExpression(entry)
        calculator.onKey(Key.EQUALS)
        assertEquals("0.5", calculator.state.first { it.resultShown }.text)
        assertFalse(history.getAllHistory().first().first().approximate)
    }

    @Test fun editingHistoryKeepsTheDisplayedAngleUntilExplicitlyChanged() = runTest {
        val calculator = vm()
        calculator.loadExpression("sin(30)")
        calculator.onKey(Key.EQUALS)
        val entry = history.getAllHistory().first().single()
        preferences.updateAngleUnit(AngleUnit.RADIANS)
        calculator.onEditExpression(entry)
        assertEquals(AngleUnit.DEGREES, calculator.state.first { !it.resultShown && it.text == "sin(30)" }.angleUnit)
        listOf(Key.PLUS, Key.D0, Key.EQUALS).forEach(calculator::onKey)
        assertEquals("0.5", calculator.state.first { it.resultShown }.text)
        calculator.onEditExpression(entry)
        calculator.onToggleAngleUnit()
        calculator.onKey(Key.EQUALS)
        assertTrue(calculator.state.first { it.resultShown }.text.startsWith("−0.988"))
    }

    @Test fun converterWaitsForEveryQueuedEquals() = runTest {
        val calculator = vm(dispatcher = StandardTestDispatcher(testScheduler))
        listOf(Key.D1, Key.PLUS, Key.D2, Key.EQUALS, Key.TIMES, Key.D3, Key.EQUALS).forEach(calculator::onKey)
        assertEquals("9", calculator.numberForConverter())
    }

    @Test fun cursorSurvivesRecreation() = runTest {
        val saved = SavedStateHandle()
        val original = vm(saved)
        listOf(Key.D1, Key.D2, Key.D3).forEach(original::onKey)
        original.onCursorMoved(1)
        val restored = vm(snapshot(saved))
        restored.onKey(Key.D9)
        assertEquals("1923", restored.state.first { it.text == "1923" }.text)
    }

    @Test fun rpnStackAndUnfinishedEntrySurviveRecreation() = runTest {
        preferences.update { it.copy(rpn = true) }
        val saved = SavedStateHandle()
        val original = vm(saved)
        listOf(Key.D5, Key.EQUALS, Key.D1, Key.D2, Key.DOT).forEach(original::onKey)
        val restored = vm(snapshot(saved))
        assertEquals(listOf("12.", "5"), restored.state.first { it.rpn }.stack)
        restored.onKey(Key.D5)
        restored.onKey(Key.PLUS)
        assertEquals(listOf("17.5"), restored.state.first { it.stack == listOf("17.5") }.stack)
    }

    @Test fun undoDoesNotUndoPreferences() = runTest {
        val calculator = vm()
        listOf(Key.D1, Key.D2).forEach(calculator::onKey)
        preferences.updateAngleUnit(AngleUnit.RADIANS)
        preferences.updateDecimalPlaces(2)
        calculator.onKey(Key.UNDO)
        assertEquals(AngleUnit.RADIANS, calculator.state.first { it.text == "1" }.angleUnit)
        calculator.onKey(Key.DIVIDE); calculator.onKey(Key.D3); calculator.onKey(Key.EQUALS)
        assertEquals("0.33", calculator.state.first { it.resultShown }.text)
    }

    @Test fun deleteCalculateAndUndoThroughViewModelKeepsBothResults() = runTest {
        val calculator = vm()
        listOf(Key.D1, Key.PLUS, Key.D1, Key.EQUALS).forEach(calculator::onKey)
        val deleted = history.getAllHistory().first().single()
        calculator.onDeleteEntry(deleted)
        listOf(Key.D2, Key.PLUS, Key.D2, Key.EQUALS).forEach(calculator::onKey)
        calculator.onRestore(listOf(deleted))
        assertEquals(setOf("2", "4"), history.getAllHistory().first().map { it.result }.toSet())
    }

    @Test fun moreDigitsShowsLoadingWhilePending() = runTest {
        val calculator = vm(dispatcher = StandardTestDispatcher(testScheduler))
        listOf(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS).forEach(calculator::onKey)
        calculator.state.first { it.resultShown && it.resultDisplay?.canRefine == true }
        calculator.onMoreDigits()
        assertTrue(calculator.state.value.refiningDigits)
        runCurrent()
        assertFalse(calculator.state.value.refiningDigits)
    }

    @Test fun refinementExhaustionDisablesAndSignals() = runTest {
        val calculator = vm(dispatcher = StandardTestDispatcher(testScheduler))
        listOf(Key.D1, Key.DIVIDE, Key.D3, Key.EQUALS).forEach(calculator::onKey)
        calculator.state.first { it.resultShown && it.resultDisplay?.canRefine == true }
        var failed = false
        val job = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch {
            calculator.refinementFailed.first()
            failed = true
        }
        // A worker that comes back with nothing, like a refinement timing out.
        CalculatorWork.remote = { CalculatorWork.Reply() }
        try {
            calculator.onMoreDigits()
            runCurrent()
            assertTrue(failed)
            assertFalse(calculator.state.value.refiningDigits)
            assertFalse(calculator.state.value.resultDisplay?.canRefine == true)
        } finally {
            CalculatorWork.remote = null
            job.cancel()
        }
    }

    @Test fun backToBackMemoryOperationsKeepBothMutations() = runTest {
        val calculator = vm()
        listOf(Key.D4, Key.PLUS, Key.D2, Key.EQUALS).forEach(calculator::onKey)
        calculator.state.first { it.resultShown }
        // Store and rename fired one after another: the rename must not lose the store.
        calculator.onStoreMemory()
        calculator.onRenameMemory(0, "answer")
        val memories = preferences.getUserPreferences().first().memories
        assertEquals(1, memories.size)
        assertEquals("6", memories.single().value)
        assertEquals("answer", memories.single().label)
        // Two rapid renames compose instead of the second clobbering the first's base.
        calculator.onRenameMemory(0, "the")
        calculator.onRenameMemory(0, "the answer")
        assertEquals("the answer", preferences.getUserPreferences().first().memories.single().label)
    }

    @Test fun localEpochDayDiffersAcrossTimezonesAtTheSameInstant() {
        val instant = kotlin.time.Instant.parse("2026-06-15T01:30:00Z")
        val losAngeles = localEpochDay(instant, "America/Los_Angeles")
        val tokyo = localEpochDay(instant, "Asia/Tokyo")
        assertEquals(tokyo, losAngeles + 1)
        val summer = kotlin.time.Instant.parse("2026-06-15T07:30:00Z")
        val winter = kotlin.time.Instant.parse("2026-01-15T07:30:00Z")
        assertEquals(localEpochDay(summer, "UTC"), localEpochDay(summer, "America/Los_Angeles"))
        assertEquals(localEpochDay(winter, "UTC") - 1, localEpochDay(winter, "America/Los_Angeles"))
    }
}
