package com.bernaferrari.calculator.domain.math

import com.bernaferrari.calculator.domain.model.AngleUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * A function of `x` compiled once into a tree of Double operations, for plotting: the same
 * language and grammar as [CalcEngine] (implicit multiplication, smart percent, postfix powers,
 * auto-closed parentheses), but fast enough to sample hundreds of points per frame.
 * Undefined points (√ of a negative, tan at 90°…) come out as NaN, which the plot skips.
 */
fun interface Plot {
    fun at(x: Double): Double

    companion object {
        /**
         * Compiles [expression], or returns null if it isn't a complete function of x alone.
         * Parameters take their value from [params], 1 when missing.
         */
        fun compile(
            expression: String,
            angle: AngleUnit = AngleUnit.RADIANS,
            params: Map<Char, Double> = emptyMap(),
            functions: List<UserFunction> = emptyList(),
        ): Plot? = Field.compile(expression, angle, params, allowY = false, functions = functions)?.let { f -> Plot { x -> f.at(x, 0.0) } }
    }
}

/** A function of both `x` and `y`: one side of an equation minus the other. */
fun interface Field {
    fun at(x: Double, y: Double): Double

    companion object {
        internal fun compile(
            expression: String,
            angle: AngleUnit,
            params: Map<Char, Double> = emptyMap(),
            allowY: Boolean = true,
            functions: List<UserFunction> = emptyList(),
        ): Field? = try {
            val tokens = Tokenizer.tokenize(expression, functions = functions)
            when {
                tokens.isEmpty() -> null
                !allowY && tokens.any { it == Token.Var('y') } -> null
                else -> {
                    val tree = ExpressionParser(tokens, angle, allowVariables = true).parseAll()
                    compileExpression(tree, params)
                }
            }
        } catch (e: CalcException) {
            null
        }

        /** Compiles the parsed tree into Double operations, keeping the grammar's smart percent. */
        private fun compileExpression(node: Expression, params: Map<Char, Double>): Field = when (node) {
            is Expression.Number -> node.value().v.toDouble().let { v -> Field { _, _ -> v } }
            is Expression.Constant -> (if (node.name == "π") PI else kotlin.math.E).let { v -> Field { _, _ -> v } }
            is Expression.Var -> if (node.name == 'y') Field { _, y -> y } else Field { x, _ -> x }
            is Expression.Param -> (params[node.name] ?: 1.0).let { v -> Field { _, _ -> v } }
            is Expression.Unary -> {
                val f = compileExpression(node.input, params)
                when (node.op) {
                    "−" -> Field { x, y -> -f.at(x, y) }
                    "group" -> f
                    "%" -> Field { x, y -> f.at(x, y) / 100.0 }
                    "!" -> Field { x, y -> factorial(f.at(x, y)) }
                    "²" -> Field { x, y -> f.at(x, y).let { it * it } }
                    "³" -> Field { x, y -> f.at(x, y).let { it * it * it } }
                    "⁻¹" -> Field { x, y -> 1.0 / f.at(x, y) }
                    "√" -> Field { x, y -> sqrt(f.at(x, y)) }
                    "∛" -> Field { x, y -> cbrt(f.at(x, y)) }
                    else -> throw CalcException(CalcError.SYNTAX)
                }
            }
            is Expression.Binary -> {
                if (node.op == '^' && node.left == Expression.Constant("e")) {
                    val e = compileExpression(node.right, params)
                    return Field { x, y -> kotlin.math.exp(e.at(x, y)) }
                }
                val lf = compileExpression(node.left, params)
                val rf = compileExpression(node.right, params)
                when (node.op) {
                    '+', '−' -> {
                        // Smart percent: `a + b%` adds b percent of a.
                        val amount: Field = if (node.right.isPercent()) Field { x, y -> lf.at(x, y) * rf.at(x, y) } else rf
                        if (node.op == '+') Field { x, y -> lf.at(x, y) + amount.at(x, y) } else Field { x, y -> lf.at(x, y) - amount.at(x, y) }
                    }
                    '×' -> Field { x, y -> lf.at(x, y) * rf.at(x, y) }
                    '÷' -> Field { x, y -> lf.at(x, y) / rf.at(x, y) }
                    '^' -> Field { x, y -> pow(lf.at(x, y), rf.at(x, y)) }
                    else -> throw CalcException(CalcError.SYNTAX)
                }
            }
            is Expression.Call -> {
                val a = compileExpression(node.input, params)
                val toRadians = if (node.angle == AngleUnit.DEGREES) PI / 180.0 else 1.0
                val fromRadians = 1.0 / toRadians
                when (node.name) {
                    "sin" -> Field { x, y -> sin(a.at(x, y) * toRadians) }
                    "cos" -> Field { x, y -> cos(a.at(x, y) * toRadians) }
                    "tan" -> Field { x, y -> tan(a.at(x, y) * toRadians) }
                    "sin⁻¹" -> Field { x, y -> asin(a.at(x, y)) * fromRadians }
                    "cos⁻¹" -> Field { x, y -> acos(a.at(x, y)) * fromRadians }
                    "tan⁻¹" -> Field { x, y -> atan(a.at(x, y)) * fromRadians }
                    "sinh" -> Field { x, y -> sinh(a.at(x, y)) }
                    "cosh" -> Field { x, y -> cosh(a.at(x, y)) }
                    "tanh" -> Field { x, y -> tanh(a.at(x, y)) }
                    "exp" -> Field { x, y -> kotlin.math.exp(a.at(x, y)) }
                    "ln" -> Field { x, y -> ln(a.at(x, y)) }
                    "log" -> Field { x, y -> log10(a.at(x, y)) }
                    "abs" -> Field { x, y -> abs(a.at(x, y)) }
                    "sinh⁻¹" -> Field { x, y -> kotlin.math.asinh(a.at(x, y)) }
                    "cosh⁻¹" -> Field { x, y -> kotlin.math.acosh(a.at(x, y)) }
                    "tanh⁻¹" -> Field { x, y -> kotlin.math.atanh(a.at(x, y)) }
                    "sec" -> Field { x, y -> 1.0 / cos(a.at(x, y) * toRadians) }
                    "csc" -> Field { x, y -> 1.0 / sin(a.at(x, y) * toRadians) }
                    "cot" -> Field { x, y -> 1.0 / tan(a.at(x, y) * toRadians) }
                    "floor" -> Field { x, y -> floor(a.at(x, y)) }
                    "ceil" -> Field { x, y -> kotlin.math.ceil(a.at(x, y)) }
                    "round" -> Field { x, y -> a.at(x, y).let { v -> if (v < 0) -floor(-v + 0.5) else floor(v + 0.5) } }
                    "sgn" -> Field { x, y -> kotlin.math.sign(a.at(x, y)) }
                    "log₂" -> Field { x, y -> kotlin.math.log2(a.at(x, y)) }
                    else -> throw CalcException(CalcError.SYNTAX)
                }
            }
        }

        /** Real powers, with rational odd-denominator exponents of negatives kept real: (−8)^(1/3) = −2. */
        private fun pow(b: Double, e: Double): Double {
            if (b >= 0 || e == floor(e)) return b.pow(e)
            if (!e.isFinite()) return Double.NaN
            // A negative base has a real power only for a rational exponent with an odd
            // denominator; the numerator's parity decides the sign.
            var q = 1L
            while (q <= 1000) {
                if (q % 2L != 0L) {
                    val p = round(e * q).toLong()
                    if (abs(e - p.toDouble() / q) < 1e-9) {
                        val mag = (-b).pow(e)
                        return if (p % 2L != 0L) -mag else mag
                    }
                }
                q++
            }
            return Double.NaN
        }

        private fun factorial(v: Double): Double {
            if (v < 0 || v != floor(v) || v > 170) return Double.NaN
            var r = 1.0
            for (i in 2..v.toInt()) r *= i
            return r
        }
    }
}

