package com.bernaferrari.calculator.domain.programmer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProgrammerTest {
    private fun type(vararg keys: ProgKey, from: ProgState = ProgState()) = keys.fold(from) { s, k -> Programmer.press(s, k) }

    @Test fun hexArithmeticAndBitwise() {
        val hex = ProgState(base = Base.HEX)
        assertEquals("100", Programmer.display(type(ProgKey.F, ProgKey.F, ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, from = hex)))
        assertEquals("F", Programmer.display(type(ProgKey.F, ProgKey.F, ProgKey.AND, ProgKey.D0, ProgKey.F, ProgKey.EQUALS, from = hex)))
        assertEquals(256L, Programmer.value(type(ProgKey.D1, ProgKey.SHL, ProgKey.D8, from = hex)))
    }

    @Test fun tapeRecallWidensUsingTheOriginalMode() {
        val unsigned = ProgEntry(listOf("254", "+", "1"), Base.DEC, WordSize.BYTE, -1, signed = false)
        val target = ProgState(word = WordSize.WORD, signed = false)
        assertEquals("255", Programmer.display(unsigned.recallInto(target)))
        val signed = unsigned.copy(tokens = listOf("0", "−", "1"), signed = true)
        assertEquals("65 535", Programmer.display(signed.recallInto(target)))
        assertEquals(false, unsigned.copy(signed = null).wasSigned())
        val division = unsigned.copy(tokens = listOf("FE", "÷", "2"), base = Base.HEX, value = 127, signed = null)
        assertEquals(false, division.wasSigned())
    }

    @Test fun precedenceIsCs() {
        // 1 + 2 << 3 is (1 + 2) << 3 = 24; 6 OR 1 AND 3 is 6 OR 1 = 7.
        assertEquals(24L, Programmer.value(type(ProgKey.D1, ProgKey.PLUS, ProgKey.D2, ProgKey.SHL, ProgKey.D3)))
        assertEquals(7L, Programmer.value(type(ProgKey.D6, ProgKey.OR, ProgKey.D1, ProgKey.AND, ProgKey.D3)))
        assertEquals(1L, Programmer.value(type(ProgKey.D7, ProgKey.MOD, ProgKey.D3)))
    }

    @Test fun wordSizeWrapsLikeHardware() {
        val byte = ProgState(word = WordSize.BYTE)
        assertEquals(-128L, Programmer.value(type(ProgKey.D1, ProgKey.D2, ProgKey.D7, ProgKey.PLUS, ProgKey.D1, from = byte)))
        assertEquals("FF", Programmer.format(-1, Base.HEX, WordSize.BYTE))
        assertEquals(-1L, Programmer.value(type(ProgKey.NOT, ProgKey.D0, from = byte)))
        // Digits that don't fit the word aren't taken.
        assertEquals("255", Programmer.display(type(ProgKey.D2, ProgKey.D5, ProgKey.D5, ProgKey.D5, from = byte.copy(signed = false))))
    }

    @Test fun signedDecimalEntryDisplaysItsWrappedValue() {
        val byte = ProgState(word = WordSize.BYTE)
        val entered = type(ProgKey.D2, ProgKey.D0, ProgKey.D0, from = byte)
        assertEquals("−56", Programmer.display(entered))
        assertEquals(-56L, Programmer.value(entered))
    }

    @Test fun oversizedShiftsUseTheWordSize() {
        assertEquals(0L, Programmer.value(type(ProgKey.D1, ProgKey.SHL, ProgKey.D6, ProgKey.D4)))
        val byte = ProgState(word = WordSize.BYTE)
        assertEquals(0L, Programmer.value(type(ProgKey.D1, ProgKey.SHL, ProgKey.D8, from = byte)))
        assertEquals(-1L, Programmer.value(type(ProgKey.MINUS, ProgKey.D2, ProgKey.SHR, ProgKey.D8, from = byte)))
    }

    @Test fun basesConvertAndLimitDigits() {
        val dec = type(ProgKey.D2, ProgKey.D5, ProgKey.D5, ProgKey.PLUS, ProgKey.D1)
        val hex = Programmer.withBase(dec, Base.HEX)
        assertEquals("FF + 1", Programmer.display(hex))
        assertEquals("1111 1111 + 1", Programmer.display(Programmer.withBase(hex, Base.BIN)))
        // Binary takes only 0 and 1.
        assertEquals("1", Programmer.display(type(ProgKey.D1, ProgKey.D2, from = ProgState(base = Base.BIN))))
        // A negative decimal becomes its two's complement in hex, and back.
        val neg = type(ProgKey.D5, ProgKey.NEGATE, from = ProgState(word = WordSize.BYTE))
        assertEquals("−5", Programmer.display(neg))
        assertEquals("FB", Programmer.display(Programmer.withBase(neg, Base.HEX)))
        assertEquals("−5", Programmer.display(Programmer.withBase(Programmer.withBase(neg, Base.HEX), Base.DEC)))
    }

    @Test fun divisionByZeroIsAnError() {
        val s = type(ProgKey.D1, ProgKey.DIVIDE, ProgKey.D0, ProgKey.EQUALS)
        assertEquals(ProgError.DIVIDE_BY_ZERO, s.error)
        assertNull(type(ProgKey.D1, from = s).error)
    }

    @Test fun bitsFlip() {
        val five = type(ProgKey.D5)
        assertEquals(7L, Programmer.value(Programmer.flipBit(five, 1)))
        assertEquals(4L, Programmer.value(Programmer.flipBit(five, 0)))
        // The sign bit of a byte makes it negative.
        assertEquals(-128L, Programmer.value(Programmer.flipBit(ProgState(word = WordSize.BYTE), 7)))
    }

    @Test fun keepsWhatWasEvaluatedAboveTheResult() {
        val done = type(ProgKey.F, ProgKey.F, ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, from = ProgState(base = Base.HEX))
        assertEquals("FF + 1", Programmer.display(done.expression!!, done.base))
        // It follows the base, and a second = keeps it rather than dropping it.
        assertEquals("255 + 1", Programmer.withBase(done, Base.DEC).let { Programmer.display(it.expression!!, it.base) })
        assertEquals(done, Programmer.press(done, ProgKey.EQUALS))
        // Going on from the answer starts a new calculation.
        assertNull(Programmer.press(done, ProgKey.PLUS).expression)
    }

    @Test fun rotationsWrapAroundTheWord() {
        val byte = ProgState(base = Base.HEX, word = WordSize.BYTE)
        // 1000 0001 rotated left by 1 is 0000 0011; rotated right by 1 is 1100 0000.
        assertEquals("3", Programmer.format(Programmer.value(type(ProgKey.D8, ProgKey.D1, ProgKey.ROL, ProgKey.D1, from = byte))!!, Base.HEX, WordSize.BYTE))
        assertEquals("C0", Programmer.format(Programmer.value(type(ProgKey.D8, ProgKey.D1, ProgKey.ROR, ProgKey.D1, from = byte))!!, Base.HEX, WordSize.BYTE))
        // A full turn comes back to where it started, in 64 bits too.
        assertEquals(5L, Programmer.value(type(ProgKey.D5, ProgKey.ROL, ProgKey.D6, ProgKey.D4)))
    }

    @Test fun decimalCanBeUnsigned() {
        val minusOne = type(ProgKey.D1, ProgKey.NEGATE, from = ProgState(word = WordSize.DWORD))
        assertEquals("−1", Programmer.display(minusOne))
        val unsigned = Programmer.withSigned(minusOne, false)
        assertEquals("4 294 967 295", Programmer.display(unsigned))
        assertEquals(-1L, Programmer.value(unsigned))
        // And back: the bits never changed.
        assertEquals("−1", Programmer.display(Programmer.withSigned(unsigned, true)))
        // Negating while unsigned gives the two's complement directly.
        assertEquals("4 294 967 291", Programmer.display(type(ProgKey.D5, ProgKey.NEGATE, from = ProgState(word = WordSize.DWORD, signed = false))))
    }
    @Test fun theTopBitIsASignAndAddingOneKeepsTheBitsValid() {
        val top = Programmer.flipBit(ProgState(base = Base.DEC), 63)
        assertEquals(Long.MIN_VALUE, Programmer.value(top))
        val plusOne = type(ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, from = top)
        assertEquals(Long.MIN_VALUE + 1, Programmer.value(plusOne))
        assertNull(plusOne.error)
        val unsigned = Programmer.withSigned(top, false)
        assertEquals("9 223 372 036 854 775 808", Programmer.display(unsigned))
        assertEquals(Long.MIN_VALUE, Programmer.value(unsigned))
    }

    @Test fun theTopBitCanBeEditedInBinaryWithoutAnOverflowError() {
        val top = Programmer.flipBit(ProgState(base = Base.BIN), 63)
        assertEquals(Long.MIN_VALUE, Programmer.value(top))
        val plusOne = type(ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, from = top)
        assertEquals(Long.MIN_VALUE + 1, Programmer.value(plusOne))
        assertEquals(64, Programmer.display(plusOne).count { it == '0' || it == '1' })
        assertNull(plusOne.error)
    }

}

