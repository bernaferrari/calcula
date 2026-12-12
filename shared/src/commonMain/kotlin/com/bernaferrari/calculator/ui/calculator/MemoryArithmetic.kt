package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.domain.input.Editor
import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.toDecimalOrNull
import com.bernaferrari.calculator.domain.model.Memory

/** M+ and M− use the latest stored operand, including its hidden precision and label. */
internal object MemoryArithmetic {
    fun accumulate(memories: List<Memory>, value: CalcEngine.Value, subtract: Boolean): List<Memory> {
        val memory = memories.firstOrNull()
        val base = memory?.let {
            Editor(it.value).restoreAnswer(it.operand).answer?.value
                ?: it.value.replace('−', '-').toDecimalOrNull()?.let { decimal -> CalcEngine.Value(decimal) }
                ?: CalcEngine.evaluateOrNull(it.value)?.let { decimal -> CalcEngine.Value(decimal) }
        } ?: CalcEngine.Value(Decimal.ZERO)
        val addend = if (subtract) value.negate() else value
        val sum = if (base.exact && addend.exact) CalcEngine.Value(base.v.add(addend.v))
            else base.add(addend, CalcEngine.MC)
        return listOf(memoryOf(sum, memory?.label)) + memories.drop(1)
    }

    fun memoryOf(value: CalcEngine.Value, label: String? = null): Memory {
        val shortExact = value.exact && value.v.stripTrailingZeros().precision() <= 24
        val text = if (shortExact) NumberFormatter.exact(value.v) else NumberFormatter.format(value.displayValue)
        val operand = if (shortExact) null else Editor.result(text, value).saveAnswer()
        return Memory(text, label, operand)
    }
}
