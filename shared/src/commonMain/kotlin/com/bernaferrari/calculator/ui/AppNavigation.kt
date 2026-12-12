package com.bernaferrari.calculator.ui

import com.bernaferrari.calculator.ui.usage.UsageScreen
import com.bernaferrari.calculator.ui.stats.StatisticsScreen
import com.bernaferrari.calculator.ui.settings.CustomizeKeysScreen
import com.bernaferrari.calculator.ui.programmer.ProgrammerScreen
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.bernaferrari.calculator.ui.about.AboutScreen
import com.bernaferrari.calculator.ui.calculator.CalculatorScreen
import com.bernaferrari.calculator.ui.graph.GraphScreen
import com.bernaferrari.calculator.ui.converter.ConverterScreen
import com.bernaferrari.calculator.ui.settings.SettingsScreen

/** Dismiss the active tool before the surrounding navigation stack consumes Back. */
@Composable
internal fun ToolBackHandler(enabled: Boolean = true, dismiss: () -> Unit) {
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = dismiss,
    )
}

/** The app's places. The calculator is always at the bottom of the stack. */
enum class Screen { Calculator, Settings, Converter, About, Graph, Programmer, CustomizeKeys, Statistics, Usage }

/**
 * Navigation 3 with a shared-transition scope, so the tool row's icons can grow into the screens
 * they open (an M3 container transform) and shrink back on back, predictive back included.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val reduceMotion = com.bernaferrari.calculator.ui.calculator.LocalReduceMotion.current
    val backStack = rememberSaveable(
        saver = listSaver(save = { stack -> stack.map { it.name } }, restore = { names -> mutableStateListOf(*names.mapNotNull { runCatching { Screen.valueOf(it) }.getOrNull() }.ifEmpty { listOf(Screen.Calculator) }.toTypedArray()) }),
    ) { mutableStateListOf(Screen.Calculator) }
    val open: (Screen) -> Unit = { screen -> if (backStack.lastOrNull() != screen) backStack.add(screen) }
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    // The calculator hands its current number to the converter, and the converter hands one back.
    var converterSeed by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingInsert by rememberSaveable { mutableStateOf<String?>(null) }
    var replaceWithConversion by rememberSaveable { mutableStateOf(false) }

    SharedTransitionLayout(modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavDisplay(
                backStack = backStack,
                onBack = back,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                sharedTransitionScope = this,
                // The container transform carries the movement; the screens themselves only cross-fade.
                // The screen underneath stays put while the container grows over it (and back).
                transitionSpec = { if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(120)) togetherWith ExitTransition.KeepUntilTransitionsFinished },
                popTransitionSpec = { if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None else EnterTransition.None togetherWith fadeOut(tween(200, delayMillis = 120)) },
                predictivePopTransitionSpec = { if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith (fadeOut(tween(220)) + scaleOut(targetScale = 0.9f)) },
                entryProvider = entryProvider {
                    entry<Screen>(Screen.Calculator) {
                        CalculatorScreen(
                            initialExpression = "",
                            onOpenSettings = { open(Screen.Settings) },
                            onOpenConverter = { seed -> converterSeed = seed; open(Screen.Converter) },
                            onOpenGraph = { open(Screen.Graph) },
                            onOpenProgrammer = { open(Screen.Programmer) },
                            onOpenStatistics = { open(Screen.Statistics) },
                            pendingInsert = pendingInsert,
                            replaceWithConversion = replaceWithConversion,
                            onInsertConsumed = {
                                pendingInsert = null
                                replaceWithConversion = false
                            },
                        )
                    }
                    entry<Screen>(Screen.Settings) {
                        SettingsScreen(
                            onNavigateBack = back,
                            onOpenAbout = { open(Screen.About) },
                            onOpenCustomizeKeys = { open(Screen.CustomizeKeys) },
                            onOpenUsage = { open(Screen.Usage) },
                        )
                    }
                    entry<Screen>(Screen.Graph) {
                        GraphScreen(onNavigateBack = back)
                    }
                    entry<Screen>(Screen.Usage) {
                        UsageScreen(onNavigateBack = back)
                    }
                    entry<Screen>(Screen.Statistics) {
                        StatisticsScreen(onNavigateBack = back, onUse = { value -> pendingInsert = value; back() })
                    }
                    entry<Screen>(Screen.CustomizeKeys) {
                        CustomizeKeysScreen(onNavigateBack = back)
                    }
                    entry<Screen>(Screen.Programmer) {
                        ProgrammerScreen(onNavigateBack = back)
                    }
                    entry<Screen>(Screen.About) {
                        AboutScreen(onNavigateBack = back)
                    }
                    entry<Screen>(Screen.Converter) {
                        ConverterScreen(
                            seed = converterSeed,
                            onNavigateBack = back,
                            onUse = { value ->
                                replaceWithConversion = converterSeed != null
                                pendingInsert = value
                                back()
                            },
                        )
                    }
                },
            )
        }
    }
}
