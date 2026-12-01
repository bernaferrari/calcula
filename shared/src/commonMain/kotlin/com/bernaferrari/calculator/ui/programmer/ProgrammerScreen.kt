package com.bernaferrari.calculator.ui.programmer

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.bernaferrari.calculator.ui.calculator.Hint
import com.bernaferrari.calculator.domain.programmer.ProgEntry
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.zIndex
import com.bernaferrari.calculator.platform.setPlainText
import com.bernaferrari.calculator.platform.systemConfirmsCopy
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.domain.programmer.Base
import com.bernaferrari.calculator.domain.programmer.ProgError
import com.bernaferrari.calculator.domain.programmer.ProgKey
import com.bernaferrari.calculator.domain.programmer.ProgState
import com.bernaferrari.calculator.domain.programmer.Programmer
import com.bernaferrari.calculator.domain.programmer.WordSize
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.domain.model.FlickHints
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.calculator.FitText
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.calculator.KeyCell
import com.bernaferrari.calculator.ui.calculator.rememberHaptics
import com.bernaferrari.calculator.ui.containerTransform
import com.bernaferrari.calculator.ui.settings.SettingsViewModel
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Integers for people who think in bits: the value in all four bases at once (tap one to type in
 * it), a word size, and keys for the bitwise operators. A screen of its own, so the calculator
 * stays as simple as it is.
 */
@Composable
fun ProgrammerScreen(
    onNavigateBack: () -> Unit,
    viewModel: ProgrammerViewModel = viewModel { ProgrammerViewModel() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tape by viewModel.tape.collectAsStateWithLifecycle()
    val settings: SettingsViewModel = viewModel { SettingsViewModel() }
    val prefs by settings.prefs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics(enabled = { prefs.hapticFeedback }, sounds = { prefs.soundEnabled })
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val value = Programmer.value(state)
    val clipboard = LocalClipboard.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(Res.string.copied)
    // Plain digits, no grouping spaces, so they paste cleanly into code.
    val copy: (String) -> Unit = { text ->
        haptics.confirm()
        scope.launch {
            clipboard.setPlainText(text.replace('−', '-'))
            if (!systemConfirmsCopy) { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(copiedMessage) }
        }
    }

    var editingBits by rememberSaveable { mutableStateOf(false) }
    if (editingBits) {
        @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
        androidx.compose.ui.backhandler.BackHandler { editingBits = false }
        val readout = Programmer.group(Programmer.format(value ?: 0L, state.base, state.word, state.signed), state.base)
        Surface(color = MaterialTheme.colorScheme.surface) {
            BitEditor(value ?: 0L, state.word, "${state.base.name}  $readout", onBack = { editingBits = false }) {
                haptics.tick()
                viewModel.onFlipBit(it)
            }
        }
        return
    }

    // A hardware keyboard types too (tablets, the web): digits, a–f, operators, Enter, Backspace, Esc.
    val keyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
    val keyboard = Modifier
        .focusRequester(keyFocus)
        .focusable()
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) {
                // Ctrl/Cmd+C copies the answer; everything else modified (Cmd+W, Ctrl+D, …) stays with the system.
                if ((event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed && !event.isShiftPressed && event.key == Key.C) {
                    value?.let { copy(Programmer.format(it, state.base, state.word, state.signed)) }
                    return@onPreviewKeyEvent true
                }
                return@onPreviewKeyEvent false
            }
            val key = keyboardKey(event)
            if (key != null) { haptics.tap(); viewModel.onKey(key) }
            key != null
        }
    // Opened from the overflow menu, so it grows out of the ⋮ button, as Settings does.
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.containerTransform("settings", isScreen = true).fillMaxSize().then(keyboard)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)),
        ) {
            SnackbarHost(snackbar, Modifier.align(Alignment.Center).zIndex(1f))
            val landscape = maxWidth > maxHeight && maxHeight < 600.dp
            // The readout needs room for the answer, the bits and the bases; the keys get the rest.
            // Dragging the row above the keys resizes them, as on the calculator, within these limits.
            val defaultKeypad = (maxHeight * 0.52f).coerceIn(340.dp, 500.dp)
            val minKeypad = max(300.dp, defaultKeypad * 0.8f)
            val maxKeypad = max(defaultKeypad, min(maxHeight * 0.68f, 640.dp))
            var dragKeypad by remember { mutableStateOf<Dp?>(null) }
            val keypadHeight = dragKeypad ?: (defaultKeypad * prefs.programmerKeypadScale).coerceIn(minKeypad, maxKeypad)
            // The saved size has caught up with the finger: hand the height back to it.
            LaunchedEffect(prefs.programmerKeypadScale) { dragKeypad = null }
            val resize = Modifier.keypadDrag(
                height = keypadHeight,
                limits = minKeypad..maxKeypad,
                home = defaultKeypad,
                onHeight = { dragKeypad = it },
                onTick = haptics::tick,
                onDone = { height ->
                    val scale = height / defaultKeypad
                    if (scale == prefs.programmerKeypadScale) dragKeypad = null else viewModel.onKeypadScale(scale)
                },
            )
            val workingScroll = rememberLazyListState()
            // Typing or reusing an answer returns to the current value. Browsing history alone
            // leaves the scroll position untouched.
            LaunchedEffect(state, tape.size, prefs.programmerShowBits) { workingScroll.scrollToItem(0) }
            if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(0.5f).fillMaxHeight().padding(bottom = bottomInset)) {
                        ProgrammerHeader(state, haptics, viewModel, onNavigateBack)
                        ProgrammerReadout(state, tape, prefs, haptics, viewModel, copy, workingScroll, { editingBits = true }, Modifier.weight(1f).fillMaxWidth())
                        ProgrammerUtilityRow(state, value, prefs, haptics, viewModel, copy, Modifier)
                    }
                    ProgrammerKeypad(state.base, haptics, viewModel::onKey, Modifier.weight(0.5f).fillMaxHeight().statusBarsPadding().padding(top = 8.dp, bottom = bottomInset + 8.dp), prefs.reduceMotion)
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                        ProgrammerHeader(state, haptics, viewModel, onNavigateBack)
                        ProgrammerReadout(state, tape, prefs, haptics, viewModel, copy, workingScroll, { editingBits = true }, Modifier.weight(1f).fillMaxWidth())
                        ProgrammerUtilityRow(state, value, prefs, haptics, viewModel, copy, resize)
                        ProgrammerKeypad(state.base, haptics, viewModel::onKey, Modifier.fillMaxWidth().height(keypadHeight + bottomInset).padding(bottom = bottomInset), prefs.reduceMotion)
                    }
                }
            }
        }
    }
}


