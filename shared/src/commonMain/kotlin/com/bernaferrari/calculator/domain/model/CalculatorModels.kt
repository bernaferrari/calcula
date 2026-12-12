package com.bernaferrari.calculator.domain.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlin.time.Clock

@Serializable
data class CalculationHistory(
    val id: Long = 0,
    val expression: String,
    val result: String,
    // Always written: a clock value can never be a reproducible serialization default — the
    // "default" is re-rolled at encode time, so a timestamp minted in the same millisecond would
    // silently vanish from the tape.
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val timestamp: Long = Clock.System.now().toEpochMilliseconds(),
    /** A few words the person added ("rent split"), shown above the calculation. */
    val note: String? = null,
    /** The unrounded operand when the expression continued a previous answer. */
    val answerOperand: String? = null,
    val approximate: Boolean = false,
    /** Captures the evaluated expression for re-opening an unchanged tape entry. */
    val resultOperand: String? = null,
    /** Exact form of the result when it differs from the decimal on the tape. */
    val exactResult: String? = null,
    val angleUnit: AngleUnit? = null,
)

enum class AngleUnit {
    RADIANS,
    DEGREES,
}
