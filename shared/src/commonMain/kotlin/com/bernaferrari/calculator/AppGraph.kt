package com.bernaferrari.calculator

import com.bernaferrari.calculator.data.GraphStore
import com.bernaferrari.calculator.data.StoredGraphStore
import com.bernaferrari.calculator.data.StoredHistoryRepository
import com.bernaferrari.calculator.data.StoredPreferencesRepository
import com.bernaferrari.calculator.domain.repository.CalculatorRepository
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.platform.keyValueStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The app's few long-lived objects, created on first use. */
object AppGraph {
    private val store by lazy { keyValueStore() }

    /** Outlives any screen's view model, so a write started as a screen closes still lands. */
    val persistenceScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })
    }
    val preferences: PreferencesRepository by lazy { StoredPreferencesRepository(store, Dispatchers.Default) }
    val history: CalculatorRepository by lazy { StoredHistoryRepository(store, Dispatchers.Default) }
    val graph: GraphStore by lazy { StoredGraphStore(store) }
}

/** Shown in Settings → About. Keep in step with the Android versionName and the iOS bundle version. */
const val APP_VERSION = "1.0"
