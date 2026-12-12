package com.bernaferrari.calculator

import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.domain.programmer.*
import kotlin.test.*

class WordArithmeticRegressionTest {
    @Test fun signedDecimalFormatWrapsIntoWord() {
        assertEquals("-1", Programmer.format(255L, Base.DEC, WordSize.BYTE, signed = true))
        assertEquals("255", Programmer.format(255L, Base.DEC, WordSize.BYTE, signed = false))
    }

    @Test fun unsignedRotateUsesBitCount() {
        // ROL by the word size is a no-op; the huge unsigned count must reduce modulo the width.
        val rolled = ProgState(tokens = listOf("1", "ROL", "8"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        assertEquals(1L, Programmer.value(rolled))
        val rotated = ProgState(tokens = listOf("1", "ROL", "1"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        assertEquals(2L, Programmer.value(rotated))
        val ror = ProgState(tokens = listOf("1", "ROR", "1"), base = Base.HEX, word = WordSize.BYTE, signed = false)
        // Bits 0x80, held in the word's two's complement: read back as the unsigned byte they are.
        assertEquals(128L, Programmer.value(ror)!! and 0xFF)
    }

    @Test fun signedQwordMinValueDivisionDoesNotTrap() {
        val bits = "9223372036854775808" // unsigned bits of Long.MIN_VALUE in a qword
        val div = ProgState(tokens = listOf(bits, "÷", "−u", "1"), word = WordSize.QWORD, signed = true)
        assertEquals(Long.MIN_VALUE, Programmer.value(div))
        val mod = ProgState(tokens = listOf(bits, "mod", "−u", "1"), word = WordSize.QWORD, signed = true)
        assertEquals(0L, Programmer.value(mod))
    }

    @Test fun unsignedDivisionUsesUnsignedOperands() {
        val s = ProgState(tokens = listOf("255", "÷", "2"), word = WordSize.BYTE, signed = false)
        assertEquals(127L, Programmer.value(s))
    }

    @Test fun sameBasePreservesNegativeHighBitLiteral() {
        val s = ProgState(tokens = listOf("−u", "255"), word = WordSize.BYTE)
        assertEquals(Programmer.value(s), Programmer.value(Programmer.withBase(s, Base.DEC)))
    }

    @Test fun wideningBytesPreservesSignedAndUnsignedValues() {
        for (signed in listOf(true, false)) for (bits in 0..255) {
            val state = Programmer.withValue(ProgState(word = WordSize.BYTE, signed = signed), bits.toLong())
            val expected = if (signed) Programmer.wrap(bits.toLong(), WordSize.BYTE) else bits.toLong()
            assertEquals(expected, Programmer.value(Programmer.withWord(state, WordSize.WORD)), "$bits signed=$signed")
        }
    }

    @Test fun wideningMinimumSignedBytePreservesValue() {
        val original = Programmer.withValue(ProgState(word = WordSize.BYTE), -128)
        assertEquals(-128L, Programmer.value(Programmer.withWord(original, WordSize.WORD)))
    }

    @Test fun programmerRejectsDeepExpressionsWithoutCrashing() {
        assertNull(Programmer.value(ProgState(tokens = List(5000) { "NOT" } + "1")))
        assertNull(Programmer.value(ProgState(tokens = List(100) { "(" } + "1" + List(100) { ")" })))
    }

    @Test fun largeShiftCountMustNotBecomeZero() {
        val original = ProgState(tokens = listOf("1", "<<", "4294967296"))
        assertNotEquals(1L, Programmer.value(original))
    }
}
