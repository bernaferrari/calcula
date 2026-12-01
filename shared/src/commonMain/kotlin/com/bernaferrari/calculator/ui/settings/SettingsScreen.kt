package com.bernaferrari.calculator.ui.settings
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import com.bernaferrari.calculator.domain.model.PinnedTool

import kotlinx.coroutines.CoroutineScope
import com.bernaferrari.calculator.ui.topBarInset
import com.bernaferrari.calculator.ui.TopBar
import kotlinx.coroutines.flow.StateFlow
import com.bernaferrari.calculator.domain.model.Notation
import com.bernaferrari.calculator.ui.theme.hasStyles
import com.bernaferrari.calculator.domain.model.ColorStyle
import com.bernaferrari.calculator.domain.model.hints
import com.bernaferrari.calculator.domain.model.FlickHints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.APP_VERSION
import com.bernaferrari.calculator.domain.model.AppPalette
import com.bernaferrari.calculator.ui.calculator.separators
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.math.MathContext
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.ui.theme.orDefault
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.containerTransform
import com.bernaferrari.calculator.ui.fadeBottomEdge
import com.bernaferrari.calculator.domain.model.AUTO_DECIMALS
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.domain.model.DecimalSeparator
import com.bernaferrari.calculator.domain.model.ThemeMode
import com.bernaferrari.calculator.domain.model.UserPreferences
import com.bernaferrari.calculator.domain.repository.CalculatorRepository
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: PreferencesRepository = AppGraph.preferences,
    private val history: CalculatorRepository = AppGraph.history,
    private val persistenceScope: CoroutineScope = AppGraph.persistenceScope,
) : ViewModel() {
    val prefs = preferences.getUserPreferences()
        // Starts from what's saved, not the defaults, so nothing animates from a default color on open.
        .let { it.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), (it as? StateFlow<UserPreferences>)?.value ?: UserPreferences()) }

    private fun save(block: suspend PreferencesRepository.() -> Unit) = persistenceScope.launch { preferences.block() }

    fun setTheme(mode: ThemeMode) = save { updateThemeMode(mode) }
    fun setPalette(palette: AppPalette) = save { updatePalette(palette) }
    fun setColorStyle(style: ColorStyle) = save { updateColorStyle(style) }
    fun setGraphKeypadScale(scale: Float) = save { updateGraphKeypadScale(scale) }
    fun saveFunction(function: UserFunction) = save { update { p -> p.copy(functions = p.functions.filter { it.name != function.name } + function) } }
    fun deleteFunction(name: String) = save { update { p -> p.copy(functions = p.functions.filter { it.name != name }) } }
    fun setAngleUnit(unit: AngleUnit) = save { updateAngleUnit(unit) }
    fun setDecimalPlaces(places: Int) = save { updateDecimalPlaces(places) }
    fun setDecimalSeparator(separator: DecimalSeparator) = save { updateDecimalSeparator(separator) }
    fun setShowHistory(enabled: Boolean) = save { updateShowHistory(enabled) }
    fun setFlickHints(hints: FlickHints?) = save { updateFlickHints(hints) }
    fun setHaptics(enabled: Boolean) = save { updateHapticFeedback(enabled) }
    fun setSounds(enabled: Boolean) = save { updateSoundEnabled(enabled) }
    fun setReduceMotion(enabled: Boolean) = save { updateReduceMotion(enabled) }
    fun setMemoryKeys(enabled: Boolean) = save { update { it.copy(memoryKeys = enabled) } }
    fun setPinnedTool(tool: PinnedTool?) = save { update { it.copy(pinnedTool = tool) } }
    fun setRpn(enabled: Boolean) = save { update { it.copy(rpn = enabled) } }
    fun setNotation(notation: Notation) = save { update { it.copy(notation = notation) } }
    /** [id] from [com.bernaferrari.calculator.ui.calculator.FlickCatalog], or null for the shipped flick. */
    fun setFlick(slot: String, id: String?) = save { update { p -> p.copy(flicks = if (id == null) p.flicks - slot else p.flicks + (slot to id)) } }
    fun resetFlicks() = save { update { it.copy(flicks = emptyMap()) } }
    /** Replaces every key and flick choice at once, from an imported layout. */
    fun setFlicks(ids: Map<String, String>) = save { update { it.copy(flicks = ids) } }
    fun clearHistory() = persistenceScope.launch { history.clearAllHistory() }
}

