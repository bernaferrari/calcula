@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.bernaferrari.calculator.ui.settings

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.calculator.FlickCatalog
import com.bernaferrari.calculator.ui.calculator.Spec
import com.bernaferrari.calculator.ui.calculator.Tone
import com.bernaferrari.calculator.ui.calculator.tapSlot
import com.bernaferrari.calculator.platform.rememberTextSharer
import com.bernaferrari.calculator.ui.calculator.keypadRows
import com.bernaferrari.calculator.ui.calculator.rememberHaptics
import com.bernaferrari.calculator.ui.calculator.separators
import com.bernaferrari.calculator.ui.calculator.slot
import com.bernaferrari.calculator.ui.calculator.withFlicks
import com.bernaferrari.calculator.ui.containerTransform
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Pick a key, then choose which of its three actions to change.
 */
@Composable
fun CustomizeKeysScreen(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = viewModel { SettingsViewModel() }) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics(enabled = { prefs.hapticFeedback }, sounds = { prefs.soundEnabled })
    val decimal = prefs.decimalSeparator.separators().decimal
    val undoLabel = stringResource(Res.string.key_undo)
    val redoLabel = stringResource(Res.string.key_redo)
    val defaults = remember(decimal, prefs.rpn, undoLabel, redoLabel) { keypadRows(decimal, rpn = prefs.rpn, undo = undoLabel, redo = redoLabel) }
    val resolvedFlicks = remember(prefs.flicks, prefs.functions) { FlickCatalog.resolve(prefs.flicks, prefs.functions) }
    val rows = remember(defaults, resolvedFlicks) { defaults.withFlicks(resolvedFlicks) }
    var selectedKey by remember { mutableStateOf<Pair<Spec, Spec>?>(null) }
    var picking by remember { mutableStateOf<Pair<Spec, Slot>?>(null) }
    var menu by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val share = rememberTextSharer()
    val slots = remember(defaults) { defaults.flatten().flatMap { listOf(it.tapSlot, it.slot(true), it.slot(false)) }.toSet() }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.containerTransform("settings", isScreen = true).fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.statusBarsPadding().padding(horizontal = 4.dp).height(56.dp).fillMaxWidth()) {
                IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.accessibility_back)) }
                Text(stringResource(Res.string.settings_customize_keys), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { haptics.tap(); menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(Res.string.accessibility_more_options)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.customize_export)) },
                            leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                            onClick = { menu = false; share(FlickCatalog.export(prefs.flicks)) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.customize_import)) },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = { menu = false; importing = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.customize_reset)) },
                            leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
                            enabled = prefs.flicks.isNotEmpty(),
                            onClick = { menu = false; haptics.heavy(); viewModel.resetFlicks() },
                        )
                    }
                }
            }
            Text(
                stringResource(Res.string.customize_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val minimumHeight = with(LocalDensity.current) { 68.sp.toDp() }
                val rowHeight = ((maxHeight - 56.dp) / rows.size).coerceIn(72.dp, 90.dp).coerceAtLeast(minimumHeight)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(12.dp),
                ) {
                    rows.forEachIndexed { r, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(rowHeight).fillMaxWidth()) {
                            row.forEachIndexed { c, spec ->
                                val original = defaults[r][c]
                                val customized = listOf(original.tapSlot, original.slot(true), original.slot(false)).any { it in prefs.flicks }
                                KeyTile(
                                    spec = spec,
                                    original = original,
                                    customized = customized,
                                    onClick = { haptics.tap(); selectedKey = original to spec },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedKey?.let { (original, current) ->
        KeyActionsDialog(
            original = original,
            current = current,
            onPick = { slot -> haptics.tap(); selectedKey = null; picking = original to slot },
            onDismiss = { selectedKey = null },
        )
    }

    picking?.let { (spec, which) ->
        val slot = when (which) { Slot.Tap -> spec.tapSlot; Slot.Up -> spec.slot(true); Slot.Down -> spec.slot(false) }
        val defaultLabel = when (which) { Slot.Tap -> spec.label; Slot.Up -> spec.up?.label; Slot.Down -> spec.down?.label }
        FlickPicker(
            title = stringResource(
                which.title,
                spec.label,
            ),
            defaultLabel = defaultLabel,
            keysFirst = which == Slot.Tap,
            current = prefs.flicks[slot],
            functions = FlickCatalog.functions(prefs.functions),
            onPick = { id -> haptics.tap(); viewModel.setFlick(slot, id); picking = null },
            onDismiss = { picking = null },
        )
    }

    if (importing) {
        ImportDialog(
            read = { FlickCatalog.import(it, slots) },
            onImport = { haptics.confirm(); viewModel.setFlicks(it); importing = false },
            onDismiss = { importing = false },
        )
    }
}

internal enum class Slot(val title: StringResource) {
    Tap(Res.string.customize_tap),
    Up(Res.string.customize_flick_up),
    Down(Res.string.customize_flick_down),
}

/** A text field to paste an exported layout into; says so when the text isn't one. */
@Composable
private fun ImportDialog(read: (String) -> Map<String, String>?, onImport: (Map<String, String>) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.customize_import_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; failed = false },
                placeholder = { Text(stringResource(Res.string.customize_import_hint)) },
                isError = failed,
                supportingText = if (failed) ({ Text(stringResource(Res.string.customize_import_failed)) }) else null,
                minLines = 3,
                maxLines = 6,
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { read(text)?.let(onImport) ?: run { failed = true } }, enabled = text.isNotBlank()) {
                Text(stringResource(Res.string.customize_import))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.function_cancel)) } },
    )
}

