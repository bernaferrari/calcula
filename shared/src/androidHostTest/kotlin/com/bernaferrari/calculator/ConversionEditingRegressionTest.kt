package com.bernaferrari.calculator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.ui.converter.ConverterViewModel
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class ConversionEditingRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    @Test fun converterHugeExponentTyping() {
        val digit = ConverterViewModel(SavedStateHandle())
        digit.seed("1E50")
        digit.onDigit('5')
        assertEquals("5", digit.state.value.input)
        val decimal = ConverterViewModel(SavedStateHandle())
        decimal.seed("1E50")
        decimal.onDecimal()
        assertEquals("0.", decimal.state.value.input)
        val delete = ConverterViewModel(SavedStateHandle())
        delete.seed("1E−50")
        delete.onDelete()
        assertEquals("", delete.state.value.input)
    }

    @Test fun converterHugeInputStaysEditable() = runTest {
        val vm = ConverterViewModel(SavedStateHandle())
        vm.seed("1E20")
        vm.onDigit('5')
        assertEquals("5", vm.state.value.input)

        val vm2 = ConverterViewModel(SavedStateHandle())
        vm2.seed("1E3")
        vm2.onDigit('5')
        assertEquals("10005", vm2.state.value.input)
    }

    @Test fun converterActivatingOutputPreservesSmallValue() {
        val vm = ConverterViewModel(SavedStateHandle())
        vm.seed("0.000000001")
        val before = vm.state.value.output
        assertTrue(before.contains('E'))
        vm.onActivate(false)
        assertEquals(before, vm.state.value.input)
    }

    @Test fun converterDecimalMustKeepSeedValid() {
        val vm = ConverterViewModel(SavedStateHandle())
        vm.onUnit(false, com.bernaferrari.calculator.domain.convert.Units.byId("mm")!!)
        vm.seed("10000000000")
        vm.onActivate(false)
        vm.onDecimal()
        vm.onDigit('5')
        assertTrue(vm.state.value.output.isNotEmpty(), vm.state.value.input)
    }
}
