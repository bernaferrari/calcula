@file:OptIn(ExperimentalLayoutApi::class)

package com.bernaferrari.calculator.ui.stats

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.layout.Spacer
import com.bernaferrari.calculator.ui.topBarInset
import com.bernaferrari.calculator.ui.TopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.bernaferrari.calculator.ui.calculator.FitText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.toDecimalOrNull
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.domain.stats.Statistics
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.calculator.KeyCell
import com.bernaferrari.calculator.ui.calculator.rememberHaptics
import com.bernaferrari.calculator.ui.calculator.separators
import com.bernaferrari.calculator.ui.containerTransform
import com.bernaferrari.calculator.ui.settings.SettingsViewModel
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal data class RemovedValues(val index: Int, val values: List<String>) {
    fun restore(rows: List<String>): List<String> {
        val at = index.coerceIn(0, rows.size)
        return rows.take(at) + values + rows.drop(at)
    }
}

internal class StatsUndo {
    var entry: String = ""
    var removed = RemovedValues(0, emptyList())
}

data class StatsState(val values: List<String> = emptyList(), val entry: String = "") {
    internal val entryValue: Decimal? get() = entry.replace('−', '-').removeSuffix(".").toDecimalOrNull()
}

/** The list lives in settings, so it's still there next time. */
class StatisticsViewModel(
    private val preferences: PreferencesRepository = AppGraph.preferences,
    private val persistenceScope: CoroutineScope = AppGraph.persistenceScope,
) : ViewModel() {
    private val _state = MutableStateFlow(StatsState())
    val state: StateFlow<StatsState> = _state

    private val _undo = MutableStateFlow<StatsUndo?>(null)
    internal val undo: StateFlow<StatsUndo?> = _undo

    // Optimistic list edits are rebased onto what is actually stored, in the order they were
    // accepted; the ticket guards against a slow write clobbering newer visible state.
    private var revision = 0L
    private var committedRevision = 0L

    init {
        viewModelScope.launch {
            // Following the stored list, not just its first page: commits that land after this
            // screen opened — its own, or another screen's — are picked up whenever no optimistic
            // edit is still in flight.
            preferences.getUserPreferences().map { StatsState(it.statsData, it.statsEntry) }.distinctUntilChanged().collect { stored ->
                if (committedRevision == revision) _state.value = stored
            }
        }
    }

    fun onDigit(d: Char) = edit {
        when {
            it.length >= 20 -> it
            it == "0" -> d.toString()
            it == "−0" -> "−$d"
            else -> it + d
        }
    }
    fun onDot() = edit { if ('.' in it) it else if (it.isEmpty() || it == "−") "${it}0." else "$it." }
    fun onNegate() = edit { if (it.startsWith("−")) it.drop(1) else "−$it" }
    fun onDelete() {
        val current = _state.value
        if (current.entry.isNotEmpty()) {
            edit { it.dropLast(1) }
        } else {
            val previous = current.values.lastOrNull() ?: return
            val editable = previous.replace('−', '-').toDecimalOrNull()?.stripTrailingZeros()?.takeIf { kotlin.math.abs(it.scale()) <= 20 }?.toPlainString()?.replace('-', '−') ?: previous
            changeState { state ->
                if (state.values.lastOrNull() == previous) state.copy(values = state.values.dropLast(1), entry = editable)
                else state
            }
        }
    }

    fun onAdd(): Boolean {
        val value = _state.value.entryValue ?: return false
        val formatted = NumberFormatter.format(value, 20)
        changeState { it.copy(values = it.values + formatted, entry = "") }
        return true
    }

    fun onRemove(index: Int) {
        val visible = _state.value.values
        val value = visible.getOrNull(index) ?: return
        // Rows can be rebased onto a stored prefix that is not visible yet: count from the end,
        // where the optimistic suffix and the visible list agree.
        val fromEnd = visible.lastIndex - index
        val action = StatsUndo()
        changeState { state ->
            val rows = state.values
            val at = rows.lastIndex - fromEnd
            if (rows.getOrNull(at) == value) {
                action.removed = RemovedValues(at, listOf(value))
                state.copy(values = rows.filterIndexed { i, _ -> i != at })
            } else state
        }
        _undo.value = action
    }

    fun onClear() {
        val action = StatsUndo()
        changeState { state ->
            action.entry = state.entry
            action.removed = RemovedValues(0, state.values)
            StatsState()
        }
        _undo.value = action
    }

    internal fun undoRemoval(action: StatsUndo) {
        if (_undo.value !== action) return
        _undo.value = null
        // The FIFO write sees the removed rows captured by the corresponding durable deletion.
        changeState { it.copy(values = action.removed.restore(it.values), entry = it.entry.ifEmpty { action.entry }) }
    }

    internal fun dismissUndo(action: StatsUndo) {
        if (_undo.value === action) _undo.value = null
    }

    private fun edit(change: (String) -> String) = changeState { it.copy(entry = change(it.entry)) }

    /**
     * Applies [change] optimistically, then durably: the write is rebased onto whatever is stored
     * when it lands, so an edit made before the initial load — or while another write is still
     * running — is never lost and never erases rows it never saw. Entering the update undispatched
     * on the main thread keeps the repository's FIFO writes in the order the edits were accepted.
     */
    private fun changeState(change: (StatsState) -> StatsState) {
        val ticket = ++revision
        _state.update(change)
        persistenceScope.launch(Dispatchers.Main.immediate, start = CoroutineStart.UNDISPATCHED) {
            var committed: StatsState? = null
            preferences.update { prefs ->
                val next = change(StatsState(prefs.statsData, prefs.statsEntry))
                committed = next
                prefs.copy(statsData = next.values, statsEntry = next.entry)
            }
            if (ticket == revision) {
                committedRevision = ticket
                committed?.let { _state.value = it }
            }
        }
    }
}

