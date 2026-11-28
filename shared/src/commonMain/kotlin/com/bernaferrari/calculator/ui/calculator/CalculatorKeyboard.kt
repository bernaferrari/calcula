package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.input.key.Key as HardwareKey
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import com.bernaferrari.calculator.domain.input.Key

/** The editing shortcuts a hardware keyboard brings: ⌘C/X/V/Z/Y/A. */
internal enum class KeyboardShortcut { COPY, CUT, PASTE, UNDO, REDO, SELECT_ALL }

internal fun keyboardShortcut(key: HardwareKey, ctrlOrMeta: Boolean, shift: Boolean, alt: Boolean): KeyboardShortcut? {
    if (!ctrlOrMeta || alt) return null
    return when (key) {
        HardwareKey.C -> KeyboardShortcut.COPY
        HardwareKey.X -> KeyboardShortcut.CUT
        HardwareKey.V -> KeyboardShortcut.PASTE
        HardwareKey.Z -> if (shift) KeyboardShortcut.REDO else KeyboardShortcut.UNDO
        HardwareKey.Y -> KeyboardShortcut.REDO
        HardwareKey.A -> KeyboardShortcut.SELECT_ALL
        else -> null
    }
}

internal fun calculatorKey(event: KeyEvent): Key? {
    when (event.key) {
        HardwareKey.Enter, HardwareKey.NumPadEnter -> return Key.EQUALS
        HardwareKey.Backspace, HardwareKey.Delete -> return Key.DELETE
        HardwareKey.Escape -> return Key.CLEAR
        HardwareKey.NumPadAdd -> return Key.PLUS
        HardwareKey.NumPadSubtract -> return Key.MINUS
        HardwareKey.NumPadMultiply -> return Key.TIMES
        HardwareKey.NumPadDivide -> return Key.DIVIDE
        HardwareKey.NumPadDot -> return Key.DOT
    }
    val char = event.utf16CodePoint.takeIf { it in 1..Char.MAX_VALUE.code }?.toChar()
    calculatorCharacterKey(char)?.let { return it }
    if (char != null) return null
    return when (event.key) {
        HardwareKey.Equals -> if (event.isShiftPressed) Key.PLUS else Key.EQUALS
        HardwareKey.Minus -> Key.MINUS
        HardwareKey.Slash -> Key.DIVIDE
        HardwareKey.Period, HardwareKey.Comma -> Key.DOT
        else -> if (!event.isShiftPressed) {
            val index = hardwareDigits.indexOf(event.key).takeIf { it >= 0 } ?: numpadDigits.indexOf(event.key)
            calculatorDigits.getOrNull(index)
        } else null
    }
}

private val calculatorDigits = listOf(Key.D0, Key.D1, Key.D2, Key.D3, Key.D4, Key.D5, Key.D6, Key.D7, Key.D8, Key.D9)
private val hardwareDigits = listOf(
    HardwareKey.Zero, HardwareKey.One, HardwareKey.Two, HardwareKey.Three, HardwareKey.Four,
    HardwareKey.Five, HardwareKey.Six, HardwareKey.Seven, HardwareKey.Eight, HardwareKey.Nine,
)
private val numpadDigits = listOf(
    HardwareKey.NumPad0, HardwareKey.NumPad1, HardwareKey.NumPad2, HardwareKey.NumPad3, HardwareKey.NumPad4,
    HardwareKey.NumPad5, HardwareKey.NumPad6, HardwareKey.NumPad7, HardwareKey.NumPad8, HardwareKey.NumPad9,
)

internal fun calculatorCharacterKey(char: Char?): Key? = when (char) {
    '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> calculatorDigits[char.digitToInt()]
    '.', ',' -> Key.DOT
    '+' -> Key.PLUS
    '-', '−' -> Key.MINUS
    '*', '×' -> Key.TIMES
    '/', '÷' -> Key.DIVIDE
    '%' -> Key.PERCENT
    '^' -> Key.POWER
    '!' -> Key.FACTORIAL
    'e' -> Key.E
    'π' -> Key.PI
    '√' -> Key.SQRT
    '(' -> Key.LPAREN
    ')' -> Key.RPAREN
    '=' -> Key.EQUALS
    else -> null
}