@Composable
private fun KeyTile(spec: Spec, original: Spec, customized: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val container = when (spec.tone) {
        Tone.Digit -> colors.surfaceContainerHigh
        Tone.Operator -> colors.secondaryContainer
        Tone.Equals -> colors.primary
        Tone.Function -> colors.surfaceContainerHighest
    }
    val content = when (spec.tone) {
        Tone.Operator -> colors.onSecondaryContainer
        Tone.Equals -> colors.onPrimary
        else -> colors.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
        border = if (customized) BorderStroke(2.dp, content.copy(alpha = 0.65f)) else null,
        modifier = modifier,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                if (spec.blank) original.label else spec.label,
                style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 24.sp),
                color = if (spec.blank) content.copy(alpha = 0.6f) else content,
                maxLines = 1,
            )
            spec.up?.let {
                Text("↑ ${it.label}", modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            spec.down?.let {
                Text("↓ ${it.label}", modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun KeyActionsDialog(original: Spec, current: Spec, onPick: (Slot) -> Unit, onDismiss: () -> Unit) {
    val none = stringResource(Res.string.customize_none)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_customize_keys)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Slot.entries.forEach { slot ->
                    val action = when (slot) {
                        Slot.Tap -> current.label.takeUnless { current.blank }
                        Slot.Up -> current.up?.label
                        Slot.Down -> current.down?.label
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(slot.title, original.label)) },
                        supportingContent = { Text(action ?: none) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(role = Role.Button) { onPick(slot) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.function_cancel)) } },
    )
}

@Composable
private fun FlickPicker(
    title: String,
    defaultLabel: String?,
    keysFirst: Boolean,
    current: String?,
    functions: List<Pair<String, com.bernaferrari.calculator.ui.calculator.CustomFlick>>,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = current == null,
                    onClick = { onPick(null) },
                    label = { Text(stringResource(Res.string.customize_default, defaultLabel ?: "—")) },
                )
                FilterChip(selected = current == FlickCatalog.NONE, onClick = { onPick(FlickCatalog.NONE) }, label = { Text(stringResource(Res.string.customize_none)) })
            }
            // A key's tap most likely wants another key; a flick, a function.
            if (keysFirst) Section(stringResource(Res.string.customize_basics), FlickCatalog.basics, current, onPick)
            Section(stringResource(Res.string.customize_builtin), FlickCatalog.builtIn, current, onPick)
            if (!keysFirst) Section(stringResource(Res.string.customize_basics), FlickCatalog.basics, current, onPick)
            Section(stringResource(Res.string.library_constants), FlickCatalog.constants(), current, onPick)
            if (functions.isNotEmpty()) Section(stringResource(Res.string.library_functions), functions, current, onPick)
        }
    }
}

@Composable
private fun Section(title: String, items: List<Pair<String, com.bernaferrari.calculator.ui.calculator.CustomFlick>>, current: String?, onPick: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (id, flick) ->
            FilterChip(selected = id == current, onClick = { onPick(id) }, label = { Text(flick.label, style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 15.sp)) })
        }
    }
}
