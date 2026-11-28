package com.bernaferrari.calculator.ui.calculator

import org.jetbrains.compose.resources.getString
import androidx.compose.foundation.layout.statusBars
import com.bernaferrari.calculator.platform.rememberTextSharer
import com.bernaferrari.calculator.ui.library.LibraryTab
import com.bernaferrari.calculator.ui.library.LibrarySheet
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import com.bernaferrari.calculator.domain.model.FlickHints
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.outlined.ShowChart
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.animateFloatAsState
import com.bernaferrari.calculator.ui.containerTransform
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key as HardwareKey
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import com.bernaferrari.calculator.platform.getPlainText
import com.bernaferrari.calculator.platform.setPlainText
import com.bernaferrari.calculator.platform.systemConfirmsCopy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.input.Key
import com.bernaferrari.calculator.domain.input.Span
import com.bernaferrari.calculator.domain.model.AngleUnit

@Composable
fun CalculatorScreen(
    initialExpression: String,
    onOpenSettings: () -> Unit,
    onOpenConverter: (seed: String?) -> Unit,
    onOpenGraph: () -> Unit = {},
    onOpenProgrammer: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    pendingInsert: String? = null,
    onInsertConsumed: () -> Unit = {},
    viewModel: CalculatorViewModel = viewModel { CalculatorViewModel(savedState = createSavedStateHandle()) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialExpression) { viewModel.loadExpression(initialExpression) }
    LaunchedEffect(pendingInsert) {
        if (pendingInsert != null) {
            viewModel.insertNumber(pendingInsert)
            onInsertConsumed()
        }
    }
    // The number on screen goes along to the converter, so "how many miles is this?" is one tap.
    val currentNumber = (if (state.rpn) state.stack.firstOrNull().orEmpty() else if (state.resultShown) state.text else state.preview ?: state.text)
        .takeIf { it.isNotEmpty() && Calculator.isPlainNumber(it) }

    val formatLocale = state.decimalSeparator.separators()
    val formatter = remember(formatLocale) { DisplayFormatter(formatLocale) }
    val haptics = rememberHaptics(enabled = { state.haptics }, sounds = { state.sounds })
    val clipboard = LocalClipboard.current
    val copied = stringResource(Res.string.copied)
    val scope = rememberCoroutineScope()

    var layer by rememberSaveable { mutableStateOf(FunctionLayer.Off) }
    // Labels hide the 123|ƒ switch, so the keys mustn't be left on the function layer without it.
    LaunchedEffect(state.flickHints) { if (state.flickHints == FlickHints.LABELS) layer = FunctionLayer.Off }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var library by rememberSaveable { mutableStateOf<LibraryTab?>(null) }
    // Back closes history mode before leaving the app.
    @OptIn(ExperimentalComposeUiApi::class)
    BackHandler(enabled = historyOpen) { historyOpen = false }

    val snackbar = remember { SnackbarHostState() }
    var gestureHelp by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.swipeHintSeen) {
        if (!state.swipeHintSeen) {
            // Loaded here rather than with stringResource: on the web resources arrive a moment
            // after the first frame, and a snackbar made then would keep empty text (a blank bar).
            val gestureHint = getString(Res.string.gesture_help_hint)
            val gestureTitle = getString(Res.string.gesture_help_title)
            val result = snackbar.showSnackbar(gestureHint, actionLabel = gestureTitle, withDismissAction = true, duration = SnackbarDuration.Long)
            gestureHelp = result == SnackbarResult.ActionPerformed
            viewModel.onSwipeHintSeen()
        }
    }
    val copy: (String) -> Unit = { raw ->
        val text = if (Calculator.isPlainNumber(raw)) raw.replace('.', formatter.decimal).replace('−', '-') else raw
        scope.launch {
            clipboard.setPlainText(text)
            if (!systemConfirmsCopy) { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(copied) }
        }
    }

    val keyFocus = remember { FocusRequester() }
    LaunchedEffect(library, gestureHelp) {
        if (library == null && !gestureHelp) keyFocus.requestFocus()
    }
    val keyboard = Modifier.focusRequester(keyFocus).onKeyEvent { event ->
        if (library != null || gestureHelp || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        keyboardShortcut(event.key, event.isCtrlPressed || event.isMetaPressed, event.isShiftPressed, event.isAltPressed)?.let { shortcut ->
            val selection = state.selection?.takeIf { !it.isEmpty }
            val whole = if (state.rpn) state.stack.firstOrNull().orEmpty() else state.text
            when (shortcut) {
                KeyboardShortcut.COPY -> {
                    val text = if (selection != null) {
                        state.text.substring(selection.start.coerceIn(0, state.text.length), selection.end.coerceIn(0, state.text.length))
                    } else whole
                    if (text.isNotEmpty()) copy(text)
                }
                KeyboardShortcut.CUT -> {
                    if (!state.rpn && state.text.isNotEmpty()) {
                        val span = selection ?: Span(0, state.text.length)
                        val start = span.start.coerceIn(0, state.text.length)
                        val end = span.end.coerceIn(0, state.text.length)
                        copy(state.text.substring(start, end))
                        viewModel.onReplace(start, end, "")
                    }
                }
                KeyboardShortcut.PASTE -> scope.launch {
                    val pasted = pastable(clipboard.getPlainText().orEmpty(), formatter.decimal)
                    if (pasted.isEmpty()) return@launch
                    val live = viewModel.state.value
                    if (live.rpn) {
                        viewModel.insertNumber(pasted)
                    } else {
                        val span = live.selection?.takeIf { !it.isEmpty } ?: Span(live.cursor, live.cursor)
                        viewModel.onReplace(span.start, span.end, pasted)
                    }
                }
                KeyboardShortcut.UNDO -> if (!state.rpn) { haptics.tap(); viewModel.onKey(Key.UNDO) }
                KeyboardShortcut.REDO -> if (!state.rpn) { haptics.tap(); viewModel.onKey(Key.REDO) }
                KeyboardShortcut.SELECT_ALL -> if (!state.rpn && state.text.isNotEmpty()) viewModel.onSelect(Span(0, state.text.length))
            }
            return@onKeyEvent true
        }
        if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return@onKeyEvent false
        if (!state.rpn && !event.isShiftPressed) {
            when (event.key) {
                HardwareKey.DirectionLeft -> return@onKeyEvent viewModel.onCursorStep(-1)
                HardwareKey.DirectionRight -> return@onKeyEvent viewModel.onCursorStep(1)
            }
        }
        val key = calculatorKey(event) ?: return@onKeyEvent false
        haptics.tap()
        viewModel.onKey(key)
        true
    }.focusable()

    if (gestureHelp) GestureHelpDialog { gestureHelp = false }
    LaunchedEffect(Unit) {
        viewModel.removed.collect { entries ->
            snackbar.currentSnackbarData?.dismiss()
            // Read now, not captured at the first frame (on the web that could still be empty).
            val message = getString(if (entries.size == 1) Res.string.history_deleted else Res.string.history_cleared)
            val result = snackbar.showSnackbar(message, actionLabel = getString(Res.string.undo), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.onRestore(entries)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refinementFailed.collect {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(getString(Res.string.error_precision_limit), duration = SnackbarDuration.Short)
        }
    }

    val shareText = rememberTextSharer()
    // The whole history as plain text, oldest first, notes above their calculations.
    val shareHistory: () -> Unit = {
        scope.launch {
            val history = viewModel.historyForExport()
            shareText(history.reversed().joinToString("\n\n") { entry ->
                listOfNotNull(entry.note, formatter.format(entry.expression, 0, null).text.text + (if (entry.approximate) " ≈ " else " = ") + formatter.number(entry.result)).joinToString("\n")
            })
        }
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    library?.let { tab ->
        LibrarySheet(
            initialTab = tab,
            memories = state.memories,
            functions = state.functions,
            formatter = formatter,
            haptics = haptics,
            onInsert = viewModel::onInsertText,
            onRecallMemory = viewModel::onRecallMemory,
            onStoreMemory = viewModel::onStoreMemory,
            canStore = state.canStore,
            onDeleteMemory = viewModel::onDeleteMemory,
            onRenameMemory = viewModel::onRenameMemory,
            onSaveFunction = viewModel::onSaveFunction,
            onDeleteFunction = viewModel::onDeleteFunction,
            onDismiss = { library = null },
            hints = state.flickHints,
        )
    }

    CompositionLocalProvider(LocalReduceMotion provides state.reduceMotion) {
    val currentHistoryOpen by rememberUpdatedState(historyOpen)
    var splitWindow by remember { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .then(keyboard)
            .twoFingerHistory({ currentHistoryOpen }) { open -> if (!splitWindow) { haptics.tap(); historyOpen = open } },
    ) {
        val landscape = maxWidth > maxHeight && maxHeight < 600.dp
        val split = !landscape && maxWidth >= 600.dp && maxHeight >= 480.dp
        SideEffect { splitWindow = split }
        val paneWidth = min(max(maxWidth * 0.45f, 360.dp), 480.dp)
        // History has its own pane in a split window; the keypad never slides away there.
        LaunchedEffect(split) { if (split) historyOpen = false }
        if (landscape) {
            Row(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)),
            ) {
                Box(Modifier.weight(0.42f).fillMaxHeight().padding(bottom = bottomInset)) {
                    CalculatorDisplayPane(
                        state = state,
                        formatter = formatter,
                        haptics = haptics,
                        viewModel = viewModel,
                        copy = copy,
                        shareHistory = shareHistory,
                        historyOpen = historyOpen,
                        compact = true,
                        tape = true,
                        topInset = 0.dp,
                        onCloseHistory = { historyOpen = false },
                        onOpenMemory = { library = LibraryTab.MEMORY },
                        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 44.dp),
                    )
                    // Landscape has no tool row; its non-key controls sit quietly at the top.
                    Row(Modifier.statusBarsPadding().fillMaxWidth().padding(4.dp)) {
                        IconButton(onClick = { haptics.tap(); historyOpen = !historyOpen }) {
                            Icon(
                                if (historyOpen) Icons.Rounded.ExpandLess else Icons.Outlined.History,
                                contentDescription = stringResource(if (historyOpen) Res.string.show_keypad else Res.string.show_history),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        ToolActions(
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onOpenGraph = onOpenGraph,
                            onOpenConverter = { onOpenConverter(currentNumber) },
                            onOpenProgrammer = onOpenProgrammer,
                            onOpenLibrary = { library = LibraryTab.CONSTANTS },
                            onOpenStatistics = onOpenStatistics,
                            // History has its own button in this row.
                            onOpenHistory = null,
                            onOpenSettings = onOpenSettings,
                        )
                    }
                }
                Column(Modifier.weight(0.3f).fillMaxHeight()) {
                    Spacer(Modifier.fillMaxWidth().statusBarsPadding())
                    ScientificGrid(
                        inverse = state.inverse,
                        angleUnit = state.angleUnit,
                        haptics = haptics,
                        onKey = viewModel::onKey,
                        onToggleAngle = viewModel::onToggleAngleUnit,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = bottomInset),
                    )
                }
                MainKeypad(
                    decimal = formatter.decimal,
                    haptics = haptics,
                    functionLayer = false,
                    onKey = viewModel::onKey,
                    onFunctionKey = viewModel::onSwipeKey,
                    onClearAll = { viewModel.onKey(Key.CLEAR) },
                    hints = FlickHints.NONE,
                    inert = state.inert,
                    rpn = state.rpn,
                    onMemory = if (state.memoryKeys) viewModel::onMemory else null,
                    memoryFull = state.memory != null,
                canStore = state.canStore,
                    flicks = state.flicks,
                    onInsertText = viewModel::onInsertText,
                    bottomInset = bottomInset,
                    modifier = Modifier.weight(0.4f).fillMaxHeight().statusBarsPadding(),
                )
            }
        } else if (split) {
            // A wide window (tablet, unfolded foldable, desktop): history stays open on the left
            // and the calculator sits on the right at a phone's comfortable width.
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Bottom)),
                ) {
                    CalculatorHistoryPane(
                        state = state,
                        formatter = formatter,
                        haptics = haptics,
                        viewModel = viewModel,
                        copy = copy,
                        shareHistory = shareHistory,
                        modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    )
                }
                // A hairline between the panes; the history rows share the page's own color.
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                BoxWithConstraints(
                    Modifier
                        .width(paneWidth)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End)),
                ) {
                CalculatorPhonePane(
                                split = true,
                                maxHeight = maxHeight,
                                bottomInset = bottomInset,
                                state = state,
                                formatter = formatter,
                                haptics = haptics,
                                viewModel = viewModel,
                                copy = copy,
                                shareHistory = shareHistory,
                                snackbar = snackbar,
                                historyOpen = historyOpen,
                                onHistoryOpen = { historyOpen = it },
                                layer = layer,
                                onLayer = { layer = it },
                                currentNumber = currentNumber,
                                onOpenConverter = onOpenConverter,
                                onOpenGraph = onOpenGraph,
                                onOpenProgrammer = onOpenProgrammer,
                                onOpenStatistics = onOpenStatistics,
                                onOpenLibrary = { library = LibraryTab.CONSTANTS },
                                onOpenSettings = onOpenSettings,
                                onOpenMemory = { library = LibraryTab.MEMORY },
                            )
            }
            }
        } else {
            CalculatorPhonePane(
                            split = false,
                            maxHeight = maxHeight,
                            bottomInset = bottomInset,
                            state = state,
                            formatter = formatter,
                            haptics = haptics,
                            viewModel = viewModel,
                            copy = copy,
                            shareHistory = shareHistory,
                            snackbar = snackbar,
                            historyOpen = historyOpen,
                            onHistoryOpen = { historyOpen = it },
                            layer = layer,
                            onLayer = { layer = it },
                            currentNumber = currentNumber,
                            onOpenConverter = onOpenConverter,
                            onOpenGraph = onOpenGraph,
                            onOpenProgrammer = onOpenProgrammer,
                            onOpenStatistics = onOpenStatistics,
                            onOpenLibrary = { library = LibraryTab.CONSTANTS },
                            onOpenSettings = onOpenSettings,
                            onOpenMemory = { library = LibraryTab.MEMORY },
                        )

        }
    }
    }
}

