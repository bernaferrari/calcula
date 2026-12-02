package com.bernaferrari.calculator.ui.converter

import androidx.lifecycle.SavedStateHandle
import com.bernaferrari.calculator.domain.convert.Category
import com.bernaferrari.calculator.domain.convert.Units
import com.bernaferrari.calculator.domain.math.Decimal
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

class ConverterViewModelTest {
    private fun vm() = ConverterViewModel(SavedStateHandle())

    @Test fun changingSignTwicePreservesTheFullSeed() {
        val vm = vm()
        vm.seed("1234567890123456")
        val before = vm.state.value.valueForCalculator
        vm.onNegate()
        assertEquals(Decimal("-1234567890123456"), vm.state.value.inputValue)
        vm.onNegate()
        assertEquals(before, vm.state.value.valueForCalculator)
    }

    @Test fun changingTheSignOfAConvertedRowKeepsTheOriginalPairAcrossRestore() {
        val saved = SavedStateHandle()
        val vm = ConverterViewModel(saved)
        vm.seed("1")
        vm.onActivate(top = false)
        vm.onNegate()
        assertTrue(vm.state.value.inputValue!!.signum() < 0)
        val restored = ConverterViewModel(saved)
        assertEquals(vm.state.value.inputValue, restored.state.value.inputValue)
        restored.onNegate()
        assertEquals("1", restored.state.value.valueForCalculator)
    }

    @Test fun freezingPointIsExactWhenSentToCalculator() {
        val vm = vm()
        vm.onCategory(Category.TEMPERATURE)
        vm.seed("0")
        assertEquals(ConversionResult("32", false), vm.state.value.result)
        assertEquals("32", vm.state.value.valueForCalculator)
    }

    @Test fun typesIntoTopAndConvertsToBottom() {
        val vm = vm()
        vm.onClear()
        vm.onDigit('1'); vm.onDigit('0')
        assertEquals("10", vm.state.value.topText)
        assertEquals("6.21371192237", vm.state.value.bottomText) // km → mi
    }

    @Test fun returnToCalculatorKeepsDigitsBeyondTheDisplayedConversion() {
        val vm = vm()
        vm.onUnit(top = true, unit = Units.byId("in")!!)
        vm.onUnit(top = false, unit = Units.byId("cm")!!)
        vm.seed("123456789012345")
        assertEquals("313580244091000", vm.state.value.output)
        assertEquals("313580244091356.3", vm.state.value.valueForCalculator)
        assertTrue(vm.state.value.result?.approximate == true)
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

    @Test fun switchingRowsKeepsDigitsBeyondTheRoundedResultAcrossRestore() {
        val saved = SavedStateHandle()
        val vm = ConverterViewModel(saved)
        vm.onCategory(Category.DATA)
        vm.onUnit(top = true, unit = Units.byId("B")!!)
        vm.onUnit(top = false, unit = Units.byId("TB")!!)
        vm.seed("1000000000001")
        vm.onActivate(top = false)
        assertEquals("1000000000001", vm.state.value.topText)

        val restored = ConverterViewModel(saved)
        assertEquals(Decimal("1000000000001"), restored.state.value.converted)
        restored.onDelete()
        assertEquals("1000000000000", restored.state.value.topText)
    }

    @Test fun switchingFocusBackAndForthPreservesTheOriginalValue() {
        val vm = vm()
        vm.seed("123456789012345")
        repeat(2) {
            vm.onActivate(top = false)
            assertEquals("123456789012345", vm.state.value.topText)
            vm.onActivate(top = true)
            assertEquals("123456789012345", vm.state.value.topText)
        }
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
