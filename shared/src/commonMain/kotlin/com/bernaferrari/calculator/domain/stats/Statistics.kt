package com.bernaferrari.calculator.domain.stats

import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.Decimal
import com.bernaferrari.calculator.domain.math.MathContext

/** The usual summary of a list of numbers, exact where it can be (sums, means, medians). */
data class Summary(
    val count: Int,
    val sum: Decimal,
    val mean: Decimal,
    val median: Decimal,
    /** Standard deviation of the numbers as the whole population (÷ n). */
    val populationSd: Decimal,
    /** Standard deviation as a sample of something larger (÷ n − 1); null for a single number. */
    val sampleSd: Decimal?,
    val min: Decimal,
    val max: Decimal,
)

object Statistics {
    private val MC = MathContext(40)

    fun summarize(values: List<Decimal>): Summary? {
        if (values.isEmpty()) return null
        val n = values.size
        val sum = sum(values)
        val mean = sum.divide(Decimal(n), MC)
        val sorted = values.sorted()
        val median = if (n % 2 == 1) sorted[n / 2] else sorted[n / 2 - 1].add(sorted[n / 2], MC).divide(Decimal(2), MC)
        val squares = values.fold(Decimal.ZERO) { a, x -> x.subtract(mean, MC).let { d -> a.add(d.multiply(d, MC), MC) } }
        return Summary(
            count = n,
            sum = sum,
            mean = mean,
            median = median,
            populationSd = sqrt(squares.divide(Decimal(n), MC)),
            sampleSd = if (n > 1) sqrt(squares.divide(Decimal(n - 1), MC)) else null,
            min = sorted.first(),
            max = sorted.last(),
        )
    }

    /**
     * Largest magnitudes first, so a huge value's exact digits never have to survive long enough
     * to be cancelled by a later huge opposite. The absolute sum of what remains is bounded by
     * the largest remaining magnitude times its count, and the rest is skipped only when even
     * that bound cannot affect rounding.
     */
    private fun sum(values: List<Decimal>): Decimal {
        val ordered = values.sortedByDescending { it.abs() }
        var total = Decimal.ZERO
        for ((index, value) in ordered.withIndex()) {
            if (value.signum() == 0) break
            if (total.signum() == 0) {
                total = value
                continue
            }
            val bound = value.abs().multiply(Decimal(ordered.size - index))
            if (total.dominantAddend(bound, MC) === total) break
            total = total.add(value).stripTrailingZeros()
        }
        return total.round(MC)
    }

    private fun sqrt(x: Decimal): Decimal = CalcEngine.sqrt(x, MC)
}
