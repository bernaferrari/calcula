package com.bernaferrari.calculator.domain.math

import kotlin.math.max

enum class RoundingMode { HALF_EVEN, HALF_UP, DOWN, UP }

class MathContext internal constructor(
    val precision: Int,
    val roundingMode: RoundingMode,
    internal val constants: DecimalConstants?,
) {
    constructor(precision: Int, roundingMode: RoundingMode = RoundingMode.HALF_EVEN) :
        this(precision, roundingMode, null)

    internal fun withPrecision(digits: Int): MathContext = MathContext(digits, roundingMode, constants)
}

/**
 * An arbitrary-precision decimal for every platform: `unscaled × 10^−scale`, with the same
 * semantics as `java.math.BigDecimal` for the parts the calculator uses. Equality is numeric
 * (2.0 == 2), which is what a calculator means by equal.
 */
class Decimal private constructor(val unscaled: BigInteger, val scale: Int) : Comparable<Decimal> {

    constructor(text: String) : this(parse(text))
    constructor(value: Int) : this(BigInteger.fromInt(value), 0)
    constructor(value: Long) : this(BigInteger.fromLong(value), 0)
    constructor(value: BigInteger) : this(value, 0)
    private constructor(other: Decimal) : this(other.unscaled, other.scale)

    fun signum(): Int = unscaled.signum()

    private var cachedPrecision: Int = 0

    /** Number of significant digits in the unscaled value (1 for zero), computed at most once. */
    fun precision(): Int {
        cachedPrecision.let { if (it != 0) return it }
        val digits = computePrecision()
        cachedPrecision = digits
        return digits
    }

    private fun computePrecision(): Int {
        if (unscaled.isZero()) return 1
        val magnitude = unscaled.abs()
        // A lower bound for log10(2) gives a starting digit count. Compare with an
        // exact power of ten to handle values on either side of a decimal boundary.
        var digits = ((magnitude.bitLength() - 1) * 301_029_995L / 1_000_000_000L).toInt() + 1
        while (magnitude >= pow10(digits)) digits++
        return digits
    }

    fun scale(): Int = scale

    fun negate(): Decimal = Decimal(unscaled.negate(), scale)

    fun abs(): Decimal = if (signum() < 0) negate() else this

    fun add(other: Decimal): Decimal {
        val s = max(scale, other.scale)
        return Decimal(rescaled(s).add(other.rescaled(s)), s)
    }

    fun add(other: Decimal, mc: MathContext): Decimal = dominantAddend(other, mc) ?: add(other).round(mc)

    /** If both operands are nonzero, the larger may already be the correctly rounded sum. */
    internal fun dominantAddend(other: Decimal, mc: MathContext): Decimal? {
        if (signum() == 0 || other.signum() == 0) return null
        if (mc.roundingMode == RoundingMode.DOWN && signum() != other.signum()) return null
        if (mc.roundingMode == RoundingMode.UP && signum() == other.signum()) return null
        val digits = precision()
        val otherDigits = other.precision()
        val gap = (digits.toLong() - scale) - (otherDigits.toLong() - other.scale)
        return when {
            gap > mc.precision.toLong() + 1 && digits <= mc.precision -> this
            -gap > mc.precision.toLong() + 1 && otherDigits <= mc.precision -> other
            else -> null
        }
    }

    fun subtract(other: Decimal): Decimal = add(other.negate())

    fun subtract(other: Decimal, mc: MathContext): Decimal = add(other.negate(), mc)

    fun multiply(other: Decimal): Decimal = Decimal(unscaled.multiply(other.unscaled), scale + other.scale)

    fun multiply(other: Decimal, mc: MathContext): Decimal = multiply(other).round(mc)

    fun divide(other: Decimal, mc: MathContext): Decimal {
        if (other.signum() == 0) throw ArithmeticException("Division by zero")
        if (signum() == 0) return ZERO
        // Shift the dividend so the integer quotient carries the wanted digits plus guards.
        val shift = mc.precision + 3 + other.precision() - precision()
        val dividend = if (shift > 0) unscaled.multiply(pow10(shift)) else unscaled
        val (q, r) = dividend.divideAndRemainder(other.unscaled)
        val shiftUsed = max(shift, 0)
        // A sticky digit makes rounding see a non-zero remainder past the guard digits.
        val tens = q.multiply(BigInteger.TEN)
        val sticky = if (r.isZero()) tens else tens.add(BigInteger.fromInt(signum() * other.signum()))
        return Decimal(sticky, scale - other.scale + shiftUsed + 1).round(mc).stripTrailingZeros()
    }