/**
 * A list of numbers and what can be said about it: type, Add, repeat. Each result is tappable;
 * tap one to take it back to the calculator.
 */
@Composable
fun StatisticsScreen(
    onNavigateBack: () -> Unit,
    onUse: (String) -> Unit,
    viewModel: StatisticsViewModel = viewModel { StatisticsViewModel() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings: SettingsViewModel = viewModel { SettingsViewModel() }
    val prefs by settings.prefs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics(enabled = { prefs.hapticFeedback }, sounds = { prefs.soundEnabled })
    val formatter = remember(prefs.decimalSeparator) { DisplayFormatter(prefs.decimalSeparator.separators()) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val values = remember(state.values) { state.values.mapNotNull { it.replace('−', '-').toDecimalOrNull() } }
    val snackbar = remember { SnackbarHostState() }
    val undo by viewModel.undo.collectAsStateWithLifecycle()
    val removalMessage = stringResource(Res.string.stats_removed)
    val undoLabel = stringResource(Res.string.undo)
    LaunchedEffect(undo) {
        val action = undo ?: return@LaunchedEffect
        if (snackbar.showSnackbar(removalMessage, undoLabel, withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
            viewModel.undoRemoval(action)
        } else viewModel.dismissUndo(action)
    }
    val summary = remember(values) { Statistics.summarize(values) }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.containerTransform("settings", isScreen = true).fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val keypadHeight = (maxHeight * 0.36f).coerceIn(180.dp, 340.dp)
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    TopBar {
                        IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.accessibility_back)) }
                        Text(stringResource(Res.string.menu_statistics), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { haptics.heavy(); viewModel.onClear() }, enabled = state.values.isNotEmpty() || state.entry.isNotEmpty()) {
                            Text(stringResource(Res.string.stats_clear))
                        }
                    }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                        Spacer(Modifier.height(topBarInset()))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.values.forEachIndexed { index, raw ->
                                val number = formatter.number(raw)
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(number, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                                        IconButton(onClick = { haptics.tap(); viewModel.onRemove(index) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "${stringResource(Res.string.tape_delete)} $number",
                                                modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        if (summary == null) {
                            Text(
                                stringResource(Res.string.stats_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        } else {
                            val results = listOf(
                                Res.string.stats_mean to summary.mean,
                                Res.string.stats_median to summary.median,
                                Res.string.stats_sum to summary.sum,
                                Res.string.stats_count to Decimal(summary.count),
                                Res.string.stats_sd_population to summary.populationSd,
                                Res.string.stats_sd_sample to summary.sampleSd,
                                Res.string.stats_min to summary.min,
                                Res.string.stats_max to summary.max,
                            )
                            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                                results.forEach { (label, value) ->
                                    StatTile(label, value, formatter, emphasized = label == Res.string.stats_mean) {
                                        haptics.confirm(); onUse(it)
                                    }
                                }
                            }
                        }
                    }
                    SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), contentAlignment = Alignment.CenterEnd) {
                    FitText(if (state.entry.isEmpty()) "—" else formatter.number(state.entry),
                        style = MaterialTheme.typography.headlineMedium.copy(color = if (state.entry.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface),
                        maxSize = 32.sp, minSize = 18.sp)
                }
                StatsKeypad(
                    haptics = haptics,
                    decimal = formatter.decimal,
                    canAdd = state.entryValue != null,
                    onDigit = viewModel::onDigit,
                    onDot = viewModel::onDot,
                    onNegate = viewModel::onNegate,
                    onDelete = viewModel::onDelete,
                    onAdd = { if (viewModel.onAdd()) haptics.confirm() else haptics.reject() },
                    modifier = Modifier.fillMaxWidth().height(keypadHeight + bottomInset).padding(bottom = bottomInset),
                )
            }
        }
    }
}