private val DecimalChoices = listOf(AUTO_DECIMALS, 2, 4, 6, 10)

/**
 * The sum on the Numbers card's display. Its answer, 66,666.666…, has digits to group, decimals to
 * round, and an exponent (4) that scientific and engineering notation write differently.
 */
private const val SampleDividend = "200000"
private val SampleQuotient = Decimal(SampleDividend).divide(Decimal(3), MathContext(40))

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCustomizeKeys: () -> Unit = {},
    onOpenUsage: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel { SettingsViewModel() },
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    var gestureHelp by remember { mutableStateOf(false) }
    if (gestureHelp) com.bernaferrari.calculator.ui.calculator.GestureHelpDialog { gestureHelp = false }
    var confirmClear by remember { mutableStateOf(false) }
    var choosePinnedTool by rememberSaveable { mutableStateOf(false) }
    if (choosePinnedTool) {
        PinnedToolDialog(prefs.pinnedTool, onDismiss = { choosePinnedTool = false }) {
            viewModel.setPinnedTool(it)
            choosePinnedTool = false
        }
    }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.containerTransform("settings", isScreen = true).fillMaxSize()) {
      CompositionLocalProvider(LocalSettingsHaptics provides prefs.hapticFeedback) {
      Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
        // On wide screens the list keeps a readable width, centred.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        TopBar {
            IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.accessibility_back)) }
            Text(stringResource(Res.string.settings_title), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().fadeBottomEdge(bottomInset + 12.dp),
            contentPadding = PaddingValues(top = topBarInset(), bottom = bottomInset + 32.dp),
        ) {
            item(key = "appearance") {
                val palette = prefs.palette.orDefault()
                SettingsSection(
                    stringResource(Res.string.settings_appearance),
                    listOfNotNull(
                        { p ->
                            ButtonGroupRow(
                                p,
                                listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK), if (prefs.themeMode == ThemeMode.MATERIAL_YOU) ThemeMode.SYSTEM else prefs.themeMode,
                                label = {
                                    stringResource(
                                        when (it) {
                                            ThemeMode.LIGHT -> Res.string.theme_light
                                            ThemeMode.DARK -> Res.string.theme_dark
                                            else -> Res.string.theme_system
                                        },
                                    )
                                },
                                icon = {
                                    when (it) {
                                        ThemeMode.LIGHT -> Icons.Outlined.LightMode
                                        ThemeMode.DARK -> Icons.Outlined.DarkMode
                                        else -> Icons.Outlined.BrightnessAuto
                                    }
                                },
                                onSelect = viewModel::setTheme,
                            )
                        },
                        { p -> PaletteRow(p, palette, label = { stringResource(it.title()) }, onSelect = viewModel::setPalette) },
                        if (!palette.hasStyles()) null else { p ->
                            StyleRow(p, palette, prefs.colorStyle, label = { stringResource(it.title()) }, onSelect = viewModel::setColorStyle)
                        },
                    ),
                )
            }

            // Three short groups, and every setting shows what it does: the options are pictures of
            // their own effect, so nobody has to go back to the keypad to see what changed.
            item(key = "calculator") {
                SettingsSection(
                    stringResource(Res.string.settings_calculator),
                    listOf(
                        { p ->
                            PictureChoiceRow(
                                p, stringResource(Res.string.settings_angle_unit),
                                listOf(AngleUnit.DEGREES, AngleUnit.RADIANS), prefs.angleUnit,
                                label = { stringResource(if (it == AngleUnit.DEGREES) Res.string.settings_degrees else Res.string.settings_radians) },
                                onSelect = viewModel::setAngleUnit,
                            ) { AnglePicture(radians = it == AngleUnit.RADIANS) }
                        },
                        { p ->
                            PictureChoiceRow(
                                p, stringResource(Res.string.settings_entry),
                                listOf(false, true), prefs.rpn,
                                label = { stringResource(if (it) Res.string.settings_entry_rpn else Res.string.settings_entry_algebraic) },
                                onSelect = viewModel::setRpn,
                                subtitle = stringResource(if (prefs.rpn) Res.string.settings_entry_rpn_summary else Res.string.settings_entry_algebraic_summary),
                            ) { EntryPicture(rpn = it) }
                        },
                        { p ->
                            SwitchRow(p, stringResource(Res.string.settings_show_tape), stringResource(Res.string.settings_show_tape_description), prefs.showHistory, viewModel::setShowHistory) {
                                TapeThumbnail(prefs.showHistory)
                            }
                        },
                    ),
                )
            }

            item(key = "numbers") {
                SettingsSection(
                    stringResource(Res.string.settings_numbers),
                    listOf(
                        { p ->
                            val formatter = DisplayFormatter(prefs.decimalSeparator.separators())
                            NumberFormatRow(
                                p,
                                expression = formatter.number(SampleDividend) + " ÷ 3",
                                result = formatter.number(Calculator.formatResult(SampleQuotient, prefs.decimalPlaces, prefs.notation)),
                            ) {
                                LabeledChoice(
                                    stringResource(Res.string.settings_decimal_places),
                                    DecimalChoices, if (prefs.decimalPlaces in DecimalChoices) prefs.decimalPlaces else AUTO_DECIMALS,
                                    label = { if (it == AUTO_DECIMALS) stringResource(Res.string.settings_decimals_full) else it.toString() },
                                    onSelect = viewModel::setDecimalPlaces,
                                )
                                LabeledChoice(
                                    stringResource(Res.string.settings_notation),
                                    Notation.entries.toList(), prefs.notation,
                                    label = {
                                        stringResource(
                                            when (it) {
                                                Notation.NORMAL -> Res.string.settings_notation_normal
                                                Notation.SCIENTIFIC -> Res.string.settings_notation_sci
                                                Notation.ENGINEERING -> Res.string.settings_notation_eng
                                            },
                                        )
                                    },
                                    onSelect = viewModel::setNotation,
                                )
                                LabeledChoice(
                                    stringResource(Res.string.settings_decimal_separator),
                                    DecimalSeparator.entries.toList(), prefs.decimalSeparator,
                                    label = {
                                        when (it) {
                                            DecimalSeparator.AUTO -> stringResource(Res.string.settings_separator_region)
                                            DecimalSeparator.DOT -> "1,234.5"
                                            DecimalSeparator.COMMA -> "1.234,5"
                                        }
                                    },
                                    onSelect = viewModel::setDecimalSeparator,
                                )
                            }
                        },
                    ),
                )
            }

            item(key = "keypad") {
                SettingsSection(
                    stringResource(Res.string.settings_keypad),
                    listOf(
                        { p ->
                            PictureChoiceRow(
                                p, stringResource(Res.string.settings_flick_hints),
                                FlickHints.entries, prefs.hints,
                                label = {
                                    stringResource(
                                        when (it) {
                                            FlickHints.LABELS -> Res.string.settings_flick_labels
                                            FlickHints.HALF -> Res.string.settings_flick_half
                                            FlickHints.DOTS -> Res.string.settings_flick_dots_option
                                            FlickHints.NONE -> Res.string.settings_flick_none
                                        },
                                    )
                                },
                                onSelect = viewModel::setFlickHints,
                                pictureHeight = 60.dp,
                            ) { HintPicture(it) }
                        },
                        { p ->
                            SwitchRow(p, stringResource(Res.string.settings_memory_keys), stringResource(Res.string.settings_memory_keys_summary), prefs.memoryKeys, viewModel::setMemoryKeys) {
                                MemoryThumbnail(prefs.memoryKeys)
                            }
                        },
                        { p ->
                            ActionRow(p, stringResource(Res.string.settings_customize_keys), stringResource(Res.string.settings_customize_keys_summary), onClick = onOpenCustomizeKeys) {
                                KeysThumbnail()
                            }
                        },
                    ),
                )
            }

            item(key = "feedback") {
                SettingsSection(
                    stringResource(Res.string.settings_feedback),
                    listOf(
                        { p -> SwitchRow(p, stringResource(Res.string.settings_haptics), stringResource(Res.string.settings_haptics_description), prefs.hapticFeedback, viewModel::setHaptics) },
                        { p -> SwitchRow(p, stringResource(Res.string.settings_sounds), stringResource(Res.string.settings_sounds_description), prefs.soundEnabled, viewModel::setSounds) },
                        { p -> SwitchRow(p, stringResource(Res.string.settings_reduce_motion), stringResource(Res.string.settings_reduce_motion_description), prefs.reduceMotion, viewModel::setReduceMotion) },
                    ),
                )
            }

            item(key = "more") {
                SettingsSection(
                    stringResource(Res.string.settings_more),
                    listOf(
                        { p -> ActionRow(p, stringResource(Res.string.settings_pinned_tool), pinnedToolLabel(prefs.pinnedTool),
                            onClick = { choosePinnedTool = true }) },
                        { p -> ActionRow(p, stringResource(Res.string.gesture_help_title), onClick = { gestureHelp = true }) },
                        { p -> ActionRow(p, stringResource(Res.string.menu_usage), stringResource(Res.string.usage_settings_summary), onClick = onOpenUsage) },
                        { p -> ActionRow(p, stringResource(Res.string.settings_clear_history), destructive = true, showChevron = false, onClick = { confirmClear = true }) },
                    ),
                )
            }

            item(key = "about") {
                SettingsSection(
                    stringResource(Res.string.settings_about),
                    listOf(
                        { p ->
                            ActionRow(
                                p, stringResource(Res.string.about_row),
                                subtitle = stringResource(Res.string.settings_version, APP_VERSION),
                                onClick = onOpenAbout,
                                modifier = Modifier.containerTransform("about"),
                            )
                        },
                    ),
                )
            }
        }
        }
      }
      }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(Res.string.settings_clear_history_title)) },
            text = { Text(stringResource(Res.string.settings_clear_history_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearHistory(); confirmClear = false }) {
                    Text(stringResource(Res.string.history_clear), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** What a style looks like, for screen readers; the screen itself shows only the swatches. */
private fun ColorStyle.title(): StringResource = when (this) {
    ColorStyle.TONAL_SPOT -> Res.string.style_balanced
    ColorStyle.NEUTRAL -> Res.string.style_muted
    ColorStyle.VIBRANT -> Res.string.style_vivid
    ColorStyle.EXPRESSIVE -> Res.string.style_playful
}

/** A palette's name in the person's language. */
internal fun AppPalette.title(): StringResource = when (this) {
    AppPalette.WALLPAPER -> Res.string.palette_wallpaper
    AppPalette.INDIGO -> Res.string.palette_indigo
    AppPalette.BLUE -> Res.string.palette_blue
    AppPalette.TEAL -> Res.string.palette_teal
    AppPalette.GREEN -> Res.string.palette_green
    AppPalette.AMBER -> Res.string.palette_amber
    AppPalette.ORANGE -> Res.string.palette_orange
    AppPalette.PINK -> Res.string.palette_pink
    AppPalette.PURPLE -> Res.string.palette_purple
    AppPalette.GRAPHITE -> Res.string.palette_graphite
}

@Composable
private fun pinnedToolLabel(tool: PinnedTool?): String = stringResource(
    when (tool) {
        null -> Res.string.settings_default_tools
        PinnedTool.GRAPH -> Res.string.graph_title
        PinnedTool.CONVERTER -> Res.string.menu_unit_converter
        PinnedTool.PROGRAMMER -> Res.string.menu_programmer
        PinnedTool.LIBRARY -> Res.string.menu_library
        PinnedTool.STATISTICS -> Res.string.menu_statistics
    },
)

@Composable
private fun PinnedToolDialog(selected: PinnedTool?, onDismiss: () -> Unit, onSelect: (PinnedTool?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_pinned_tool)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                val choices = listOf<PinnedTool?>(null) + PinnedTool.entries
                for (tool in choices) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected == tool, role = Role.RadioButton, onClick = { onSelect(tool) })
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected == tool, onClick = null)
                        Text(pinnedToolLabel(tool), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
