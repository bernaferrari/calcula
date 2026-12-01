package com.bernaferrari.calculator.ui.graph
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import com.bernaferrari.calculator.ui.calculator.revealOnHold
import androidx.compose.runtime.mutableIntStateOf
import com.bernaferrari.calculator.ui.calculator.ResizePill
import com.bernaferrari.calculator.ui.calculator.ResizeFeedback
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.Dp
import com.bernaferrari.calculator.domain.model.hints
import com.bernaferrari.calculator.ui.calculator.FunctionLayer
import com.bernaferrari.calculator.ui.calculator.LayerSwitch
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.rememberTextMeasurer
import com.bernaferrari.calculator.platform.encodePng
import com.bernaferrari.calculator.platform.rememberImageSharer
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.domain.model.FlickHints
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.MainKeypad
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.calculator.rememberHaptics
import com.bernaferrari.calculator.ui.calculator.separators
import com.bernaferrari.calculator.ui.containerTransform
import com.bernaferrari.calculator.ui.settings.SettingsViewModel
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material.icons.rounded.MoreHoriz
import com.bernaferrari.calculator.ui.library.LibrarySheet
import com.bernaferrari.calculator.ui.library.LibraryTab

/**
 * Graphs, Calcula style: the plot on top with pinch, pan and a hold-to-trace finger, the
 * functions in the middle (tap one to edit it), and the calculator's own keys below, flicks
 * included, with `x` where `%` usually sits (flick it up for `y`) and `=` typing equations.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GraphScreen(
    onNavigateBack: () -> Unit,
    viewModel: GraphViewModel = viewModel { GraphViewModel(AppGraph.graph, AppGraph.preferences) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Each ask to come home (the button, a double-tap); the plot glides there rather than jumping.
    var homeRequests by remember { mutableIntStateOf(0) }
    val settings: SettingsViewModel = viewModel { SettingsViewModel() }
    val prefs by settings.prefs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics(enabled = { prefs.hapticFeedback }, sounds = { prefs.soundEnabled })
    val separators = prefs.decimalSeparator.separators()
    val formatter = remember(separators) { DisplayFormatter(separators) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val colors = curveColors()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    var libraryOpen by rememberSaveable { mutableStateOf(false) }
    val share = rememberImageSharer()
    val exportMeasurer = rememberTextMeasurer()
    val exportFont = GoogleSansFlex
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    // Rendering is quick but PNG encoding is not: it happens off the main thread, like the usage card.
    val shareGraph: () -> Unit = {
        val bitmap = renderGraphImage(state, colors, scheme, exportMeasurer, formatter, exportFont)
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { runCatching { bitmap.encodePng() }.getOrNull() }
            if (bytes != null && bytes.isNotEmpty()) share(bytes, "graph.png")
        }
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showParameterControl by remember { mutableStateOf(false) }
    var layer by rememberSaveable { mutableStateOf(FunctionLayer.Off) }
    // The functions beyond the keys, the constants and your own: the calculator's library, for plotting.
    var moreOpen by rememberSaveable { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.containerTransform("graph", isScreen = true).fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
            // Side by side on phones held sideways, and on any wide window (tablets, unfolded foldables).
            val landscape = maxWidth > maxHeight && (maxHeight < 600.dp || maxWidth >= 840.dp)
            // The calculator's own 123|ƒ switch, so every function is a tap away here too, and the
            // way to add another function, always in reach above the keys.
            // Like the calculator's bar, it's also a handle: drag it to size the keys (portrait only).
            // While dragging, its controls step back for the same pill that shows the size.
            val compact = maxHeight < 680.dp
            val plotWeight = if (compact) 0.52f else 0.55f
            val compactKeypad = compact && (if (landscape) maxWidth * (1f - plotWeight) else maxWidth) >= 256.dp
            val onShowParameters: (() -> Unit)? = if (editing && compact && state.used.isNotEmpty()) {
                { editing = false; showParameterControl = true }
            } else null
            BackHandler(enabled = editing && !moreOpen && !libraryOpen) { editing = false }
            if (landscape) {
                val controlsMaxHeight = (maxHeight * 0.18f).coerceAtLeast(60.dp)
                val toolbar: @Composable () -> Unit = {
                    GraphKeypadBar(
                        Modifier, null, layer, onLayer = { layer = it }, haptics, prefs.reduceMotion, state.canAdd,
                        onMore = { moreOpen = true },
                        onAdd = { viewModel.onAdd(); editing = true },
                        editing = editing,
                        onToggleKeypad = { editing = !editing },
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(plotWeight).fillMaxHeight()) {
                        GraphHeader(haptics, onNavigateBack, onLibrary = { libraryOpen = true }, onShare = shareGraph, onHome = { homeRequests++ },
                            onShowParameters = onShowParameters)
                        GraphPlotPane(state, colors, formatter, viewModel, haptics, homeRequests, onHome = { homeRequests++ },
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = if (compact) 8.dp else 12.dp + bottomInset))
                        if (compact) {
                            toolbar()
                            Spacer(Modifier.height(bottomInset))
                        }
                    }
                    Column(Modifier.weight(1f - plotWeight).fillMaxHeight().statusBarsPadding()) {
                        GraphControlsPane(
                            state, colors, formatter, haptics, viewModel, editing,
                            showParameters = !editing || !compact,
                            revealParameters = showParameterControl, onParametersRevealed = { showParameterControl = false },
                            onEdit = { editing = true },
                            modifier = if (editing) Modifier.heightIn(max = controlsMaxHeight)
                                else Modifier.weight(1f).padding(bottom = bottomInset),
                        )
                        if (!compact) toolbar()
                        if (editing) {
                            GraphKeypadPane(formatter, haptics, layer, onLayerUsed = { if (layer == FunctionLayer.Once) layer = FunctionLayer.Off },
                                viewModel, prefs.hints, bottomInset, state.nextParameter, Modifier.weight(1f).fillMaxWidth(), compactKeypad)
                        } else {
                            Spacer(Modifier.height(bottomInset))
                        }
                    }
                }
            } else {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp
                val rows = if (compactKeypad) 4 else 5
                val minPlot = minOf(200.dp, maxHeight * if (compact) 0.225f else 0.28f)
                val controlsHeight = 60.dp
                val maxKeypad = (maxHeight - top - GraphBarHeight - bottomInset - minPlot - controlsHeight)
                    .coerceAtLeast(1.dp)
                val maxRow = minOf(maxKeypad / rows, 88.dp)
                val minRow = minOf(maxRow, 54.dp + 12.dp / rows)
                val defaultRow = (maxHeight * 0.36f / rows).coerceIn(minRow, maxRow)
                var dragRow by remember { mutableStateOf<Dp?>(null) }
                var dragging by remember { mutableStateOf(false) }
                // Holding the bar shows the size pill before any drag, so people find it.
                var holding by remember { mutableStateOf(false) }
                val rowHeight = dragRow ?: (defaultRow * prefs.graphKeypadScale).coerceIn(minRow, maxRow)
                // The saved size has caught up with the finger: hand the height back to it.
                LaunchedEffect(prefs.graphKeypadScale) { dragRow = null }
                val handle = Modifier.keypadResize(
                    rowHeight = { rowHeight },
                    limits = { minRow..maxRow },
                    defaultRow = { defaultRow },
                    onRow = { dragRow = it },
                    onDragging = { dragging = it },
                    onTick = haptics::tick,
                    onDone = { row ->
                        val scale = row / defaultRow
                        // Unchanged (say, back on the default), nothing will come back to clear it.
                        if (scale == prefs.graphKeypadScale) dragRow = null else settings.setGraphKeypadScale(scale)
                    },
                ).revealOnHold(haptics::tick) { holding = it }
                val resize = if (!dragging && !holding) null else {
                    val span = (maxRow - minRow).value.coerceAtLeast(1f)
                    ResizeFeedback(
                        fraction = (rowHeight - minRow).value / span,
                        defaultFraction = (defaultRow - minRow).value / span,
                        percent = (rowHeight / defaultRow * 100).roundToInt(),
                        mode = ResizeFeedback.Mode.Resize,
                    )
                }
                val keypad = rowHeight * rows + bottomInset
                val panel = if (editing) {
                    (maxHeight - top - keypad - GraphBarHeight - minPlot).coerceAtLeast(controlsHeight)
                } else {
                    maxOf(controlsHeight, maxHeight * 0.29f)
                }
                Column(Modifier.fillMaxSize()) {
                    GraphHeader(haptics, onNavigateBack, onLibrary = { libraryOpen = true }, onShare = shareGraph, onHome = { homeRequests++ },
                            onShowParameters = onShowParameters)
                    GraphPlotPane(state, colors, formatter, viewModel, haptics, homeRequests, onHome = { homeRequests++ }, modifier = Modifier.weight(1f).fillMaxWidth())
                    GraphControlsPane(
                        state, colors, formatter, haptics, viewModel, editing,
                        showParameters = !editing || !compact,
                            revealParameters = showParameterControl, onParametersRevealed = { showParameterControl = false },
                        onEdit = { editing = true },
                        modifier = Modifier.heightIn(max = panel),
                    )
                    GraphKeypadBar(
                        handle = if (editing) handle else Modifier,
                        resize = resize.takeIf { editing },
                        layer = layer,
                        onLayer = { layer = it },
                        haptics = haptics,
                        reduceMotion = prefs.reduceMotion,
                        canAdd = state.canAdd,
                        onMore = { moreOpen = true },
                        onAdd = { viewModel.onAdd(); editing = true },
                        editing = editing,
                        onToggleKeypad = { editing = !editing },
                    )
                    if (editing) {
                        GraphKeypadPane(formatter, haptics, layer, onLayerUsed = { if (layer == FunctionLayer.Once) layer = FunctionLayer.Off }, viewModel, prefs.hints, bottomInset, state.nextParameter, Modifier.fillMaxWidth().height(keypad), compactKeypad)
                    } else {
                        Spacer(Modifier.height(bottomInset))
                    }
                }
            }
        }
        if (moreOpen) {
            LibrarySheet(
                initialTab = LibraryTab.MORE,
                tabs = listOf(LibraryTab.MORE, LibraryTab.CONSTANTS, LibraryTab.FUNCTIONS),
                memories = emptyList(),
                functions = prefs.functions,
                formatter = formatter,
                haptics = haptics,
                onInsert = { viewModel.onInsertText(it); if (layer == FunctionLayer.Once) layer = FunctionLayer.Off },
                onInsertConstant = { viewModel.onInsertConstant(it); if (layer == FunctionLayer.Once) layer = FunctionLayer.Off },
                onRecallMemory = {},
                onStoreMemory = {},
                canStore = false,
                onDeleteMemory = {},
                onRenameMemory = { _, _ -> },
                onSaveFunction = settings::saveFunction,
                onDeleteFunction = settings::deleteFunction,
                onDismiss = { moreOpen = false },
                hints = prefs.hints,
                moreContent = {
                    graphExamples(colors, formatter, enabled = state.canPickExample) { expression ->
                        haptics.tap()
                        viewModel.onExample(expression)
                        if (layer == FunctionLayer.Once) layer = FunctionLayer.Off
                        moreOpen = false
                    }
                },
            )
        }
        if (libraryOpen) {
            GraphLibrarySheet(
                graphs = visibleRecent(recent, state),
                colors = colors,
                formatter = formatter,
                userFunctions = prefs.functions,
                onRestore = { haptics.tap(); viewModel.onRestore(it); libraryOpen = false },
                onTogglePin = { haptics.tick(); viewModel.onTogglePin(it) },
                onDelete = { haptics.heavy(); viewModel.onDelete(it) },
                onNew = { haptics.tap(); viewModel.onNewGraph(); libraryOpen = false },
                onDismiss = { libraryOpen = false },
            )
        }
    }
}


@Composable
private fun GraphHeader(
    haptics: Haptics,
    onNavigateBack: () -> Unit,
    onLibrary: () -> Unit,
    onShare: () -> Unit,
    onHome: () -> Unit,
    onShowParameters: (() -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp).height(56.dp)) {
        IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.accessibility_back)) }
        Text(stringResource(Res.string.graph_title), style = MaterialTheme.typography.titleLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onShowParameters != null) {
            IconButton(onClick = { haptics.tap(); onShowParameters() }) {
                Icon(Icons.Outlined.Tune, contentDescription = stringResource(Res.string.graph_adjust_parameters))
            }
        }
        IconButton(onClick = { haptics.tap(); onLibrary() }) {
            Icon(Icons.Outlined.History, contentDescription = stringResource(Res.string.graph_open_library), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { haptics.tap(); onShare() }) {
            Icon(Icons.Outlined.Share, contentDescription = stringResource(Res.string.graph_share), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { haptics.tap(); onHome() }) {
            Icon(Icons.Rounded.CenterFocusStrong, contentDescription = stringResource(Res.string.graph_reset), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GraphPlotPane(
    state: GraphState,
    colors: List<androidx.compose.ui.graphics.Color>,
    formatter: DisplayFormatter,
    viewModel: GraphViewModel,
    haptics: Haptics,
    homeRequests: Int,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GraphCanvas(
        state = state,
        colors = colors,
        formatter = formatter,
        onViewport = viewModel::onViewport,
        onReset = { haptics.tap(); onHome() },
        homeRequests = homeRequests,
        liveViewport = { viewModel.state.value.viewport },
        onTraceTick = haptics::tick,
        modifier = modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

@Composable
private fun GraphControlsPane(
    state: GraphState,
    colors: List<androidx.compose.ui.graphics.Color>,
    formatter: DisplayFormatter,
    haptics: Haptics,
    viewModel: GraphViewModel,
    editing: Boolean,
    showParameters: Boolean,
    revealParameters: Boolean,
    onParametersRevealed: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier,
) {
    val scroll = rememberScrollState()
    Column(
        modifier.fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (scroll.canScrollForward) {
                    val fade = minOf(16.dp.toPx(), size.height)
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                        topLeft = Offset(0f, size.height - fade),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .verticalScroll(scroll),
    ) {
        FunctionList(
            state = state,
            colors = colors,
            formatter = formatter,
            onActivate = { haptics.tap(); viewModel.onActivate(it); onEdit() },
            onCursor = { index, position ->
                haptics.tick()
                viewModel.onActivate(index)
                viewModel.onCursorMoved(position)
                onEdit()
            },
            onRemove = { haptics.heavy(); viewModel.onRemove(it) },
            editing = editing,
        )
        if (showParameters) {
            val parameters = remember { BringIntoViewRequester() }
            Box(Modifier.fillMaxWidth().bringIntoViewRequester(parameters)) {
                if (revealParameters) LaunchedEffect(parameters) {
                    parameters.bringIntoView()
                    onParametersRevealed()
                }
                ParameterSliders(
                    state = state,
                    formatter = formatter,
                    onInsert = { haptics.tap(); viewModel.onInsertParameter(it); onEdit() },
                    onChange = viewModel::onParameter,
                    onTick = haptics::tick,
                )
            }
        }
    }
}

@Composable
private fun GraphKeypadPane(
    formatter: DisplayFormatter,
    haptics: Haptics,
    layer: FunctionLayer,
    onLayerUsed: () -> Unit,
    viewModel: GraphViewModel,
    hints: FlickHints,
    bottomInset: androidx.compose.ui.unit.Dp,
    nextParameter: Char?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    MainKeypad(
        decimal = formatter.decimal,
        haptics = haptics,
        functionLayer = layer != FunctionLayer.Off,
        onKey = viewModel::onKey,
        onFunctionKey = { key ->
            viewModel.onKey(key)
            // Like Shift: one function, then back to digits (unless locked).
            onLayerUsed()
        },
        onClearAll = { viewModel.onKey(com.bernaferrari.calculator.domain.input.Key.CLEAR) },
        // The same keypad as the calculator, dots and all (they step aside on very short rows).
        hints = hints,
        bottomInset = bottomInset,
        variable = true,
        nextParameter = nextParameter,
        compactGraphRows = compact,
        modifier = modifier,
    )
}

@Composable
private fun GraphKeypadBar(
    handle: Modifier,
    resize: ResizeFeedback?,
    layer: FunctionLayer,
    onLayer: (FunctionLayer) -> Unit,
    haptics: Haptics,
    reduceMotion: Boolean,
    canAdd: Boolean,
    onMore: () -> Unit,
    onAdd: () -> Unit,
    editing: Boolean = true,
    onToggleKeypad: (() -> Unit)? = null,
) {
    val step by animateFloatAsState(if (resize != null) 1f else 0f, if (reduceMotion) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium), label = "step")
    BoxWithConstraints(handle.fillMaxWidth().height(GraphBarHeight)) {
        val compactAdd = maxWidth < with(LocalDensity.current) { 360.sp.toDp() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.matchParentSize().padding(horizontal = 12.dp).graphicsLayer {
                alpha = 1f - step
                scaleX = 1f - 0.08f * step
                scaleY = 1f - 0.08f * step
            },
        ) {
            if (onToggleKeypad != null) {
                IconButton(onClick = { haptics.tap(); onToggleKeypad() }) {
                    Icon(
                        if (editing) Icons.Outlined.KeyboardHide else Icons.Outlined.Keyboard,
                        contentDescription = stringResource(if (editing) Res.string.hide_keypad else Res.string.show_keypad),
                    )
                }
            }
            if (editing) LayerSwitch(layer) { haptics.tap(); onLayer(it) }
            IconButton(onClick = { haptics.tap(); onMore() }) {
                Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(Res.string.graph_more))
            }
            Spacer(Modifier.weight(1f))
            if (canAdd) {
                val add = { haptics.tap(); onAdd() }
                val label = stringResource(Res.string.graph_add)
                if (compactAdd) {
                    IconButton(onClick = add) {
                        Icon(Icons.Rounded.Add, contentDescription = label)
                    }
                } else {
                    TextButton(onClick = add) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
        ResizePill(resize, Modifier.align(Alignment.Center))
    }
}