@Composable
internal fun StatTile(label: StringResource, value: Decimal?, formatter: DisplayFormatter, emphasized: Boolean, onUse: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (emphasized) colors.primaryContainer else Color.Transparent)
            .clickable(enabled = value != null) { value?.let { onUse(NumberFormatter.exact(it)) } }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (emphasized) colors.onPrimaryContainer else colors.onSurfaceVariant)
        val labelText = value?.let {
            if (it.stripTrailingZeros().precision() <= 20) formatter.number(NumberFormatter.exact(it))
            else "≈ " + formatter.number(NumberFormatter.format(it, 10))
        } ?: "—"
        FitText(
            labelText,
            modifier = Modifier.weight(1.2f),
            style = TextStyle(textAlign = TextAlign.End, fontFamily = GoogleSansFlex, fontWeight = FontWeight.Medium,
                color = if (emphasized) colors.onPrimaryContainer else colors.onSurface),
            maxSize = 22.sp, minSize = 16.sp, wrapAtMinimum = true,
        )
    }
}

@Composable
private fun StatsKeypad(
    haptics: Haptics,
    decimal: Char,
    canAdd: Boolean,
    onDigit: (Char) -> Unit,
    onDot: () -> Unit,
    onNegate: () -> Unit,
    onDelete: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val gap = 6.dp
    // Digits on the left; ⌫, ± and a tall Add on the right, like a number pad's Enter.
    Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = modifier.padding(horizontal = gap * 2, vertical = gap)) {
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(3f)) {
            listOf("789", "456", "123").forEach { digits ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(1f)) {
                    digits.forEach { d -> Key(d.toString(), colors.surfaceContainerHigh, colors.onSurface, haptics) { onDigit(d) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(1f)) {
                Key("0", colors.surfaceContainerHigh, colors.onSurface, haptics, weight = 2f) { onDigit('0') }
                Key(decimal.toString(), colors.surfaceContainerHigh, colors.onSurface, haptics, onClick = onDot)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.weight(1f)) {
            Row(Modifier.weight(1f)) { Key("⌫", colors.secondaryContainer, colors.onSecondaryContainer, haptics, onClick = onDelete, icon = true, description = stringResource(Res.string.converter_backspace)) }
            Row(Modifier.weight(1f)) { Key("±", colors.secondaryContainer, colors.onSecondaryContainer, haptics, onClick = onNegate, description = stringResource(Res.string.key_desc_sign)) }
            Row(Modifier.weight(2f)) {
                Key(
                    stringResource(Res.string.stats_add),
                    if (canAdd) colors.primary else colors.surfaceContainerHighest,
                    if (canAdd) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                    haptics,
                    onClick = onAdd,
                    small = true,
                    enabled = canAdd,
                )
            }
        }
    }
}

@Composable
private fun RowScope.Key(
    label: String,
    container: Color,
    content: Color,
    haptics: Haptics,
    weight: Float = 1f,
    icon: Boolean = false,
    small: Boolean = false,
    enabled: Boolean = true,
    description: String = label,
    onClick: () -> Unit,
) {
    KeyCell(primaryEnabled = enabled, container = container, content = content, description = description, haptics = haptics, onClick = onClick, modifier = Modifier.weight(weight).fillMaxHeight()) {
        if (icon) Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        else Text(label, style = TextStyle(fontFamily = GoogleSansFlex, fontSize = if (small) 20.sp else 28.sp, fontWeight = if (small) FontWeight.Medium else FontWeight.Normal), color = content)
    }
}
