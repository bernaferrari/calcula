@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.bernaferrari.calculator.ui.library

import androidx.compose.ui.unit.em
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import com.bernaferrari.calculator.domain.input.CalcState
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.input.Editor
import com.bernaferrari.calculator.domain.input.ExpressionEditor
import com.bernaferrari.calculator.domain.input.Key
import com.bernaferrari.calculator.ui.calculator.MainKeypad
import kotlinx.coroutines.delay
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.domain.model.FlickHints
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.AnnotatedString
import com.bernaferrari.calculator.ui.calculator.LocalReduceMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.domain.library.CONSTANTS
import com.bernaferrari.calculator.domain.library.Constant
import com.bernaferrari.calculator.domain.library.ConstantGroup
import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.math.UserFunctions
import com.bernaferrari.calculator.domain.model.Memory
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.FunctionLayer
import com.bernaferrari.calculator.ui.calculator.LayerSwitch
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

enum class LibraryTab { MORE, CONSTANTS, FUNCTIONS, MEMORY }

/**
 * Everything worth keeping at hand, in one sheet: constants of science, functions you wrote,
 * values you kept. Tap one and it lands at the cursor.
 */
@Composable
fun LibrarySheet(
    initialTab: LibraryTab,
    memories: List<Memory>,
    functions: List<UserFunction>,
    formatter: DisplayFormatter,
    haptics: Haptics,
    onInsert: (String) -> Unit,
    onRecallMemory: (Int) -> Unit,
    onStoreMemory: () -> Unit,
    /** Whether there's a number on screen worth keeping. */
    canStore: Boolean = true,
    onDeleteMemory: (Int) -> Unit,
    onRenameMemory: (Int, String) -> Unit,
    onSaveFunction: (UserFunction) -> Unit,
    onDeleteFunction: (String) -> Unit,
    onDismiss: () -> Unit,
    hints: FlickHints = FlickHints.DOTS,
    /** The tabs this screen offers: the graph has no memory, for one. */
    tabs: List<LibraryTab> = LibraryTab.entries,
    moreContent: LazyGridScope.() -> Unit = {},
    onInsertConstant: (Constant) -> Unit = { onInsert(it.value) },
) {
    var tab by remember { mutableStateOf(initialTab) }
    val take: (String) -> Unit = { haptics.tap(); onInsert(it); onDismiss() }
    val reduceMotion = LocalReduceMotion.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
            Tabs(tab, tabs) { haptics.tap(); tab = it }
            AnimatedContent(tab, transitionSpec = {
                if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None else fadeIn() togetherWith fadeOut()
            }, label = "tab", modifier = Modifier.weight(1f)) { current ->
                when (current) {
                    LibraryTab.MORE -> MoreTab(take, moreContent)
                    LibraryTab.CONSTANTS -> ConstantsTab(formatter) {
                        haptics.tap()
                        onInsertConstant(it)
                        onDismiss()
                    }
                    LibraryTab.FUNCTIONS -> FunctionsTab(functions, formatter, haptics, onPick = { take("${it.name}(") }, onSave = onSaveFunction, onDelete = onDeleteFunction, hints = hints)
                    LibraryTab.MEMORY -> MemoryTab(
                        memories, formatter,
                        onRecall = { haptics.tap(); onRecallMemory(it); onDismiss() },
                        onStore = { haptics.confirm(); onStoreMemory() },
                        canStore = canStore,
                        onDelete = onDeleteMemory,
                        onRename = onRenameMemory,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tabs(selected: LibraryTab, tabs: List<LibraryTab>, onSelect: (LibraryTab) -> Unit) {
    val labels = tabs.map { tab ->
        stringResource(
            when (tab) {
                LibraryTab.MORE -> Res.string.library_more
                LibraryTab.CONSTANTS -> Res.string.library_constants
                LibraryTab.FUNCTIONS -> Res.string.library_functions
                LibraryTab.MEMORY -> Res.string.library_memory
            },
        )
    }
    val labelStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val gap = ButtonGroupDefaults.ConnectedSpaceBetween
    val inset = 8.dp
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        val tabWidth = (maxWidth - gap * (tabs.size - 1)) / tabs.size
        val labelWidth = with(LocalDensity.current) { (tabWidth - inset * 2).roundToPx() }
        val compact = labels.any { label ->
            measurer.measure(label, style = labelStyle, maxLines = 1).size.width > labelWidth
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            tabs.forEachIndexed { index, tab ->
                ToggleButton(
                    checked = tab == selected,
                    onCheckedChange = { if (it) onSelect(tab) },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    contentPadding = PaddingValues(horizontal = inset),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    if (compact) {
                        Icon(
                            when (tab) {
                                LibraryTab.MORE -> Icons.Rounded.MoreHoriz
                                LibraryTab.CONSTANTS -> Icons.Rounded.Science
                                LibraryTab.FUNCTIONS -> Icons.Rounded.Functions
                                LibraryTab.MEMORY -> Icons.Rounded.BookmarkBorder
                            },
                            contentDescription = labels[index],
                        )
                    } else {
                        Text(labels[index], style = labelStyle, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FunctionsTab(
    functions: List<UserFunction>,
    formatter: DisplayFormatter,
    haptics: Haptics,
    onPick: (UserFunction) -> Unit,
    onSave: (UserFunction) -> Unit,
    onDelete: (String) -> Unit,
    hints: FlickHints,
) {
    var editing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        if (editing) {
            FunctionEditor(
                functions, formatter, haptics, hints,
                onSave = { haptics.confirm(); onSave(it); editing = false },
                onCancel = { editing = false },
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        } else {
            FilledTonalButton(onClick = { haptics.tap(); editing = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.function_new))
            }
        }
        if (functions.isEmpty() && !editing) {
            Text(
                stringResource(Res.string.functions_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(functions, key = { it.name }) { f ->
                ListItem(
                    trailingContent = {
                        IconButton(onClick = { haptics.tap(); onDelete(f.name) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(Res.string.library_delete))
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onPick(f) },
                ) {
                    Text(
                        "${f.name}(x) = " + formatter.format(f.body, 0, null).text.text,
                        style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 20.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryTab(
    memories: List<Memory>,
    formatter: DisplayFormatter,
    onRecall: (Int) -> Unit,
    onStore: () -> Unit,
    canStore: Boolean,
    onDelete: (Int) -> Unit,
    onRename: (Int, String) -> Unit,
) {
    var renaming by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.padding(top = 8.dp)) {
        FilledTonalButton(onClick = onStore, enabled = canStore, modifier = Modifier.padding(horizontal = 16.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.memory_store))
        }
        if (memories.isEmpty()) {
            Text(
                stringResource(Res.string.memory_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(memories) { i, m ->
                val label = m.label
                ListItem(
                    overlineContent = { Text(label ?: "M${i + 1}") },
                    leadingContent = { Symbol(label?.trim()?.takeIf { it.isNotEmpty() }?.take(1)?.uppercase() ?: "M${i + 1}") },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { renaming = i }) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(Res.string.library_rename)) }
                            IconButton(onClick = { onDelete(i) }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(Res.string.library_delete)) }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onRecall(i) },
                ) { Text(formatter.number(m.value), style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 24.sp)) }
            }
        }
    }
    renaming?.let { index ->
        var label by remember(index) { mutableStateOf(memories.getOrNull(index)?.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(Res.string.library_rename)) },
            text = { OutlinedTextField(value = label, onValueChange = { label = it.take(24) }, singleLine = true, label = { Text(stringResource(Res.string.memory_name)) }) },
            confirmButton = { TextButton(onClick = { onRename(index, label); renaming = null }) { Text(stringResource(Res.string.function_save)) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(Res.string.function_cancel)) } },
        )
    }
}

@Composable
internal fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** The symbol in a soft circle, like an avatar: what you'd see on paper. */
@Composable
internal fun Symbol(text: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Text(
            symbolText(text),
            style = TextStyle(fontFamily = GoogleSansFlex, fontSize = if (text.replace("_", "").length > 2) 13.sp else 18.sp),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

/** `m_e` as m with a small, lowered e. */
fun symbolText(symbol: String): AnnotatedString = buildAnnotatedString {
    val base = symbol.substringBefore('_')
    append(base)
    if ('_' in symbol) withStyle(SpanStyle(fontSize = 0.7.em, baselineShift = BaselineShift.Subscript)) { append(symbol.substringAfter('_')) }
}
