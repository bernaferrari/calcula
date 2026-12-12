package com.bernaferrari.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.bernaferrari.calculator.resources.Res
import com.bernaferrari.calculator.resources.storage_warning
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.calculator.ui.calculator.LocalReduceMotion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bernaferrari.calculator.ui.AppNavigation
import com.bernaferrari.calculator.ui.theme.CalculatorTheme
import com.bernaferrari.calculator.ui.theme.ThemeViewModel

/** The whole app, the same on Android, iOS and the web. */
@Composable
fun App() {
    val theme: ThemeViewModel = viewModel { ThemeViewModel() }
    val reduceMotion by theme.reduceMotion.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        CalculatorTheme(
            darkTheme = theme.shouldUseDarkTheme(),
            palette = theme.palette(),
            colorStyle = theme.colorStyle(),
        ) {
            // Every screen lays itself out for the window it gets: phone, phone on its side, tablet,
            // unfolded foldable or desktop browser.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                AppNavigation(Modifier.fillMaxSize())
                val failed by AppGraph.storageWarning.collectAsStateWithLifecycle()
                if (failed) {
                    val host = remember { SnackbarHostState() }
                    val message = stringResource(Res.string.storage_warning)
                    LaunchedEffect(message) {
                        host.showSnackbar(message, withDismissAction = true, duration = SnackbarDuration.Indefinite)
                    }
                    SnackbarHost(host, Modifier.align(Alignment.TopCenter).safeDrawingPadding())
                }
            }
        }
    }
}
