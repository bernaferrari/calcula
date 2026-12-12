package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.domain.model.CalculationHistory
import com.bernaferrari.calculator.domain.repository.CalculatorRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Acquire the repository lock in tap order, even if the screen closes before IO finishes. */
internal class HistoryActions(private val repository: CalculatorRepository, private val scope: CoroutineScope) {
    private val deletions = MutableSharedFlow<List<CalculationHistory>>(extraBufferCapacity = 4)
    val removed = deletions.asSharedFlow()

    private fun write(block: suspend CalculatorRepository.() -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { repository.block() }
    }

    fun record(entry: CalculationHistory) = write { insertCalculation(entry) }

    fun note(entry: CalculationHistory, text: String) = write {
        updateNote(entry.id, text.trim().ifEmpty { null })
    }

    fun delete(entry: CalculationHistory) = write {
        deleteCalculation(entry)?.let { deletions.emit(listOf(it)) }
    }

    fun clear() = write {
        val rows = clearAllHistory()
        if (rows.isNotEmpty()) deletions.emit(rows)
    }

    fun restore(rows: List<CalculationHistory>) = write { restoreHistory(rows) }
}