/**
 * What a graph row draws. Plain text is `y =` that function of x; with an `=` it is an equation,
 * which is still a plain function when one side is just `y` (`y = x²`, `x² = y`), and otherwise
 * a curve in x and y, drawn wherever both sides agree: `x² + y² = 9`, `x = 3`, `y² = x`.
 */
sealed interface Curve {
    data class Explicit(val plot: Plot) : Curve
    data class Implicit(val field: Field) : Curve

    companion object {
        fun compile(
            text: String,
            angle: AngleUnit = AngleUnit.RADIANS,
            params: Map<Char, Double> = emptyMap(),
            functions: List<UserFunction> = emptyList(),
        ): Curve? {
            val sides = text.split('=')
            if (sides.size == 1) return Plot.compile(text, angle, params, functions)?.let(::Explicit)
            if (sides.size != 2) return null
            val (left, right) = sides.map { it.trim() }
            if (left.isEmpty() || right.isEmpty()) return null
            if (left == "y") Plot.compile(right, angle, params, functions)?.let { return Explicit(it) }
            if (right == "y") Plot.compile(left, angle, params, functions)?.let { return Explicit(it) }
            val l = Field.compile(left, angle, params, functions = functions) ?: return null
            val r = Field.compile(right, angle, params, functions = functions) ?: return null
            return Implicit { x, y -> l.at(x, y) - r.at(x, y) }
        }

        /** The slider parameters [text] uses, in alphabetical order. */
        fun parameters(text: String, functions: List<UserFunction> = emptyList()): List<Char> = text.split('=').flatMap { side ->
            try {
                Tokenizer.tokenize(side, functions = functions).filterIsInstance<Token.Param>().map { it.name }
            } catch (e: CalcException) {
                emptyList()
            }
        }.distinct().sorted()
    }
}
