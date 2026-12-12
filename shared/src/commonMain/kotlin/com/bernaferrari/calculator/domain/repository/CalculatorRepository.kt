package com.bernaferrari.calculator.domain.repository

import com.bernaferrari.calculator.domain.model.CalculationHistory
import kotlinx.coroutines.flow.Flow

interface CalculatorRepository {
    fun getAllHistory(): Flow<List<CalculationHistory>>

    fun getRecentHistory(limit: Int = 50): Flow<List<CalculationHistory>>

    suspend fun insertCalculation(calculation: CalculationHistory)

    suspend fun updateNote(id: Long, note: String?)

    suspend fun deleteCalculation(calculation: CalculationHistory): CalculationHistory?

    /** Returns exactly the rows removed under the write lock, newest first. */
    suspend fun clearAllHistory(): List<CalculationHistory>

    suspend fun restoreHistory(removed: List<CalculationHistory>)

    suspend fun deleteOldHistory(cutoffTime: Long)

    suspend fun getHistoryCount(): Int
}