// The phone layout: display over tool row over keypad. In a split window it's the right pane.
@Composable
private fun CalculatorPhonePane(
    split: Boolean,
    maxHeight: Dp,
    bottomInset: Dp,
    state: CalculatorUiState,
    formatter: DisplayFormatter,
    haptics: Haptics,
    viewModel: CalculatorViewModel,
    copy: (String) -> Unit,
    shareHistory: () -> Unit,
    snackbar: SnackbarHostState,
    historyOpen: Boolean,
    onHistoryOpen: (Boolean) -> Unit,
    layer: FunctionLayer,
    onLayer: (FunctionLayer) -> Unit,
    currentNumber: String?,
    onOpenConverter: (String?) -> Unit,
    onOpenGraph: () -> Unit,
    onOpenProgrammer: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit,
) {
// Rows grow with the screen but never get cramped or comically tall; dragging the bar
// above the keys scales them within those limits, and the tape takes what's left.
val defaultRow = (maxHeight * 0.47f / 5).coerceIn(60.dp, 92.dp)
val minRow = 56.dp
val maxRow = max(defaultRow, min(maxHeight * 0.66f / 5, 120.dp))
var dragRow by remember { mutableStateOf<Dp?>(null) }
val rowHeight = dragRow ?: (defaultRow * state.keypadScale).coerceIn(minRow, maxRow)
// History mode slides the keypad down and away, whole, and gives the screen to the tape.
val fullKeypad = rowHeight * 5 + bottomInset + if (state.memoryKeys) MemoryRowExtra else 0.dp
val reveal = remember { Animatable(if (historyOpen) 0f else 1f) }
var pulling by remember { mutableStateOf(false) }
// Holding the bar shows the size pill before any drag, so people find it.
var holding by remember { mutableStateOf(false) }
var armed by remember { mutableStateOf(false) }
var pullProgress by remember { mutableFloatStateOf(0f) }
LaunchedEffect(historyOpen) {
    if (!pulling) reveal.animateTo(if (historyOpen) 0f else 1f, if (state.reduceMotion) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow))
}
val shown = reveal.value
val resize = Modifier.keypadResize(
    rowHeight = rowHeight,
    limits = minRow..maxRow,
    fullKeypad = fullKeypad,
    historyOpen = historyOpen,
    reveal = reveal,
    onPulling = { pulling = it },
    onRow = { dragRow = it },
    onTick = haptics::tick,
    defaultRow = defaultRow,
    onDone = { row ->
        val scale = row / defaultRow
        if (scale == state.keypadScale) dragRow = null else viewModel.onKeypadScale(scale)
    },
    onHistory = { open -> if (!split) onHistoryOpen(open) },
    onArmed = { armed = it },
    onProgress = { pullProgress = it },
)
// The saved size has caught up with the finger: hand the height back to it.
LaunchedEffect(state.keypadScale) { dragRow = null }
Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        // Edge to edge: the tape scrolls up behind the status bar, softly faded, so past
        // results stay in view under the clock instead of stopping at a solid band.
        CalculatorDisplayPane(
                    state = state,
                    formatter = formatter,
                    haptics = haptics,
                    viewModel = viewModel,
                    copy = copy,
                    shareHistory = shareHistory,
                    historyOpen = historyOpen,
                    compact = false,
                    tape = !split,
                    topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    onCloseHistory = { onHistoryOpen(false) },
                    onOpenMemory = onOpenMemory,
                    modifier = Modifier.fillMaxSize(),
                )
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
    ToolRow(
        historyOpen = historyOpen,
        layer = layer,
        // With every function named on its key, the ƒ layer has nothing left to reveal.
        showLayerSwitch = state.flickHints != FlickHints.LABELS,
        // Where 123|ƒ would be, Labels mode gets ‹ › while there's an expression to edit.
        cursorArrows = !state.rpn && !state.resultShown && state.text.isNotEmpty(),
        canStepLeft = state.cursor > 0,
        canStepRight = state.cursor < state.text.length,
        onCursorStep = viewModel::onCursorStep,
        onCursorJump = viewModel::onCursorJump,
        haptics = haptics,
        onToggleHistory = { haptics.tap(); onHistoryOpen(!historyOpen) },
        // Beside a history pane there's no history to open.
        showHistoryEntry = !split,
        onLayer = { next -> haptics.tap(); onLayer(next); onHistoryOpen(false) },
        onOpenConverter = { onOpenConverter(currentNumber) },
        onOpenGraph = onOpenGraph,
        onOpenProgrammer = onOpenProgrammer,
        onOpenLibrary = onOpenLibrary,
        onOpenStatistics = onOpenStatistics,
        onOpenSettings = onOpenSettings,
        resize = if (!pulling && !holding) null else {
            val span = (maxRow - minRow).value.coerceAtLeast(1f)
            ResizeFeedback(
                fraction = (rowHeight - minRow).value / span,
                defaultFraction = (defaultRow - minRow).value / span,
                percent = (rowHeight / defaultRow * 100).roundToInt(),
                mode = when {
                    historyOpen -> ResizeFeedback.Mode.ToKeypad
                    // Past the smallest size, the keys start to leave: this pull is about history.
                    shown < 0.99f -> ResizeFeedback.Mode.ToHistory
                    else -> ResizeFeedback.Mode.Resize
                },
                armed = armed,
                progress = pullProgress,
            )
        },
        // Takes over the bottom inset as the keypad leaves, in step with it.
        modifier = resize.revealOnHold(haptics::tick) { holding = it }.padding(bottom = bottomInset * (1f - shown)),
    )
    MainKeypad(
        decimal = formatter.decimal,
        haptics = haptics,
        functionLayer = layer != FunctionLayer.Off,
        onKey = viewModel::onKey,
        onFunctionKey = { key ->
            viewModel.onSwipeKey(key)
            // Like Shift: one function, then back to digits (unless locked).
            if (layer == FunctionLayer.Once) onLayer(FunctionLayer.Off)
        },
        onClearAll = { viewModel.onKey(Key.CLEAR) },
        hints = state.flickHints,
        inert = state.inert,
        rpn = state.rpn,
        onMemory = if (state.memoryKeys) viewModel::onMemory else null,
        memoryFull = state.memory != null,
        canStore = state.canStore,
        flicks = state.flicks,
        onInsertText = { viewModel.onInsertText(it); if (layer == FunctionLayer.Once) onLayer(FunctionLayer.Off) },
        bottomInset = bottomInset,
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            // Laid out at full size, revealed through a shrinking slot: keys never squash.
            .layout { measurable, constraints ->
                val full = fullKeypad.roundToPx()
                val placeable = measurable.measure(constraints.copy(minHeight = full, maxHeight = full))
                layout(placeable.width, (full * shown).roundToInt()) { placeable.place(0, 0) }
            }
            .graphicsLayer { alpha = (shown * 1.6f).coerceIn(0f, 1f) },
    )
}
}