    /** Exact division when it terminates within [mc], same as above otherwise. */
    fun divide(other: Decimal): Decimal = divide(other, MathContext(64))

    /** Truncated remainder: the sign follows the dividend, like Java. */
    fun remainder(other: Decimal): Decimal = divideAndRemainder(other)[1]

    fun divideAndRemainder(other: Decimal): Array<Decimal> {
        if (other.signum() == 0) throw ArithmeticException("Division by zero")
        val s = max(scale, other.scale)
        val (q, r) = rescaled(s).divideAndRemainder(other.rescaled(s))
        return arrayOf(Decimal(q, 0), Decimal(r, s))
    }

    fun pow(n: Int): Decimal {
        require(n >= 0) { "Negative exponent" }
        return Decimal(unscaled.pow(n), scale * n)
    }

    fun pow(n: Int, mc: MathContext): Decimal = powWithRounding(n, mc).first

    internal fun powWithRounding(n: Int, mc: MathContext): Pair<Decimal, Boolean> {
        if (n == 0) return ONE to false
        val work = MathContext(mc.precision + 10, mc.roundingMode)
        var wasRounded = false
        fun round(value: Decimal, context: MathContext): Decimal {
            val rounded = value.round(context)
            if (!wasRounded && rounded !== value && rounded != value) wasRounded = true
            return rounded
        }

        var result = ONE
        var base = this
        var e = kotlin.math.abs(n)
        while (e > 0) {
            if (e and 1 == 1) result = round(result.multiply(base), work)
            e = e shr 1
            if (e > 0) base = round(base.multiply(base), work)
        }
        if (n < 0) {
            val reciprocal = ONE.divide(result, mc)
            return reciprocal to (wasRounded || reciprocal.multiply(result) != ONE)
        }
        val rounded = round(result, mc)
        return rounded to wasRounded
    }

    fun round(mc: MathContext): Decimal {
        val drop = precision() - mc.precision
        if (drop <= 0) return this
        return Decimal(roundDiv(unscaled, pow10(drop), mc.roundingMode), scale - drop).let {
            // Rounding 999 up gives 1000, one digit too many.
            if (it.precision() > mc.precision) it.round(mc) else it
        }
    }

    fun setScale(newScale: Int, mode: RoundingMode): Decimal = when {
        newScale == scale -> this
        newScale > scale -> Decimal(unscaled.multiply(pow10(newScale - scale)), newScale)
        else -> Decimal(roundDiv(unscaled, pow10(scale - newScale), mode), newScale)
    }

    fun stripTrailingZeros(): Decimal {
        if (unscaled.isZero()) return ZERO
        if (!unscaled.rem(BigInteger.TEN).isZero()) return this
        var u = unscaled
        var s = scale
        // Strip trailing zeros in doubling steps, so hundreds or thousands of them cost
        // O(log n) divisions instead of one each. Then halve the step back down for the exact count.
        var step = 1
        while (true) {
            val divisor = pow10(step)
            val (q, r) = u.divideAndRemainder(divisor)
            if (!r.isZero()) break
            u = q
            s -= step
            if (step < 1 shl 20) step = step shl 1
        }
        while (step > 1) {
            step = step shr 1
            val divisor = pow10(step)
            val (q, r) = u.divideAndRemainder(divisor)
            if (r.isZero()) {
                u = q
                s -= step
            }
        }
        return Decimal(u, s)
    }

    fun movePointLeft(n: Int): Decimal = Decimal(unscaled, scale + n).let { if (it.scale < 0) it.setScale(0, RoundingMode.DOWN) else it }

    fun movePointRight(n: Int): Decimal = movePointLeft(-n)

    fun scaleByPowerOfTen(n: Int): Decimal = Decimal(unscaled, scale - n)

    fun toBigInteger(): BigInteger = if (scale <= 0) unscaled.multiply(pow10(-scale)) else unscaled.divide(pow10(scale))

    fun toInt(): Int = toBigInteger().longValue(false).toInt()

    fun toDouble(): Double = "${unscaled}E${-scale.toLong()}".toDouble()

    /** True when this is a whole number (2.000 counts). */
    fun isInteger(): Boolean = scale <= 0 || stripTrailingZeros().scale <= 0

