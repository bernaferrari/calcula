package com.bernaferrari.calculator.ui.calculator

import androidx.compose.ui.input.key.Key as HardwareKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeyboardShortcutTest {
    @Test fun ctrlOrMetaLettersMapToEditingShortcuts() {
        assertEquals(KeyboardShortcut.COPY, keyboardShortcut(HardwareKey.C, ctrlOrMeta = true, shift = false, alt = false))
        assertEquals(KeyboardShortcut.CUT, keyboardShortcut(HardwareKey.X, ctrlOrMeta = true, shift = false, alt = false))
        assertEquals(KeyboardShortcut.PASTE, keyboardShortcut(HardwareKey.V, ctrlOrMeta = true, shift = false, alt = false))
        assertEquals(KeyboardShortcut.UNDO, keyboardShortcut(HardwareKey.Z, ctrlOrMeta = true, shift = false, alt = false))
        assertEquals(KeyboardShortcut.REDO, keyboardShortcut(HardwareKey.Z, ctrlOrMeta = true, shift = true, alt = false))
        assertEquals(KeyboardShortcut.REDO, keyboardShortcut(HardwareKey.Y, ctrlOrMeta = true, shift = false, alt = false))
        assertEquals(KeyboardShortcut.SELECT_ALL, keyboardShortcut(HardwareKey.A, ctrlOrMeta = true, shift = false, alt = false))
    }

    @Test fun withoutCtrlOrMetaOrWithAltThereIsNoShortcut() {
        assertNull(keyboardShortcut(HardwareKey.C, ctrlOrMeta = false, shift = false, alt = false))
        assertNull(keyboardShortcut(HardwareKey.C, ctrlOrMeta = true, shift = false, alt = true))
        assertNull(keyboardShortcut(HardwareKey.Q, ctrlOrMeta = true, shift = false, alt = false))
    }

    @Test fun pastedLowercaseScientificNotationIsANumber() {
        assertEquals("1E−3", pastable("1e-3", '.'))
        assertEquals("2.5E+4", pastable("2,5e+4", ','))
        assertEquals("2×e−3", pastable("2*e-3", '.'))
        assertEquals("e−3", pastable("e-3", '.'))
    }

    @Test fun pastableNormalizesGroupingSignsAndOperators() {
        assertEquals("", pastable("", '.'))
        assertEquals("1234.5", pastable("1,234.5", '.'))
        assertEquals("−42", pastable("-42", '.'))
        assertEquals("1÷2", pastable("1/2", '.'))
        // With a comma decimal separator, dots are the grouping to strip instead.
        assertEquals("1234.5", pastable("1.234,5", ','))
    }
}
