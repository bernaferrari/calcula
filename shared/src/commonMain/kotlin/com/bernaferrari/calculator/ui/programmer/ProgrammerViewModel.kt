package com.bernaferrari.calculator.ui.programmer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.domain.programmer.Base
import com.bernaferrari.calculator.domain.programmer.ProgEntry
import com.bernaferrari.calculator.domain.programmer.ProgKey
import com.bernaferrari.calculator.domain.programmer.ProgState
import com.bernaferrari.calculator.domain.programmer.Programmer
import com.bernaferrari.calculator.domain.programmer.WordSize
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ProgrammerViewModel(
    private val preferences: PreferencesRepository = AppGraph.preferences,
    private val persistenceScope: CoroutineScope = AppGraph.persistenceScope,
) : ViewModel() {
    // Fields the person touched before the stored ones arrive win over the stored ones.
    private var dirtyBase = false
    private var dirtyWord = false
    private var dirtySigned = false
    private var dirtyTape = false
    private val _state = MutableStateFlow(ProgState())
    val state: StateFlow<ProgState> = _state

    /** Recent calculations, oldest first, each in the base it was typed in; kept between visits. */
    private val _tape = MutableStateFlow<List<ProgEntry>>(emptyList())
    val tape: StateFlow<List<ProgEntry>> = _tape

    init {
        // Opens as it was left: base, word size, signedness and the tape.
        viewModelScope.launch {
            val prefs = preferences.getUserPreferences().first()
            _state.value = _state.value.copy(
                base = if (dirtyBase) _state.value.base else prefs.programmerBase,
                word = if (dirtyWord) _state.value.word else prefs.programmerWord,
                signed = if (dirtySigned) _state.value.signed else prefs.programmerSigned,
            )
            // Anything calculated before the load lands belongs after what was stored.
            if (!dirtyTape) _tape.value = prefs.programmerTape
            else _tape.value = (prefs.programmerTape + _tape.value).takeLast(50)
        }
    }

    fun onKey(key: ProgKey) {
        val before = _state.value
        val next = Programmer.press(before, key)
        _state.value = next
        val expression = next.expression
        if (next.resultShown && !before.resultShown && expression != null) {
            val value = Programmer.value(next) ?: return
            dirtyTape = true
            val kept = (_tape.value + ProgEntry(expression, next.base, next.word, value, next.signed)).takeLast(50)
            _tape.value = kept
            persistenceScope.launch { preferences.update { it.copy(programmerTape = kept) } }
        }
    }

    fun onReuse(entry: ProgEntry) { _state.value = entry.recallInto(_state.value) }

    fun onBase(base: Base) {
        dirtyBase = true
        _state.value = Programmer.withBase(_state.value, base)
        persistenceScope.launch { preferences.update { it.copy(programmerBase = base) } }
    }

    fun onFlipBit(bit: Int) { _state.value = Programmer.flipBit(_state.value, bit) }

    fun onSigned(signed: Boolean) {
        dirtySigned = true
        _state.value = Programmer.withSigned(_state.value, signed)
        persistenceScope.launch { preferences.update { it.copy(programmerSigned = signed) } }
    }

    fun onShowBits(show: Boolean) {
        persistenceScope.launch { preferences.update { it.copy(programmerShowBits = show) } }
    }

    fun onKeypadScale(scale: Float) {
        persistenceScope.launch { preferences.update { it.copy(programmerKeypadScale = scale) } }
    }

    fun onWord(word: WordSize) {
        dirtyWord = true
        _state.value = Programmer.withWord(_state.value, word)
        persistenceScope.launch { preferences.update { it.copy(programmerWord = word) } }
    }
}