/** The back button, base selector and word picker in one pinned row. */
@Composable
private fun ProgrammerHeader(
    state: ProgState,
    haptics: Haptics,
    viewModel: ProgrammerViewModel,
    onNavigateBack: () -> Unit,
) {
    val pickBase: (Base) -> Unit = { haptics.tap(); viewModel.onBase(it) }
    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp)) {
        val separateBases = maxWidth < with(LocalDensity.current) { 14.sp.toDp() * 15 + 140.dp }
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.accessibility_back))
                }
                if (separateBases) Spacer(Modifier.weight(1f))
                else BaseSelector(state.base, Modifier.weight(1f), onSelect = pickBase)
                WordPicker(state.word, state.signed, onSigned = { haptics.tap(); viewModel.onSigned(it) }) {
                    haptics.tap()
                    viewModel.onWord(it)
                }
            }
            if (separateBases) BaseSelector(state.base, Modifier.fillMaxWidth(), onSelect = pickBase)
        }
    }
}

@Composable
private fun ProgrammerReadout(
    state: ProgState,
    tape: List<ProgEntry>,
    prefs: com.bernaferrari.calculator.domain.model.UserPreferences,
    haptics: Haptics,
    viewModel: ProgrammerViewModel,
    copy: (String) -> Unit,
    workingScroll: androidx.compose.foundation.lazy.LazyListState,
    onEditBits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val value = Programmer.value(state)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val mono = TextStyle(fontFamily = GoogleSansFlex, fontSize = 20.sp, textAlign = TextAlign.End)
    val earlier = if (state.resultShown && state.expression != null) tape.dropLast(1) else tape
    // One working area: history, the current value, alternate base, and bits all scroll
    // together. Only the header and keypad stay pinned.
    LazyColumn(
        state = workingScroll,
        reverseLayout = true,
        horizontalAlignment = Alignment.End,
        contentPadding = PaddingValues(bottom = 8.dp),
        modifier = modifier
            .padding(horizontal = 12.dp)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Fade only a clipped history row, never the first line of a long value.
                val info = workingScroll.layoutInfo
                val top = info.viewportStartOffset
                val clippedHistory = info.visibleItemsInfo.any {
                    it.key != "readout" && it.offset <= top && it.offset + it.size > top
                }
                val currentOffset = info.visibleItemsInfo.firstOrNull { it.key == "readout" }?.offset
                val fadeHeight = currentOffset?.let { (it - top).toFloat().coerceIn(0f, 24.dp.toPx()) } ?: 24.dp.toPx()
                if (clippedHistory && fadeHeight > 0f) drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, (fadeHeight / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f) to Color.Black),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        item(key = "readout") {
            Column(Modifier.fillMaxWidth()) {
                val current = state.expression
                if (state.resultShown && current != null) {
                    Text(
                        Programmer.display(current, state.base) + " =",
                        style = mono.copy(fontSize = 24.sp),
                        color = muted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                }
                val error = state.error
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        // Hold the number to copy it, as typed in this base.
                        .combinedClickable(
                            interactionSource = null,
                            indication = null,
                            onClick = {},
                            onLongClick = { value?.let { copy(Programmer.format(it, state.base, state.word, state.signed)) } },
                        )
                        .padding(horizontal = 12.dp),
                ) {
                    // Which base the big number is in, right beside it: 10 in BIN is not ten.
                    Text(
                        state.base.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 12.dp, end = 8.dp),
                    )
                    Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.BottomEnd) {
                    if (error != null) {
                        Text(
                            stringResource(if (error == ProgError.DIVIDE_BY_ZERO) Res.string.error_divide_by_zero else Res.string.error_syntax),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        val text = Programmer.display(state)
                        FitText(
                            text.ifEmpty { "0" },
                            style = TextStyle(
                                fontFamily = GoogleSansFlex,
                                textAlign = TextAlign.End,
                                color = if (text.isEmpty()) muted.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface,
                            ),
                            maxSize = 52.sp,
                            minSize = 20.sp,
                            wrapAtMinimum = true,
                        )
                    }
                    }
                }
                // Under the number, right-aligned like the calculator: the answer so far while typing
                // an operation, then the same value in one other base, tagged as the number is.
                val preview = if (!state.resultShown && error == null && Programmer.hasOperation(state)) value else null
                if (preview != null) FitText(
                    "= " + Programmer.group(Programmer.format(preview, state.base, state.word, state.signed), state.base),
                    style = mono.copy(color = muted),
                    maxSize = 24.sp,
                    minSize = 18.sp,
                    wrapAtMinimum = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
                if (prefs.programmerShowBits) {
                    BitGrid(value ?: 0L, state.word, onEdit = onEditBits)
                }
            }
        }
        items(earlier.asReversed()) { entry ->
            val signed = remember(entry) { entry.wasSigned() }
            val answer = Programmer.group(Programmer.format(entry.value, entry.base, entry.word, signed), entry.base)
            val mode = stringResource(if (signed) Res.string.programmer_signed else Res.string.programmer_unsigned)
            val width = stringResource(Res.string.programmer_bits, entry.word.bits)
            Text(
                buildAnnotatedString {
                    append(Programmer.display(entry.tokens, entry.base))
                    append(" = ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) { append(answer) }
                    append("\n${entry.base.name} · $width · $mode")
                },
                style = mono.copy(fontSize = 18.sp),
                color = muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { haptics.tap(); viewModel.onReuse(entry) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ProgrammerUtilityRow(
    state: ProgState,
    value: Long?,
    prefs: com.bernaferrari.calculator.domain.model.UserPreferences,
    haptics: Haptics,
    viewModel: ProgrammerViewModel,
    copy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val error = state.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val other = if (state.base == Base.DEC) Base.HEX else Base.DEC
// One utility row pinned on the keypad, like the calculator's tool row: the bits disclosure on the
// left, the value in one other base on the right. Drag it to resize the keypad.
val bitsAction = stringResource(if (prefs.programmerShowBits) Res.string.programmer_hide_bits else Res.string.programmer_show_bits)
Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
) {
    TextButton(
        onClick = { haptics.tap(); viewModel.onShowBits(!prefs.programmerShowBits) },
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = bitsAction },
    ) {
        Text(stringResource(Res.string.programmer_bit_view))
        Icon(
            if (prefs.programmerShowBits) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            // Tap to work in that base instead; hold to copy it.
            .combinedClickable(
                enabled = value != null,
                onClick = { haptics.tap(); viewModel.onBase(other) },
                onLongClick = { value?.let { copy(Programmer.format(it, other, state.word, state.signed)) } },
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        if (value != null && error == null) {
            Text(other.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
            FitText(
                Programmer.group(Programmer.format(value, other, state.word, state.signed), other),
                style = TextStyle(fontFamily = GoogleSansFlex, textAlign = TextAlign.End, color = muted),
                maxSize = 20.sp,
                minSize = 16.sp,
                wrapAtMinimum = true,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
}