class ProgrammerResultKeyTest {
    private fun type(vararg keys: ProgKey, from: ProgState = ProgState()) = keys.fold(from) { s, k -> Programmer.press(s, k) }

    @Test fun notAfterEqualsNegatesThePositiveResult() {
        // 1 + 1 = 2, then NOT: bitwise not of 2 is −3.
        val s = type(ProgKey.D1, ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, ProgKey.NOT)
        assertEquals(listOf("NOT", "2"), s.tokens)
        assertEquals(-3L, Programmer.value(s))
    }

    @Test fun notAfterEqualsNegatesTheNegativeResult() {
        // 1 − 2 = −1, then NOT: bitwise not of −1 is 0.
        val s = type(ProgKey.D1, ProgKey.MINUS, ProgKey.D2, ProgKey.EQUALS, ProgKey.NOT)
        assertEquals(listOf("NOT", "−u", "1"), s.tokens)
        assertEquals(0L, Programmer.value(s))
    }

    @Test fun lparenAfterEqualsStartsAFreshExpression() {
        val s = type(ProgKey.D1, ProgKey.PLUS, ProgKey.D1, ProgKey.EQUALS, ProgKey.LPAREN, ProgKey.D2, ProgKey.PLUS, ProgKey.D3)
        assertEquals(listOf("(", "2", "+", "3"), s.tokens)
        assertEquals(5L, Programmer.value(s))
    }
}