@Composable
private fun CalculatorDisplayPane(
    state: CalculatorUiState,
    formatter: DisplayFormatter,
    haptics: Haptics,
    viewModel: CalculatorViewModel,
    copy: (String) -> Unit,
    shareHistory: () -> Unit,
    historyOpen: Boolean,
    compact: Boolean,
    tape: Boolean,
    topInset: Dp,
    onCloseHistory: () -> Unit,
    onOpenMemory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CalculatorDisplay(
        topInset = topInset,
        // Beside a history pane the tape above the result would only repeat it.
        state = if (tape) state else state.copy(showHistory = false),
        formatter = formatter,
        haptics = haptics,
        events = viewModel.events,
        onCursorMoved = viewModel::onCursorMoved,
        onReplace = viewModel::onReplace,
        onSelect = viewModel::onSelect,
        onToggleAngle = viewModel::onToggleAngleUnit,
        onCopy = copy,
        // Reusing a result means going back to calculating.
        onUseResult = { viewModel.onUseResult(it); onCloseHistory() },
        onEditExpression = { viewModel.onEditExpression(it); onCloseHistory() },
        onDeleteEntry = viewModel::onDeleteEntry,
        onClearHistory = viewModel::onClearHistory,
        onNote = viewModel::onNote,
        onShareHistory = shareHistory,
        historyOpen = historyOpen,
        entryMaxFontSize = if (compact) 48.sp else 64.sp,
        onRecallMemory = { viewModel.onMemory(MemoryOp.RECALL) },
        onOpenMemory = onOpenMemory,
        onEvaluate = { viewModel.onKey(Key.EQUALS) },
        onMoreDigits = viewModel::onMoreDigits,
        modifier = modifier,
    )
}

// The whole history, open for good: the left pane of a split window.
@Composable
private fun CalculatorHistoryPane(
    state: CalculatorUiState,
    formatter: DisplayFormatter,
    haptics: Haptics,
    viewModel: CalculatorViewModel,
    copy: (String) -> Unit,
    shareHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CalculatorDisplay(
        state = state,
        formatter = formatter,
        haptics = haptics,
        events = viewModel.events,
        onCursorMoved = viewModel::onCursorMoved,
        onReplace = viewModel::onReplace,
        onSelect = viewModel::onSelect,
        onToggleAngle = viewModel::onToggleAngleUnit,
        onCopy = copy,
        onUseResult = { viewModel.onUseResult(it) },
        onEditExpression = { viewModel.onEditExpression(it) },
        onDeleteEntry = viewModel::onDeleteEntry,
        onClearHistory = viewModel::onClearHistory,
        onNote = viewModel::onNote,
        onShareHistory = shareHistory,
        historyOpen = true,
        modifier = modifier,
    )
}
