package com.bernaferrari.calculator.ui.programmer

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.key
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ProgrammerViewModel(private val preferences: PreferencesRepository = AppGraph.preferences) : ViewModel() {
    private val _state = MutableStateFlow(ProgState())
    val state: StateFlow<ProgState> = _state

    /** Recent calculations, oldest first, each in the base it was typed in; kept between visits. */
    private val _tape = MutableStateFlow<List<ProgEntry>>(emptyList())
    val tape: StateFlow<List<ProgEntry>> = _tape

    init {
        // Opens as it was left: base, word size, signedness and the tape.
        viewModelScope.launch {
            val prefs = preferences.getUserPreferences().first()
            _state.value = _state.value.copy(base = prefs.programmerBase, word = prefs.programmerWord, signed = prefs.programmerSigned)
            _tape.value = prefs.programmerTape
        }
    }

    fun onKey(key: ProgKey) {
        val before = _state.value
        val next = Programmer.press(before, key)
        _state.value = next
        val expression = next.expression
        if (next.resultShown && !before.resultShown && expression != null) {
            val value = Programmer.value(next) ?: return
            val kept = (_tape.value + ProgEntry(expression, next.base, next.word, value)).takeLast(50)
            _tape.value = kept
            viewModelScope.launch { preferences.update { it.copy(programmerTape = kept) } }
        }
    }

    fun onReuse(entry: ProgEntry) { _state.value = Programmer.withValue(_state.value, entry.value) }

    fun onBase(base: Base) {
        _state.value = Programmer.withBase(_state.value, base)
        viewModelScope.launch { preferences.update { it.copy(programmerBase = base) } }
    }

    fun onFlipBit(bit: Int) { _state.value = Programmer.flipBit(_state.value, bit) }

    fun onSigned(signed: Boolean) {
        _state.value = Programmer.withSigned(_state.value, signed)
        viewModelScope.launch { preferences.update { it.copy(programmerSigned = signed) } }
    }

    fun onShowBits(show: Boolean) {
        viewModelScope.launch { preferences.update { it.copy(programmerShowBits = show) } }
    }

    fun onKeypadScale(scale: Float) {
        viewModelScope.launch { preferences.update { it.copy(programmerKeypadScale = scale) } }
    }

    fun onWord(word: WordSize) {
        _state.value = Programmer.withWord(_state.value, word)
        viewModelScope.launch { preferences.update { it.copy(programmerWord = word) } }
    }
}
