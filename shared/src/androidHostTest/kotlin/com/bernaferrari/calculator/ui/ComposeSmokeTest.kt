package com.bernaferrari.calculator.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposeSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Before fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }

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
        assertEquals("3", vm.state.value.text)
        compose.runOnIdle {
            assertEquals(1, vm.state.value.history.size)
        }
        val entry = vm.state.value.history.first()
        vm.onDeleteEntry(entry)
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
