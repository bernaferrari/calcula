package com.bernaferrari.calculator.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.bernaferrari.calculator.domain.model.FlickHints
import com.bernaferrari.calculator.ui.calculator.MainKeypad
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.rememberLazyListState
import com.bernaferrari.calculator.domain.model.CalculationHistory
import com.bernaferrari.calculator.ui.calculator.Tape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import com.bernaferrari.calculator.ui.calculator.CalculatorUiState
import com.bernaferrari.calculator.ui.calculator.FitText
import com.bernaferrari.calculator.ui.calculator.RpnEntry
import com.bernaferrari.calculator.ui.calculator.ExpressionText
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.input.key.Key as HardwareKey
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.bernaferrari.calculator.domain.model.PinnedTool
import com.bernaferrari.calculator.ui.calculator.ToolActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.material3.MaterialTheme
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.programmer.WordSize
import com.bernaferrari.calculator.ui.programmer.BitEditor
import com.bernaferrari.calculator.ui.programmer.BitGrid
import com.bernaferrari.calculator.platform.AndroidPlatform
import com.bernaferrari.calculator.ui.stats.StatisticsScreen
import com.bernaferrari.calculator.ui.stats.StatisticsViewModel
import com.bernaferrari.calculator.ui.stats.StatTile
import com.bernaferrari.calculator.resources.Res
import com.bernaferrari.calculator.resources.stats_sum
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.click
import com.bernaferrari.calculator.ui.calculator.CalculatorDisplay
import com.bernaferrari.calculator.domain.input.NumericDisplay
import com.bernaferrari.calculator.domain.input.ResultDisplay
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.ui.calculator.RadicalSpan
import com.bernaferrari.calculator.ui.calculator.radicalSegments
import com.bernaferrari.calculator.ui.calculator.withRadicals
import androidx.lifecycle.SavedStateHandle
import com.bernaferrari.calculator.data.GraphDocument
import com.bernaferrari.calculator.data.GraphStore
import com.bernaferrari.calculator.data.MemoryStringStore
import com.bernaferrari.calculator.data.StoredHistoryRepository
import com.bernaferrari.calculator.data.StoredPreferencesRepository
import com.bernaferrari.calculator.domain.input.Key
import androidx.compose.runtime.collectAsState
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.CalculatorScreen
import com.bernaferrari.calculator.ui.calculator.CalculatorViewModel
import com.bernaferrari.calculator.ui.calculator.Hint
import com.bernaferrari.calculator.ui.calculator.KeyCell
import com.bernaferrari.calculator.ui.calculator.rememberHaptics
import com.bernaferrari.calculator.ui.graph.FunctionList
import com.bernaferrari.calculator.ui.graph.GraphViewModel
import com.bernaferrari.calculator.ui.graph.ParameterSliders
import com.bernaferrari.calculator.ui.graph.curveColors
import com.bernaferrari.calculator.ui.theme.CalculatorTheme
import com.bernaferrari.calculator.ui.calculator.LocalReduceMotion
import com.bernaferrari.calculator.ui.calculator.wordAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ComposeSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Before fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }


    @Test fun nestedRadicalBarsStaggerAndEndAtTheirOwnClosingParens() {
        val text = "√(1+√(9))+5"
        var layout: androidx.compose.ui.text.TextLayoutResult? = null
        compose.setContent {
            CalculatorTheme {
                androidx.compose.material3.Text(text, fontSize = 32.sp, lineHeight = 52.sp, onTextLayout = { layout = it })
            }
        }
        compose.waitForIdle()
        val shape = checkNotNull(layout)
        val em = with(shape.layoutInput.density) { 32.sp.toPx() }
        val formatter = DisplayFormatter()
        val spans = formatter.format(text, 0, null).withRadicals(text, 0, emptyList()).roots
        val inner = shape.radicalSegments(spans[0], em, 1f).single()
        val outer = shape.radicalSegments(spans[1], em, 1f).single()
        assertTrue(outer.top < inner.top)
        assertEquals(shape.getBoundingBox(8).right, outer.right)
        assertEquals(shape.getBoundingBox(7).right, inner.right)
    }

    @Test fun radicalBarContinuesOnEachLaidOutLine() {
        val text = "√(123 +\n456 + 789 + 0)"
        var layout: androidx.compose.ui.text.TextLayoutResult? = null
        compose.setContent {
            CalculatorTheme {
                androidx.compose.material3.Text(text, fontSize = 32.sp, lineHeight = 48.sp,
                    onTextLayout = { layout = it })
            }
        }
        compose.waitForIdle()
        val shape = checkNotNull(layout)
        val em = with(shape.layoutInput.density) { 32.sp.toPx() }
        val span = RadicalSpan(0, text.length, 0, false)
        val segments = shape.radicalSegments(span, em, 1f)
        assertTrue(segments.size > 1)
        assertTrue(segments.first().hook != null)
        assertTrue(segments.drop(1).all { it.hook == null && it.right > it.left })
    }

    @Test fun wordAtSelectsWholeGroupedNumber() {
        var layout: androidx.compose.ui.text.TextLayoutResult? = null
        compose.setContent {
            CalculatorTheme {
                androidx.compose.material3.Text("1,234,567", onTextLayout = { layout = it })
            }
        }
        compose.waitForIdle()
        val l = layout!!
        // A tap on any digit selects every group, commas included — not just one chunk.
        for (index in listOf(0, 3, 5, 8)) {
            val box = l.getBoundingBox(index)
            val range = l.wordAt(box.center)
            assertEquals(androidx.compose.ui.text.TextRange(0, 9), range, "tap at $index")
        }
    }

    @Test fun wordAtSelectsThinSpaceAndZeroWidthGroups() {
        var layout: androidx.compose.ui.text.TextLayoutResult? = null
        val text = "1\u2009234\u2009567"
        compose.setContent {
            CalculatorTheme {
                androidx.compose.material3.Text(text, onTextLayout = { layout = it })
            }
        }
        compose.waitForIdle()
        val l = layout!!
        val box = l.getBoundingBox(4)
        val range = l.wordAt(box.center)
        assertEquals(androidx.compose.ui.text.TextRange(0, text.length), range)
    }

    @Test fun keyCellFlickGestures() {
        var clicks = 0
        var ups = 0
        var downs = 0
        compose.setContent {
            CalculatorTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    val haptics = rememberHaptics(enabled = { false })
                    KeyCell(
                        container = MaterialTheme.colorScheme.surfaceContainer,
                        content = MaterialTheme.colorScheme.onSurface,
                        description = "test key",
                        haptics = haptics,
                        onClick = { clicks++ },
                        up = Hint("sin") { ups++ },
                        down = Hint("cos") { downs++ },
                        modifier = Modifier.size(96.dp).testTag("key"),
                    ) {
                        androidx.compose.material3.Text("1")
                    }
                }
            }
        }
        compose.onNodeWithTag("key").performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)

        compose.onNodeWithTag("key").performTouchInput { swipeUp(durationMillis = 200) }
        compose.waitForIdle()
        assertEquals(1, ups)
        assertEquals(1, clicks)

        compose.onNodeWithTag("key").performTouchInput { swipeDown(durationMillis = 200) }
        compose.waitForIdle()
        assertEquals(1, downs)
        assertEquals(1, clicks)
    }

    @Test fun flickKeepsBothFunctionsVisibleAndCommitsOnlyTheSelectedDirection() {
        var chosen = ""
        compose.setContent {
            CalculatorTheme {
                KeyCell(
                    container = MaterialTheme.colorScheme.surfaceContainer,
                    content = MaterialTheme.colorScheme.onSurface,
                    description = "8",
                    haptics = rememberHaptics(enabled = { false }),
                    onClick = { chosen = "8" },
                    up = Hint("cos") { chosen = "cos" },
                    down = Hint("cos⁻¹") { chosen = "cos⁻¹" },
                    modifier = Modifier.size(96.dp).testTag("eight"),
                ) { androidx.compose.material3.Text("8") }
            }
        }
        val key = compose.onNodeWithTag("eight")
        key.performTouchInput { down(center); moveTo(topCenter) }
        compose.onNodeWithText("cos").assertExists()
        compose.onNodeWithText("cos⁻¹").assertExists()
        key.performTouchInput { up() }
        compose.runOnIdle { assertEquals("cos", chosen) }

        key.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("cos").assertExists()
        compose.onNodeWithText("cos⁻¹").assertExists()
        key.performTouchInput { moveTo(topCenter) }
        compose.onNodeWithText("cos").assertExists()
        compose.onNodeWithText("cos⁻¹").assertExists()
        key.performTouchInput { moveTo(bottomCenter) }
        compose.onNodeWithText("cos").assertExists()
        compose.onNodeWithText("cos⁻¹").assertExists()
        key.performTouchInput { up() }
        compose.runOnIdle { assertEquals("cos⁻¹", chosen) }
    }

    @Test fun keyCellInertHintDoesNotFire() {
        var ups = 0
        compose.setContent {
            CalculatorTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    val haptics = rememberHaptics(enabled = { false })
                    KeyCell(
                        container = MaterialTheme.colorScheme.surfaceContainer,
                        content = MaterialTheme.colorScheme.onSurface,
                        description = "test key",
                        haptics = haptics,
                        onClick = {},
                        up = Hint("sin", enabled = false) { ups++ },
                        modifier = Modifier.size(96.dp).testTag("key"),
                    ) {
                        androidx.compose.material3.Text("1")
                    }
                }
            }
        }
        compose.onNodeWithTag("key").performTouchInput { swipeUp(durationMillis = 200) }
        compose.waitForIdle()
        assertEquals(0, ups)
    }

    private fun textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = SemanticsActions.GetTextLayoutResult
        compose.onNode(SemanticsMatcher.keyIsDefined(action))
            .performSemanticsAction(action) { assertTrue(it(results)) }
        return results.single()
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun editsAndHistoryRecallUseTheFinalLayoutOnTheFirstFrame() {
        val formatter = DisplayFormatter()
        fun formatted(raw: String) = formatter.format(raw, 0, null, breakable = true).text
        val expression = mutableStateOf(formatted("cos(888888888)"))
        compose.setContent {
            CalculatorTheme {
                Box(Modifier.width(312.dp)) {
                    val text = expression.value
                    ExpressionText(text, text.length, 64.sp, MaterialTheme.colorScheme.onSurface,
                        onTap = {}, selection = null, onSelect = {}, onAnchor = {})
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            for (raw in listOf("cos(8888888888)", "2+3", "123456789×987654321+123456789")) {
                compose.runOnIdle { expression.value = formatted(raw) }
                // Ignore frames still showing the previous expression.
                val first = (1..8).firstNotNullOf {
                    compose.mainClock.advanceTimeByFrame()
                    textLayout().takeIf { it.layoutInput.text.text == expression.value.text }
                }
                compose.mainClock.advanceTimeBy(250)
                val settled = textLayout()
                assertEquals(settled.lineCount, first.lineCount, raw)
                assertEquals(settled.layoutInput.style.fontSize, first.layoutInput.style.fontSize, raw)
                assertEquals(settled.size, first.size, raw)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun fittedValuesUseTheirFinalHeightOnFirstLayout() {
        val heights = mutableListOf<Int>()
        val value = "123456789012345"
        compose.setContent {
            CalculatorTheme {
                FitText(value, TextStyle.Default, 52.sp, 14.sp,
                    Modifier.width(180.dp).onSizeChanged { heights.add(it.height) })
            }
        }
        compose.waitForIdle()
        assertEquals(1, heights.size)
        assertFalse(textLayout().hasVisualOverflow)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun fittedValuesWrapOnlyAtMinimumSize() {
        val value = mutableStateOf("123456789012345")
        compose.setContent {
            CalculatorTheme {
                FitText(value.value, TextStyle.Default, 52.sp, 14.sp, Modifier.width(180.dp), wrapAtMinimum = true)
            }
        }
        val fitted = textLayout()
        assertEquals(1, fitted.lineCount)
        assertFalse(fitted.hasVisualOverflow)
        compose.runOnIdle { value.value = value.value.repeat(3) }
        val wrapped = textLayout()
        assertTrue(wrapped.getLineBottom(0) < fitted.getLineBottom(0))
        assertTrue(wrapped.lineCount > 1)
        assertFalse(wrapped.hasVisualOverflow)
    }

    @Test fun rpnStackChangesKeepTheCurrentValueAnchored() {
        val stack = mutableStateOf(listOf("8"))
        compose.setContent {
            CalculatorTheme {
                Box(Modifier.size(300.dp), contentAlignment = Alignment.BottomEnd) {
                    RpnEntry(CalculatorUiState(rpn = true, stack = stack.value), DisplayFormatter(), 48.sp, {}, {})
                }
            }
        }
        fun currentBottom() = compose.onNodeWithText("8").fetchSemanticsNode().boundsInRoot.bottom
        val initial = currentBottom()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { stack.value = listOf("8", "7", "6") }
            repeat(5) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
            compose.onNodeWithText("7").assertExists()
            assertEquals(initial, currentBottom())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun historyKeepsTheRelationWithAWrappedAnswer() {
        val entry = CalculationHistory(expression = "cos(8888888888)", result = "0.99026806874157", approximate = true)
        val formatter = DisplayFormatter()
        compose.setContent {
            CalculatorTheme {
                Tape(listOf(entry), formatter, rememberLazyListState(), expanded = false, hideNewestResult = false,
                    onUseResult = {}, onEditExpression = null, onDeleteEntry = {}, onClearAll = {}, onCopy = {},
                    modifier = Modifier.size(300.dp))
            }
        }
        val answer = compose.onNodeWithText("≈", substring = true, useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        answer.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val line = layouts.single()
        assertTrue(line.layoutInput.text.text.endsWith(formatter.number(entry.result)))
        assertEquals(1, line.lineCount)
        assertFalse(line.hasVisualOverflow)
    }

    @Test fun holdingPreviewCopiesWithoutEvaluatingAndTapStillEvaluates() {
        val store = MemoryStringStore()
        val dispatcher = UnconfinedTestDispatcher()
        val vm = CalculatorViewModel(StoredHistoryRepository(store, dispatcher), StoredPreferencesRepository(store, dispatcher),
            SavedStateHandle(), dispatcher, CoroutineScope(dispatcher))
        val clipboard = org.robolectric.RuntimeEnvironment.getApplication()
            .getSystemService(android.content.ClipboardManager::class.java)
        compose.setContent {
            CalculatorTheme { CalculatorScreen("", {}, {}, viewModel = vm) }
        }
        compose.runOnIdle { vm.onInsertText("1+1") }
        val preview = compose.onNodeWithText("= 2")
        preview.performTouchInput { longClick() }
        compose.runOnIdle {
            assertEquals("2", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertEquals("1+1", vm.state.value.text)
            assertFalse(vm.state.value.resultShown)
            assertTrue(vm.state.value.history.isEmpty())
        }
        preview.performTouchInput { click() }
        compose.runOnIdle { assertTrue(vm.state.value.resultShown) }
        clipboard.clearPrimaryClip()
        compose.onNodeWithText("= 2").performTouchInput { longClick() }
        compose.runOnIdle {
            assertEquals("2", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertTrue(vm.state.value.resultShown)
        }
    }

    @Test fun holdingAnswersCopiesOnlyTheDisplayedValue() {
        val copied = mutableListOf<String>()
        val state = mutableStateOf(CalculatorUiState(text = "1÷3", preview = "0.333", previewApproximate = true))
        val formatter = DisplayFormatter()
        compose.setContent {
            CalculatorTheme {
                CalculatorDisplay(
                    state.value, formatter, rememberHaptics({ false }), kotlinx.coroutines.flow.emptyFlow(),
                    onCursorMoved = {}, onReplace = { _, _, _ -> }, onSelect = {}, onToggleAngle = {},
                    onCopy = { copied.add(it) }, onUseResult = {}, onEditExpression = null, onDeleteEntry = {},
                    onClearHistory = {}, modifier = Modifier.size(300.dp),
                )
            }
        }
        compose.onNodeWithText("≈ " + formatter.number("0.333")).performTouchInput { longClick() }
        val decimal = NumericDisplay("0.333", approximate = true)
        val extended = NumericDisplay("0." + "3".repeat(40), approximate = true)
        compose.runOnIdle {
            state.value = CalculatorUiState(text = decimal.text, resultShown = true,
                resultDisplay = ResultDisplay(decimal, "1⁄3", false), extendedDisplay = extended)
        }
        compose.onNodeWithText("≈ " + formatter.number(extended.text)).performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Show exact form").performClick()
        compose.onNodeWithText("= 1⁄3").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(listOf(decimal.text, extended.text, "1/3"), copied) }
    }

    @Test fun holdingRpnRowsCopiesTheirOwnValues() {
        val copied = mutableListOf<String>()
        compose.setContent {
            CalculatorTheme {
                RpnEntry(CalculatorUiState(rpn = true, stack = listOf("8", "7", "6")),
                    DisplayFormatter(), 48.sp, onRecallMemory = {}, onCopy = { copied.add(it) })
            }
        }
        for (number in listOf("7", "6", "8")) {
            compose.onNodeWithText(number).performTouchInput { longClick() }
        }
        compose.runOnIdle { assertEquals(listOf("7", "6", "8"), copied) }
    }

    @Test fun equalsReplacesThePreviewWithoutOverlappingEntries() {
        val store = MemoryStringStore()
        val dispatcher = UnconfinedTestDispatcher()
        val prefs = StoredPreferencesRepository(store, dispatcher)
        kotlinx.coroutines.runBlocking { prefs.updateShowHistory(false) }
        val vm = CalculatorViewModel(StoredHistoryRepository(store, dispatcher), prefs,
            SavedStateHandle(), dispatcher, CoroutineScope(dispatcher))
        compose.setContent {
            CalculatorTheme { CalculatorScreen("", {}, {}, viewModel = vm) }
        }
        compose.runOnIdle { vm.onInsertText("40+2") }
        compose.onNodeWithText("= 42").assertExists()

        // Inspect the transition itself, before an outgoing entry could finish fading away.
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { vm.onKey(Key.EQUALS) }
            compose.mainClock.advanceTimeBy(48)
            compose.onAllNodesWithText("= 42", useUnmergedTree = true).assertCountEquals(1)
            compose.onNodeWithText("40+2", useUnmergedTree = true).assertDoesNotExist()
            compose.runOnIdle { vm.onKey(Key.EQUALS) }
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithText("= 42", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithText("= 44").assertExists()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun tappingHistoryRestoresTheExpressionWithALivePreviewAndUndo() {
        val store = MemoryStringStore()
        val dispatcher = UnconfinedTestDispatcher()
        val vm = CalculatorViewModel(StoredHistoryRepository(store, dispatcher), StoredPreferencesRepository(store, dispatcher),
            SavedStateHandle(), dispatcher, CoroutineScope(dispatcher))
        compose.setContent {
            CalculatorTheme { CalculatorScreen("", {}, {}, viewModel = vm) }
        }
        compose.runOnIdle { vm.onInsertText("2+3"); vm.onKey(Key.EQUALS) }
        compose.runOnIdle { vm.loadExpression("7×4") }
        compose.onNodeWithText("2+3").performClick()
        compose.runOnIdle {
            assertEquals("2+3", vm.state.value.text)
            assertEquals("5", vm.state.value.preview)
            assertFalse(vm.state.value.resultShown)
            assertEquals(1, vm.state.value.history.size)
            vm.onKey(Key.UNDO)
        }
        compose.runOnIdle { assertEquals("7×4", vm.state.value.text) }
    }

    @Test fun historySwipesReuseOnceThenResetAndDeleteOnlyToTheLeft() {
        val entry = CalculationHistory(expression = "2+3", result = "5")
        val actions = mutableListOf<String>()
        val rpn = mutableStateOf(false)
        val formatter = DisplayFormatter()
        compose.setContent {
            CalculatorTheme {
                Tape(listOf(entry), formatter, rememberLazyListState(), expanded = false, hideNewestResult = false,
                    onUseResult = { actions.add(it.result) },
                    onEditExpression = if (rpn.value) null else { item -> actions.add(item.expression) },
                    onDeleteEntry = { actions.add("delete") }, onClearAll = {}, onCopy = {},
                    modifier = Modifier.size(300.dp))
            }
        }
        val row = compose.onNodeWithText("2+3")
        row.performTouchInput { swipeRight() }
        compose.waitForIdle()
        row.performTouchInput { swipeRight() }
        compose.waitForIdle()
        row.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("5", "5", "2+3"), actions)
            rpn.value = true
        }
        row.performTouchInput { click() }
        row.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(listOf("5", "5", "2+3", "5", "delete"), actions) }
    }

    @Test fun historyDeleteAndUndoRestoresEntry() {
        val store = MemoryStringStore()
        val prefs = StoredPreferencesRepository(store, UnconfinedTestDispatcher())
        val historyRepository = StoredHistoryRepository(store, UnconfinedTestDispatcher())
        val vm = CalculatorViewModel(historyRepository, prefs, SavedStateHandle(), UnconfinedTestDispatcher(), CoroutineScope(UnconfinedTestDispatcher()))
        compose.setContent {
            CalculatorTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    CalculatorScreen("", {}, {}, viewModel = vm)
                }
            }
        }
        vm.onInsertText("1+2")
        vm.onKey(Key.EQUALS)
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { vm.state.value.resultShown }
        assertEquals("3", vm.state.value.text)
        compose.runOnIdle {
            assertEquals(1, vm.state.value.history.size)
        }
        compose.onNodeWithText("1+2").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0, vm.state.value.history.size)
        }
        // The undo snackbar offers to bring the entry back.
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(1, vm.state.value.history.size)
        }
        compose.onNodeWithText("1+2").performTouchInput { click() }
        compose.runOnIdle { assertEquals("1+2", vm.state.value.text) }
    }

    @Test fun focusedFlickKeySupportsKeyboardAndAccessibilityActions() {
        var taps = 0
        var flicks = 0
        compose.setContent {
            CalculatorTheme {
                KeyCell(
                    MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface,
                    "2", rememberHaptics(enabled = { false }), onClick = { taps++ },
                    modifier = Modifier.size(64.dp),
                    down = Hint("√", "Square root") { flicks++ },
                ) { androidx.compose.material3.Text("2") }
            }
        }
        val key = compose.onNodeWithContentDescription("2")
        key.performSemanticsAction(SemanticsActions.RequestFocus)
        key.performKeyInput {
            pressKey(HardwareKey.Enter)
            keyDown(HardwareKey.ShiftLeft)
            pressKey(HardwareKey.DirectionDown)
            keyUp(HardwareKey.ShiftLeft)
        }
        val actions = key.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        compose.runOnIdle {
            assertEquals(1, taps)
            assertEquals(1, flicks)
            assertTrue(actions.single { it.label == "Square root" }.action())
            assertEquals(2, flicks)
        }
    }

    @Test fun compactGraphKeypadKeepsEveryKeyWithRoomToTap() {
        var key: Key? = null
        compose.setContent {
            CalculatorTheme {
                MainKeypad('.', rememberHaptics(enabled = { false }), false, { key = it }, {}, {},
                    modifier = Modifier.size(256.dp, 228.dp), variable = true, compactGraphRows = true)
            }
        }
        compose.onNodeWithContentDescription("2")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(Key.D2, key) }
        compose.onNodeWithContentDescription("x").assertExists()
    }

    @Test fun pinnedToolIsOnTheToolbar() {
        var opened = false
        compose.setContent {
            CalculatorTheme {
                ToolActions(
                    tint = MaterialTheme.colorScheme.onSurface,
                    onOpenGraph = {}, onOpenConverter = {}, onOpenLibrary = {}, onOpenStatistics = {},
                    onOpenHistory = {}, onOpenSettings = {}, onOpenProgrammer = { opened = true },
                    pinnedTool = PinnedTool.PROGRAMMER,
                )
            }
        }
        compose.onNodeWithContentDescription("Programmer").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test fun largeFontHidesCrowdedLabelsAndKeepsFlicks() {
        var function: Key? = null
        compose.setContent {
            CalculatorTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    MainKeypad('.', rememberHaptics(enabled = { false }), false, {}, { function = it }, {},
                        modifier = Modifier.size(360.dp, 435.dp), hints = FlickHints.LABELS)
                }
            }
        }
        compose.onNodeWithText("sin", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("7").performTouchInput { swipeUp(durationMillis = 100) }
        compose.runOnIdle { assertEquals(Key.SIN, function) }
    }

    @Test fun statisticsAddOnlyAcceptsAnEntryOnce() {
        AndroidPlatform.init(org.robolectric.RuntimeEnvironment.getApplication())
        val dispatcher = UnconfinedTestDispatcher()
        val prefs = StoredPreferencesRepository(MemoryStringStore(), dispatcher)
        val vm = StatisticsViewModel(prefs, CoroutineScope(dispatcher))
        compose.setContent {
            CalculatorTheme { StatisticsScreen(onNavigateBack = {}, onUse = {}, viewModel = vm) }
        }
        val add = compose.onNodeWithContentDescription("Add")
        add.assertIsNotEnabled().assertHasNoClickAction()
        compose.onNodeWithContentDescription("3").performClick()
        add.assertIsEnabled().performClick()
        add.assertIsNotEnabled().assertHasNoClickAction()
        compose.runOnIdle { assertEquals(listOf("3"), vm.state.value.values) }
    }

    @Test fun statisticsTileTransfersAllDigits() {
        var inserted = ""
        compose.setContent {
            CalculatorTheme {
                Row {
                    StatTile(Res.string.stats_sum, Decimal("12345678901"), DisplayFormatter(), false) { inserted = it }
                }
            }
        }
        compose.onNodeWithText(DisplayFormatter().number("12345678901")).assertExists()
        compose.onNodeWithText("Sum").performClick()
        compose.runOnIdle { assertEquals("12345678901", inserted) }
    }

    @Test fun expandedBitEditorFlipsTheSelectedBit() {
        var flipped = -1
        compose.setContent {
            CalculatorTheme {
                val editing = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                if (editing.value) BitEditor(0L, WordSize.BYTE, "DEC  0", { editing.value = false }) { flipped = it }
                else BitGrid(0L, WordSize.BYTE) { editing.value = true }
            }
        }
        compose.onNodeWithText("Edit bits").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Bit 7: 0")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(7, flipped) }
    }

    @Test fun graphFunctionRowsAndParameterSliders() {
        val store = object : GraphStore {
            override fun load(): GraphDocument? = null
            override fun save(document: GraphDocument) {}
        }
        val vm = GraphViewModel(store, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        lateinit var colors: List<androidx.compose.ui.graphics.Color>
        compose.setContent {
            CalculatorTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    colors = curveColors()
                    val state = vm.state.collectAsState().value
                    androidx.compose.foundation.layout.Column {
                        FunctionList(
                            state = state,
                            colors = colors,
                            formatter = DisplayFormatter(),
                            onActivate = vm::onActivate,
                            onCursor = { index, position -> vm.onActivate(index); vm.onCursorMoved(position) },
                            onRemove = vm::onRemove,
                        )
                        ParameterSliders(
                            state = state,
                            formatter = DisplayFormatter(),
                            onInsert = vm::onInsertParameter,
                            onChange = vm::onParameter,
                            onTick = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        // A fresh graph opens with sin(x).
        compose.onNodeWithText("sin(x)", substring = true).assertExists()

        vm.onAdd()
        vm.onExample("a×x")
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue('a' in vm.state.value.used)
        }
        // The 'a' parameter slider renders.
        compose.onNodeWithText("a").assertExists()

        vm.onActivate(0)
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0, vm.state.value.active)
            assertFalse(vm.state.value.curves.isEmpty())
        }
    }
}