    fun toPlainString(): String {
        val digits = unscaled.abs().toString()
        val sign = if (signum() < 0) "-" else ""
        return when {
            scale <= 0 -> sign + digits + "0".repeat(-scale)
            digits.length > scale -> sign + digits.dropLast(scale) + "." + digits.takeLast(scale)
            else -> sign + "0." + "0".repeat(scale - digits.length) + digits
        }
    }

    override fun toString(): String = toPlainString()

    override fun compareTo(other: Decimal): Int {
        val a = signum()
        val b = other.signum()
        if (a != b) return a.compareTo(b)
        if (a == 0) return 0
        // Compare magnitudes by exponent first, so 1E10000 never gets expanded.
        val ea = precision() - scale
        val eb = other.precision() - other.scale
        if (ea != eb) return if (ea > eb) a else -a
        val s = max(scale, other.scale)
        return rescaled(s).compareTo(other.rescaled(s))
    }

    override fun equals(other: Any?): Boolean = other is Decimal && compareTo(other) == 0

    override fun hashCode(): Int = stripTrailingZeros().let { 31 * it.unscaled.hashCode() + it.scale }

    private fun rescaled(s: Int): BigInteger = if (s == scale) unscaled else unscaled.multiply(pow10(s - scale))

    companion object {
        val ZERO = Decimal(BigInteger.ZERO, 0)
        val ONE = Decimal(BigInteger.ONE, 0)
        val TEN = Decimal(BigInteger.TEN, 0)

        internal fun fromUnscaled(coefficient: String, scale: Int): Decimal =
            fromUnscaled(BigInteger.parseString(coefficient), scale)

        internal fun fromUnscaled(coefficient: BigInteger, scale: Int): Decimal = Decimal(coefficient, scale)

        private val powers: List<BigInteger> = run {
            var p = BigInteger.ONE
            List(128) { p.also { p = p.multiply(BigInteger.TEN) } }
        }

        private fun pow10(n: Int): BigInteger =
            if (n in powers.indices) powers[n] else BigInteger.TEN.pow(n)

        /** Integer division of [a] by a positive power of ten [b], rounded with [mode]. */
        private fun roundDiv(a: BigInteger, b: BigInteger, mode: RoundingMode): BigInteger {
            val (q, r) = a.divideAndRemainder(b)
            if (r.isZero() || mode == RoundingMode.DOWN) return q
            val twice = r.abs().multiply(BigInteger.TWO).compareTo(b)
            val up = when {
                mode == RoundingMode.UP -> true
                twice > 0 -> true
                twice < 0 -> false
                mode == RoundingMode.HALF_UP -> true
                else -> q.rem(BigInteger.TWO).isZero().not()
            }
            if (!up) return q
            return if (a.signum() < 0) q.subtract(BigInteger.ONE) else q.add(BigInteger.ONE)
        }

        /** Exact decimal for a Double, through its shortest round-tripping text. */
        fun fromDouble(d: Double): Decimal {
            require(d.isFinite()) { "Not finite: $d" }
            return Decimal(d.toString())
        }

        private fun parse(raw: String): Decimal {
            require(raw.length <= 20_032) { "Number too long" }
            val text = raw.trim()
            require(text.isNotEmpty()) { "Empty number" }
            val e = text.indexOfFirst { it == 'e' || it == 'E' }
            val mantissa = if (e >= 0) text.substring(0, e) else text
            val exponent = if (e >= 0) text.substring(e + 1).removePrefix("+").toInt() else 0
            val negative = mantissa.startsWith('-')
            val body = mantissa.removePrefix("-").removePrefix("+")
            val dot = body.indexOf('.')
            val digits = if (dot >= 0) body.removeRange(dot, dot + 1) else body
            require(digits.isNotEmpty() && digits.all { it in '0'..'9' }) { "Not a number: $raw" }
            val fraction = if (dot >= 0) body.length - dot - 1 else 0
            val parsedScale = fraction.toLong() - exponent.toLong()
            val significant = digits.trimStart('0')
            val magnitude = significant.length.toLong() - parsedScale - 1
            // Bound the represented value, so 100E-10002 and 1E-10000 are both valid.
            require(parsedScale in -20_000L..20_000L && (significant.isEmpty() || magnitude in -10_000L..10_000L)) { "Exponent out of range" }
            val unscaled = BigInteger.parseString(digits).let { if (negative) it.negate() else it }
            return Decimal(unscaled, parsedScale.toInt())
        }
    }
}

/** Parses a plain or E-notation number, or returns null. */
fun String.toDecimalOrNull(): Decimal? = runCatching { Decimal(this) }.getOrNull()
