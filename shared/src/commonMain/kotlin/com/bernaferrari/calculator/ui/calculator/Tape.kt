package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.unit.Dp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Share
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.model.CalculationHistory
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import com.bernaferrari.calculator.platform.formatDate
import kotlin.time.Clock
import kotlin.time.Instant
import com.bernaferrari.calculator.platform.localEpochDay

/** One row of the tape: either a calculation or, in history mode, the day it belongs to. */
private sealed interface TapeRow {
    val key: Any

    data class Entry(val entry: CalculationHistory, val newest: Boolean) : TapeRow {
        override val key: Any get() = entry.id
    }

    data class Day(val label: DayLabel, val start: Long) : TapeRow {
        override val key: Any get() = "day-$start"
    }

}

private sealed interface DayLabel {
    data object Today : DayLabel
    data object Yesterday : DayLabel
    data class Date(val millis: Long) : DayLabel
}

/**
 * Past calculations, newest at the bottom right above the live entry. In history mode the tape
 * takes the whole screen and gains day headers and a clear button. Tap to edit a calculation,
 * swipe right to reuse its result, swipe left to delete, or hold for more.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tape(
    history: List<CalculationHistory>,
    formatter: DisplayFormatter,
    state: LazyListState,
    expanded: Boolean,
    hideNewestResult: Boolean,
    onUseResult: (CalculationHistory) -> Unit,
    onEditExpression: ((CalculationHistory) -> Unit)?,
    onDeleteEntry: (CalculationHistory) -> Unit,
    onClearAll: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** A note on an entry ("rent split"); an empty one removes it. */
    onNote: (CalculationHistory, String) -> Unit = { _, _ -> },
    /** Shares the whole history as text, from history mode. */
    onShare: () -> Unit = {},
    /** The status bar above, when the tape runs up behind it. */
    topInset: Dp = 0.dp,
) {
    val colors = MaterialTheme.colorScheme
    val formatColors = DisplayFormatter.Colors(operator = colors.primary.copy(alpha = 0.8f), function = colors.onSurfaceVariant, ghost = colors.outline)
    val rows = remember(history, expanded) { buildRows(history, expanded) }

    Column(modifier) {
        // The title and Clear arrive with history mode, in step with the keypad leaving.
        AnimatedVisibility(
            expanded,
            enter = if (LocalReduceMotion.current) fadeIn() else expandVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200, delayMillis = 60)),
            exit = if (LocalReduceMotion.current) fadeOut() else shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(100)),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 320.dp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp + topInset),
                ) {
                    Text(
                        stringResource(Res.string.settings_history),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (history.isNotEmpty()) {
                        IconButton(onClick = onShare) { Icon(Icons.Outlined.Share, contentDescription = stringResource(Res.string.history_share), tint = colors.onSurfaceVariant) }
                        if (compact) {
                            IconButton(onClick = onClearAll) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(Res.string.history_clear), tint = colors.onSurfaceVariant) }
                        } else {
                            TextButton(onClick = onClearAll) { Text(stringResource(Res.string.history_clear)) }
                        }
                    }
                }
            }
        }
        if (expanded && history.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.history_empty), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
        } else {
            TapeList(rows, state, expanded, hideNewestResult, formatter, formatColors, onUseResult, onEditExpression, onDeleteEntry, onCopy, onNote, if (expanded) 0.dp else topInset, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun TapeList(
    rows: List<TapeRow>,
    state: LazyListState,
    expanded: Boolean,
    hideNewestResult: Boolean,
    formatter: DisplayFormatter,
    formatColors: DisplayFormatter.Colors,
    onUseResult: (CalculationHistory) -> Unit,
    onEditExpression: ((CalculationHistory) -> Unit)?,
    onDeleteEntry: (CalculationHistory) -> Unit,
    onCopy: (String) -> Unit,
    onNote: (CalculationHistory, String) -> Unit,
    topInset: Dp,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tapeModifier = if (expanded) modifier else modifier
            // Fade the oldest entries out at the top of the calculator tape.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val h = size.height.coerceAtLeast(1f)
                val bar = topInset.toPx()
                // Gradient stops must climb monotonically inside 0..1 or the brush throws.
                val s1 = (bar / h).coerceIn(0f, 1f)
                val s2 = ((bar + 24.dp.toPx()) / h).coerceIn(s1, 1f)
                drawRect(
                    if (bar <= 0f) Brush.verticalGradient(
                        0f to Color.Transparent,
                        // Just a short soft edge so entries don't clip hard at the top.
                        (20.dp.toPx() / h).coerceIn(0f, 1f) to Color.Black,
                    ) else Brush.verticalGradient(
                        // Behind the status bar entries stay visible but quiet (towards the
                        // background, lighter or darker with the theme), so the clock still reads.
                        0f to Color.Black.copy(alpha = 0.2f),
                        s1 to Color.Black.copy(alpha = 0.55f),
                        s2 to Color.Black,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    LazyColumn(
        state = state,
        reverseLayout = !expanded,
        contentPadding = if (expanded) PaddingValues(bottom = 16.dp) else PaddingValues(top = 24.dp + topInset),
        modifier = tapeModifier,
    ) {
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            when (row) {
                is TapeRow.Day -> Text(
                    row.label.text(),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.animateItem(placementSpec = if (LocalReduceMotion.current) null else spring()).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
                )
                is TapeRow.Entry -> TapeEntry(
                    entry = row.entry,
                    showResult = !(row.newest && hideNewestResult),
                    formatter = formatter,
                    formatColors = formatColors,
                    onUseResult = onUseResult,
                    onEditExpression = onEditExpression,
                    onDeleteEntry = onDeleteEntry,
                    onCopy = onCopy,
                    onNote = onNote,
                    modifier = Modifier.animateItem(fadeInSpec = if (LocalReduceMotion.current) null else tween(220, delayMillis = 140), placementSpec = if (LocalReduceMotion.current) null else spring()),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TapeEntry(
    entry: CalculationHistory,
    showResult: Boolean,
    formatter: DisplayFormatter,
    formatColors: DisplayFormatter.Colors,
    onUseResult: (CalculationHistory) -> Unit,
    onEditExpression: ((CalculationHistory) -> Unit)?,
    onDeleteEntry: (CalculationHistory) -> Unit,
    onCopy: (String) -> Unit,
    onNote: (CalculationHistory, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    val useResult = stringResource(Res.string.take_result)
    val tap = onEditExpression ?: onUseResult
    val tapLabel = if (onEditExpression != null) stringResource(Res.string.tape_edit) else useResult
    // A swipe is a one-shot action. Restoring a dismissed state could replay it on rotation.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismiss = remember(LocalDensity.current) { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    LaunchedEffect(dismiss, dismiss.settledValue) {
        when (dismiss.settledValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                onUseResult(entry)
                dismiss.reset()
            }
            SwipeToDismissBoxValue.EndToStart -> onDeleteEntry(entry)
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromStartToEnd = onEditExpression != null,
        backgroundContent = {
            val reuse = dismiss.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                horizontalArrangement = if (reuse) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
                    .background(if (reuse) colors.primaryContainer else colors.errorContainer)
                    .padding(horizontal = 24.dp),
            ) {
                if (reuse) {
                    Text(useResult, style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                } else {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = colors.onErrorContainer)
                }
            }
        },
        modifier = modifier,
    ) {
        Column(
            Modifier.fillMaxWidth().background(colors.surface)
                .combinedClickable(onClickLabel = tapLabel, onClick = { tap(entry) }, onLongClick = { menu = true }),
        ) {
            // The person's note sits just above its calculation, in the accent, like a label on a receipt.
            entry.note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp),
                )
            }
        Box {
            // One line per calculation, "12+7×3 = 33": the question quiet, the answer full strength.
            // A long one wraps, keeping "= 33" together on the last line.
            FlowRow(
                horizontalArrangement = Arrangement.End,
                itemVerticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(
                    formatter.format(entry.expression, 0, formatColors).text,
                    style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 22.sp, textAlign = TextAlign.End),
                    color = colors.onSurfaceVariant,
                )
                // Measure the relation and answer as one item so they move to the next
                // line together, even on the first frame after the live result changes.
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.outline, fontWeight = FontWeight.Normal)) {
                            append(if (entry.approximate) "  ≈" else "  =")
                        }
                        if (showResult) {
                            append("\u00A0")
                            append(formatter.number(entry.result))
                        }
                    },
                    style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
                    color = colors.onSurface,
                )
            }
            Box(Modifier.align(Alignment.BottomEnd)) {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    val exact = remember(entry.exactResult, entry.resultOperand, entry.result) {
                        Calculator.exactResultForCopy(entry)
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(if (exact == null) Res.string.tape_copy_result else Res.string.tape_copy_decimal)) },
                        onClick = { menu = false; onCopy(entry.result) },
                    )
                    if (exact != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.tape_copy_exact)) },
                            onClick = { menu = false; onCopy(exact) },
                        )
                    }
                    if (onEditExpression != null) {
                        DropdownMenuItem(text = { Text(useResult) }, onClick = { menu = false; onUseResult(entry) })
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(if (entry.note == null) Res.string.tape_note_add else Res.string.tape_note_edit)) },
                        onClick = { menu = false; noting = true },
                    )
                    DropdownMenuItem(text = { Text(stringResource(Res.string.tape_delete)) }, onClick = { menu = false; onDeleteEntry(entry) })
                }
            }
        }
        }
    }
    if (noting) {
        var note by remember { mutableStateOf(entry.note.orEmpty()) }
        AlertDialog(
            onDismissRequest = { noting = false },
            title = { Text(stringResource(if (entry.note == null) Res.string.tape_note_add else Res.string.tape_note_edit)) },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(40) },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.tape_note_hint)) },
                )
            },
            confirmButton = { TextButton(onClick = { onNote(entry, note); noting = false }) { Text(stringResource(Res.string.function_save)) } },
            dismissButton = { TextButton(onClick = { noting = false }) { Text(stringResource(Res.string.function_cancel)) } },
        )
    }
}

