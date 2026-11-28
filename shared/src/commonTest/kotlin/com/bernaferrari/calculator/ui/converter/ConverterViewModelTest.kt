package com.bernaferrari.calculator.ui.converter

import androidx.lifecycle.SavedStateHandle
import com.bernaferrari.calculator.domain.convert.Category
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

class ConverterViewModelTest {
    private fun vm() = ConverterViewModel(SavedStateHandle())

    @Test fun typesIntoTopAndConvertsToBottom() {
        val vm = vm()
        vm.onClear()
        vm.onDigit('1'); vm.onDigit('0')
        assertEquals("10", vm.state.value.topText)
        assertEquals("6.21371192237", vm.state.value.bottomText) // km → mi
    }

    @Test fun activatingOtherRowCarriesItsValue() {
        val vm = vm()
        vm.onCategory(Category.TEMPERATURE)
        vm.onClear(); vm.onDigit('1'); vm.onDigit('0'); vm.onDigit('0')
        assertEquals("212", vm.state.value.bottomText)
        vm.onActivate(top = false)
        assertEquals("212", vm.state.value.bottomText)
        vm.onDelete()
        assertEquals("21", vm.state.value.bottomText)
        assertEquals("−6.11111111111", vm.state.value.topText)
    }

    @Test fun scientificNotationSeedExpandsWithinReason() {
        val vm = vm()
        vm.seed("2.5E3")
        // Typing into it expands the shorthand, but only once digits are needed.
        vm.onDelete()
        assertEquals("250", vm.state.value.input)
        val small = ConverterViewModel(SavedStateHandle())
        small.seed("1.2E−4")
        small.onDigit('5')
        assertTrue(small.state.value.input.replace("−", "-").removeSuffix("5").toDouble() in 0.0001..0.00013)
    }

    @Test fun hugeExponentsStayInScientificNotation() {
        val vm = vm()
        vm.seed("1E500")
        vm.onDigit('2')
        // 1E500 expanded would be hundreds of zeros; it stays scientific instead.
        assertTrue(vm.state.value.input.length < 40, vm.state.value.input)
    }

    @Test fun negateDecimalAndSwap() {
        val vm = vm()
        vm.onCategory(Category.TEMPERATURE)
        vm.onClear(); vm.onDecimal(); vm.onDigit('5'); vm.onNegate()
        assertEquals("−0.5", vm.state.value.topText)
        vm.onSwap()
        assertEquals("°F", vm.state.value.top.symbol)
    }
}
