package com.bernaferrari.calculator.domain.stats

import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.NumberFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StatisticsTest {
    private fun of(vararg v: String) = Statistics.summarize(v.map(::Decimal))!!
    private fun Decimal.s() = NumberFormatter.format(this, 12)

    @Test fun theClassicExample() {
        // 2 4 4 4 5 5 7 9: mean 5, population σ 2.
        val s = of("2", "4", "4", "4", "5", "5", "7", "9")
        assertEquals(8, s.count)
        assertEquals("40", s.sum.s())
        assertEquals("5", s.mean.s())
        assertEquals("4.5", s.median.s())
        assertEquals("2", s.populationSd.s())
        assertEquals("2.1380899353", s.sampleSd!!.s().take(12))
        assertEquals("2", s.min.s())
        assertEquals("9", s.max.s())
    }

    @Test fun exactDecimalsAndOddCounts() {
        val s = of("0.1", "0.2", "0.3")
        assertEquals("0.6", s.sum.s())
        assertEquals("0.2", s.mean.s())
        assertEquals("0.2", s.median.s())
    }

    @Test fun oneNumberHasNoSampleDeviation() {
        val s = of("7")
        assertEquals("0", s.populationSd.s())
        assertNull(s.sampleSd)
        assertNull(Statistics.summarize(emptyList()))
    }
}

class StatisticsSqrtTest {
    private fun Decimal.s() = NumberFormatter.format(this, 12)

    @Test fun verySmallValues() {
        // 1E-500 and 3E-500 would expand to hundreds of digits with toPlainString.
        val s = Statistics.summarize(listOf(Decimal("1E-500"), Decimal("3E-500")))!!
        assertEquals("2E−500", s.mean.s())
        assertEquals("1E−500", s.populationSd.s())
        assertEquals("1.41421356237E−500", s.sampleSd!!.s())
    }

    @Test fun veryLargeValues() {
        val s = Statistics.summarize(listOf(Decimal("1E500"), Decimal("3E500")))!!
        assertEquals("2E500", s.mean.s())
        assertEquals("1E500", s.populationSd.s())
        assertEquals("1.41421356237E500", s.sampleSd!!.s())
    }
}

class StatisticsSumTest {
    @Test fun cancellationSurvivesEveryOrdering() {
        val mean3 = Decimal.ONE.divide(Decimal(3), com.bernaferrari.calculator.domain.math.MathContext(40))
        val parts = listOf(Decimal("1E5000"), Decimal("1"), Decimal("-1E5000"))
        for (ordering in listOf(
            listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2),
            listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0),
        )) {
            val values = ordering.map { parts[it] }
            val summary = Statistics.summarize(values)!!
            assertEquals(Decimal("1"), summary.sum.stripTrailingZeros(), "$ordering")
            assertEquals(mean3, summary.mean, "$ordering")
        }
    }

    @Test fun extremeScalesDoNotCancel() {
        val summary = Statistics.summarize(listOf(Decimal("1E5000"), Decimal("1E-5000")))!!
        assertEquals(Decimal("1E5000"), summary.sum)
    }

    @Test fun smallTermsStillAddUp() {
        // 1E5000 dominates nothing here: equal magnitudes must all contribute.
        val summary = Statistics.summarize(listOf(Decimal("1E5000"), Decimal("1E5000"), Decimal("1E5000")))!!
        assertEquals(Decimal("3E5000"), summary.sum)
    }
}
