package com.bernaferrari.calculator.ui.converter

import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.toDecimalOrNull

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.bernaferrari.calculator.domain.convert.Category
import com.bernaferrari.calculator.domain.convert.MeasureUnit
import com.bernaferrari.calculator.domain.convert.Units
import com.bernaferrari.calculator.domain.math.NumberFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

private fun formatConversion(value: Decimal): String {
    // Keep short terminating conversions exact, including integers entered on the keypad.
    val digits = value.stripTrailingZeros().precision()
    return NumberFormatter.format(value, significantDigits = if (digits <= 15) digits else 12)
}

data class ConverterState(
    val category: Category,
    val top: MeasureUnit,
    val bottom: MeasureUnit,
    /** What the person typed, in the expression language's number format (`.` decimal, `−` sign). */
    val input: String,
    /** True when the top row is the one being typed into. */
    val topActive: Boolean = true,
    /** Unrounded value of a result carried into the input row. Cleared when the user edits it. */
    val carriedInput: String? = null,
    /** Value of the other row before focus switched, so reversing focus needs no second conversion. */
    val carriedOutput: String? = null,
    /** The original pair stays intact so toggling ± twice also restores the reverse conversion. */
    val carriedNegated: Boolean = false,
) {
    internal val inputValue: Decimal?
        get() {
            val original = carriedInput ?: return decimalValue(input)
            val value = decimalValue(original) ?: return null
            return if (carriedNegated) value.negate() else value
        }

    internal val converted: Decimal?
        get() {
            if (!carriedNegated) carriedOutput?.let(::decimalValue)?.let { return it }
            val value = inputValue ?: return null
            val (from, to) = if (topActive) top to bottom else bottom to top
            return Units.convert(value, from, to)
        }

    /** The other row's value, formatted for display; empty while nothing is typed. */
    val output: String get() = result?.text.orEmpty()

    internal val result: ConversionResult?
        get() = converted?.let { value ->
            val text = formatConversion(value)
            ConversionResult(text, decimalValue(text) != value)
        }

    internal val valueForCalculator: String? get() = converted?.let(NumberFormatter::exact)

    val topText: String get() = if (topActive) input else output
    val bottomText: String get() = if (topActive) output else input

    private fun decimalValue(text: String): Decimal? =
        text.replace('−', '-').removeSuffix(".").toDecimalOrNull()
}

internal data class ConversionResult(val text: String, val approximate: Boolean)

class ConverterViewModel(private val saved: SavedStateHandle) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<ConverterState> = _state

    fun onCategory(category: Category) {
        if (category == _state.value.category) return
        val (top, bottom) = Units.defaults(category)
        // The number stays; only what it means changes.
        val current = _state.value
        set(current.copy(category = category, top = top, bottom = bottom, input = current.input.ifEmpty { "1" }, carriedOutput = null))
    }

    fun onUnit(top: Boolean, unit: MeasureUnit) = _state.update {
        when {
            // Picking the unit the other row already shows just swaps them.
            unit == (if (top) it.top else it.bottom) -> it
            unit == (if (top) it.bottom else it.top) -> it.copy(top = it.bottom, bottom = it.top, carriedOutput = null)
            top -> it.copy(top = unit, carriedOutput = null)
            else -> it.copy(bottom = unit, carriedOutput = null)
        }
    }.also { persist() }

    /** Starts from the calculator's number, once per number, so rotating never wipes what was typed. */
    fun seed(value: String) {
        if (saved.get<String>("seed") == value) return
        saved["seed"] = value
        val seed = value.replace('−', '-').toDecimalOrNull() ?: return
        set(_state.value.copy(input = formatConversion(seed), topActive = true, carriedInput = value, carriedOutput = null, carriedNegated = false))
    }

    fun onSwap() = set(_state.value.let { it.copy(top = it.bottom, bottom = it.top, carriedOutput = null) })

    /** Tapping the other row makes it the input, carrying its current value over. */
    fun onActivate(top: Boolean) {
        val s = _state.value
        if (s.topActive == top) return
        val converted = s.converted
        set(s.copy(
            topActive = top,
            input = converted?.let(::formatConversion).orEmpty(),
            carriedInput = converted?.let(NumberFormatter::exact),
            carriedOutput = s.inputValue?.let(NumberFormatter::exact),
            carriedNegated = false,
        ))
    }

    fun onDigit(digit: Char) = edit { input ->
        when {
            'E' in input || 'e' in input -> digit.toString() // an unexpandable exponent can't take more digits; start over
            input == "0" -> digit.toString()
            input == "−0" -> "−$digit"
            input.count { it.isDigit() } >= 15 -> input
            else -> input + digit
        }
    }

    fun onDecimal() = edit { if ('E' in it || 'e' in it) "0." else if ('.' in it) it else if (it.isEmpty() || it == "−") "${it}0." else "$it." }

    fun onDelete() = edit { if ('E' in it || 'e' in it) "" else it.dropLast(1) }

    fun onClear() = edit { "" }

    fun onNegate() {
        val current = _state.value
        val input = if (current.input.startsWith("−")) current.input.drop(1) else "−${current.input}"
        set(current.copy(input = input, carriedNegated = current.carriedInput != null && !current.carriedNegated))
    }

    // Scientific notation is expanded for typing — except huge exponents, whose plain string would be a kilometer of zeros.
    private fun editable(text: String): String =
        if ('E' in text || 'e' in text) {
            val decimal = text.replace('−', '-').toDecimalOrNull()?.stripTrailingZeros()
            if (decimal != null && decimal.scale in -15..15) {
                val plain = decimal.toPlainString()
                if (plain.count { it.isDigit() } <= 15) plain.replace('-', '−') else text
            } else text
        } else text

    private fun edit(change: (String) -> String) {
        val current = _state.value
        val before = editable(current.input)
        val after = change(before)
        if (after != before) set(current.copy(input = after, carriedInput = null, carriedOutput = null, carriedNegated = false))
    }

    private fun set(state: ConverterState) {
        _state.value = state
        persist()
    }

    private fun persist() {
        val s = _state.value
        saved["category"] = s.category.name
        saved["top"] = s.top.id
        saved["bottom"] = s.bottom.id
        saved["input"] = s.input
        saved["topActive"] = s.topActive
        saved["carriedInput"] = s.carriedInput
        saved["carriedOutput"] = s.carriedOutput
        saved["carriedNegated"] = s.carriedNegated
    }

    private fun restore(): ConverterState {
        val category = saved.get<String>("category")?.let { runCatching { Category.valueOf(it) }.getOrNull() } ?: Category.LENGTH
        val (top, bottom) = Units.defaults(category)
        return ConverterState(
            category = category,
            top = saved.get<String>("top")?.let(Units::byId)?.takeIf { it.category == category } ?: top,
            bottom = saved.get<String>("bottom")?.let(Units::byId)?.takeIf { it.category == category } ?: bottom,
            input = saved["input"] ?: "1",
            topActive = saved["topActive"] ?: true,
            carriedInput = saved["carriedInput"],
            carriedOutput = saved["carriedOutput"],
            carriedNegated = saved["carriedNegated"] ?: false,
        )
    }
}