@Composable
private fun DayLabel.text(): String = when (this) {
    DayLabel.Today -> stringResource(Res.string.history_today)
    DayLabel.Yesterday -> stringResource(Res.string.history_yesterday)
    is DayLabel.Date -> remember(millis) { formatDate(millis) }
}

/** Full history shows the newest day first, with each day above its entries. */
private fun buildRows(history: List<CalculationHistory>, expanded: Boolean): List<TapeRow> {
    if (!expanded) return history.mapIndexed { i, entry -> TapeRow.Entry(entry, newest = i == 0) }
    val today = epochDay(Clock.System.now().toEpochMilliseconds())
    val rows = mutableListOf<TapeRow>()
    history.groupBy { epochDay(it.timestamp) }.forEach { (day, entries) ->
        val label = when (day) {
            today -> DayLabel.Today
            today - 1 -> DayLabel.Yesterday
            else -> DayLabel.Date(entries.first().timestamp)
        }
        rows += TapeRow.Day(label, day)
        entries.forEach { rows += TapeRow.Entry(it, newest = it === history.first()) }
    }
    return rows
}

/** The local calendar day of [millis], as days since 1970, so neighbouring days differ by one. */
private fun epochDay(millis: Long): Long =
    localEpochDay(Instant.fromEpochMilliseconds(millis))
