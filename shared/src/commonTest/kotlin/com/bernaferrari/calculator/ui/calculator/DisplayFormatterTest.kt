package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.domain.math.UserFunction
import kotlin.test.assertEquals
import kotlin.test.Test

class DisplayFormatterTest {
    private val us = DisplayFormatter(Separators.Dot)
    private val br = DisplayFormatter(Separators.Comma)

    @Test fun groupsIntegerPartOnly() {
        assertEquals("1,234,567.891", us.number("1234567.891"))
        assertEquals("1.234.567,891", br.number("1234567.891"))
        assertEquals("−1,000", us.number("−1000"))
        assertEquals("999", us.number("999"))
    }

    @Test fun scientificNotationReadsAsPowerOfTen() {
        assertEquals("1.5×10²⁰", us.number("1.5E20"))
        assertEquals("2×10⁻¹²", us.number("2E−12"))
    }

    @Test fun expressionsKeepOperatorsAndMapCursor() {
        val f = us.format("1234+5", ghostParens = 1, colors = null)
        assertEquals("1,234+5)", f.text.text)
        // Cursor after "1234" in raw text sits after "1,234" on screen.
        assertEquals(5, f.rawToDisplay[4])
        assertEquals(4, f.displayToRaw[5])
        assertEquals(6, f.displayToRaw[f.displayToRaw.lastIndex])
    }

    @Test fun functionsAndConstants() {
        assertEquals("sin(30)×π", us.format("sin(30)×π", 0, null).text.text)
        assertEquals("2e", us.format("2e", 0, null).text.text)
    }

    @Test fun nestedRadicalsKeepTheirOwnScopeAndHeight() {
        val raw = "√(1+√(9))+5"
        val formatted = us.format(raw, 0, null)
        assertEquals(
            listOf(RadicalSpan(4, 8, 0, false), RadicalSpan(0, 9, 1, false)),
            formatted.withRadicals(raw, 0, emptyList()).roots.filter { it.hasBar },
        )
    }

    @Test fun radicalScopeMatchesPostfixPrecedence() {
        val raw = "√2²^3+∛−8"
        val formatted = us.format(raw, 0, null)
        assertEquals(
            listOf(RadicalSpan(0, 3, 0, false), RadicalSpan(6, 9, 0, true)),
            formatted.withRadicals(raw, 0, emptyList()).roots.filter { it.hasBar },
        )
    }

    @Test fun radicalsFollowFormattingAndTheGhostClose() {
        val raw = "√(1234+√5"
        val formatted = br.format(raw, 1, null, breakable = true)
        val ranges = formatted.withRadicals(raw, 1, emptyList()).roots.filter { it.hasBar }
        assertEquals(listOf("√5", "√(1.​234+√5)"),
            ranges.map { formatted.text.text.substring(it.mark, it.end) })
    }

    @Test fun customCallRemainsOneRadicandWithoutExpandingTheText() {
        val raw = "√tip(5+2)+1"
        val functions = listOf(UserFunction("tip", "x×0.2"))
        val formatted = us.format(raw, 0, null)
        assertEquals(listOf("√tip(5+2)"), formatted.withRadicals(raw, 0, functions).roots.filter { it.hasBar }
            .map { formatted.text.text.substring(it.mark, it.end) })
    }

    @Test fun incompleteRadicalsKeepTheirScopeWhileEditing() {
        val raw = "√(2+"
        val formatted = us.format(raw, 1, null)
        assertEquals(listOf(RadicalSpan(0, 5, 0, false)), formatted.withRadicals(raw, 1, emptyList()).roots.filter { it.hasBar })
        assertEquals(listOf(RadicalSpan(0, 1, 0, false)), us.format("√−", 0, null).withRadicals("√−", 0, emptyList()).roots)
    }

    @Test fun allThreeRadicalBarsRemainVisible() {
        val raw = "√(1+√(2+√(9)))"
        val radical = us.format(raw, 0, null).withRadicals(raw, 0, emptyList())
        assertEquals(raw, radical.formatted.text.text)
        assertEquals(listOf(0, 1, 2), radical.roots.filter { it.hasBar }.map { it.level })
    }

    @Test fun deepTreeShowsTheOuterTwoBarsWithoutAffectingOtherRoots() {
        val tree = "√(1+√(2+√(3+∛(4+√(9)))))"
        val raw = "$tree+√(16)"
        val radical = us.format(raw, 0, null).withRadicals(raw, 0, emptyList())
        val bars = radical.roots.filter { it.hasBar }
        assertEquals(raw, radical.formatted.text.text)
        assertEquals(listOf(0, 1, 0), bars.map { it.level })
        assertEquals(listOf(tree.indexOf('√', 1), 0, tree.length + 1), bars.map { it.mark })
        assertEquals(listOf(tree.length - 1, tree.length, raw.length), bars.map { it.end })
        val inline = radical.roots.filterNot { it.hasBar }
        assertEquals(3, inline.size)
        assertEquals(1, inline.count { it.cube })
    }

    @Test fun displayOnlyParenthesesPreserveBothCursorMaps() {
        val raw = "√√√√√9+7"
        val radical = us.format(raw, 0, null).withRadicals(raw, 0, emptyList())
        val formatted = radical.formatted
        assertEquals("√√√(√(√(9)))+7", formatted.text.text)
        val inline = radical.roots.filterNot { it.hasBar }
        assertEquals(3, inline.size)
        assertEquals(listOf("√", "√", "√"), inline.map { formatted.text.text.substring(it.mark, it.end) })
        val plus = formatted.text.text.indexOf('+')
        assertEquals(listOf(plus, plus), radical.roots.filter { it.hasBar }.map { it.end })
        assertEquals(plus, formatted.rawToDisplay[raw.indexOf('+')])
        for (offset in formatted.text.text.indexOf(')') until plus) {
            assertEquals(raw.indexOf('+'), formatted.displayToRaw[offset])
        }
        for (offset in 0..raw.length) {
            assertEquals(offset, formatted.displayToRaw[formatted.rawToDisplay[offset]])
        }

        val draft = raw.substringBefore('+')
        val ended = us.format(draft, 0, null).withRadicals(draft, 0, emptyList()).formatted
        assertEquals(ended.text.text.indexOf(')'), ended.rawToDisplay.last())
        assertEquals(draft.length, ended.displayToRaw.last())
    }

    @Test fun plainInnerRootGetsParensAroundTheWholePostfixOperand() {
        val raw = "√(√(√(√(9)²)))"
        val radical = us.format(raw, 0, null).withRadicals(raw, 0, emptyList())
        assertEquals("√(√(√(√((9)²))))", radical.formatted.text.text)
        assertEquals(listOf(0, 1), radical.roots.filter { it.hasBar }.map { it.level })
    }
}
