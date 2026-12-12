package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.domain.input.CalcState
import com.bernaferrari.calculator.domain.input.Key
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A cursor move alone does not create a step. Two identical labels can hold different values. */
internal class EditHistory {
    private val past = ArrayDeque<CalcState>()
    private val future = ArrayDeque<CalcState>()
    private val disabled = MutableStateFlow(setOf(Key.UNDO, Key.REDO))
    val disabledKeys = disabled.asStateFlow()

    fun record(current: CalcState, next: CalcState) {
        if (current.resultShown == next.resultShown && current.editor.copy(cursor = next.editor.cursor) == next.editor) return
        past.addLast(current)
        if (past.size > 100) past.removeFirst()
        future.clear()
        publish()
    }

    fun undo(current: CalcState): CalcState? = move(current, past, future)
    fun redo(current: CalcState): CalcState? = move(current, future, past)

    private fun move(current: CalcState, from: ArrayDeque<CalcState>, to: ArrayDeque<CalcState>): CalcState? {
        val destination = from.removeLastOrNull() ?: return null
        to.addLast(current)
        publish()
        return destination
    }

    private fun publish() {
        disabled.value = buildSet {
            if (past.isEmpty()) add(Key.UNDO)
            if (future.isEmpty()) add(Key.REDO)
        }
    }
}
