package com.bernaferrari.calculator.domain.math

import com.bernaferrari.calculator.domain.model.AngleUnit

/**
 * The recursive-descent parser for the expression language, shared by [CalcEngine] (which
 * evaluates exactly) and [Plot] (which compiles to Doubles). Grammar, lowest to highest precedence:
 *
 *   additive       := multiplicative (('+' | '−') multiplicative)*
 *   multiplicative := unary (('×' | '÷') unary | <implicit ×> power)*
 *   unary          := ('−' | '+') unary | power
 *   power          := postfix ('^' unary)?            right-associative, so 2^3^2 = 2^9
 *   postfix        := primary ('!' | '%' | '²' | '³' | '⁻¹')*
 *   primary        := number | π | e | '(' additive ')' | function '(' additive ')' | ('√' | '∛') ('−' | '+')* postfix
 *
 * Missing closing parentheses at the end are closed automatically. With [allowVariables],
 * plotting variables and slider parameters parse into [Expression.Var] and [Expression.Param];
 * without it they are a syntax error, as in the calculator.
 */
internal class ExpressionParser(
    private val tokens: List<Token>,
    private val angle: AngleUnit,
    private val allowVariables: Boolean = false,
    private val checkCancelled: () -> Unit = {},
    private val onRadical: ((mark: Int, end: Int) -> Unit)? = null,
) {
    private var pos = 0

    private fun peek(): Token? = tokens.getOrNull(pos)

    private fun next(): Token {
        checkCancelled()
        return tokens.getOrNull(pos++) ?: throw CalcException(CalcError.SYNTAX)
    }

    fun parseAll(): Expression {
        val value = additive()
        if (pos != tokens.size) throw CalcException(CalcError.SYNTAX)
        return value
    }

    private fun additive(): Expression {
        var left = multiplicative()
        while (true) {
            val op = (peek() as? Token.Op)?.symbol
            if (op != '+' && op != '−') break
            pos++
            val right = multiplicative()
            left = Expression.Binary(op, left, right)
        }
        return left
    }

    private fun multiplicative(): Expression {
        var left = unary()
        while (true) {
            val token = peek()
            when {
                token is Token.Op && token.symbol == '×' -> {
                    pos++
                    left = Expression.Binary('×', left, unary())
                }
                token is Token.Op && token.symbol == '÷' -> {
                    pos++
                    left = Expression.Binary('÷', left, unary())
                }
                token != null && token.startsOperand() -> {
                    left = Expression.Binary('×', left, power())
                }
                else -> return left
            }
        }
    }

    private fun unary(): Expression {
        val token = peek()
        if (token is Token.Op && token.symbol == '−') {
            pos++
            val inner = unary()
            return Expression.Unary("−", inner)
        }
        if (token is Token.Op && token.symbol == '+') {
            pos++
            return unary()
        }
        return power()
    }

    private fun power(): Expression {
        val base = postfix()
        val token = peek()
        if (token is Token.Op && token.symbol == '^') {
            pos++
            if (peek() == null) throw CalcException(CalcError.SYNTAX)
            val exponent = unary()
            return Expression.Binary('^', base, exponent)
        }
        return base
    }

    private fun postfix(): Expression {
        var value = primary()
        while (true) {
            val token = peek() as? Token.Postfix ?: return value
            pos++
            checkCancelled()
            value = Expression.Unary(token.symbol, value)
        }
    }

    private fun primary(): Expression {
        return when (val token = next()) {
            is Token.Num -> token.tree?.let { if (it.isPercent()) Expression.Unary("group", it) else it } ?: Expression.Number(
                token.value.unscaled.toString(), token.value.scale(), Expression.encodeRadius(token.error), token.symbolic?.save(),
            )
            is Token.Const -> Expression.Constant(token.name)
            is Token.Var -> if (allowVariables) Expression.Var(token.name) else throw CalcException(CalcError.SYNTAX)
            is Token.Param -> if (allowVariables) Expression.Param(token.name) else throw CalcException(CalcError.SYNTAX)
            is Token.LParen -> group().let { if (it.isPercent()) Expression.Unary("group", it) else it }
            is Token.Func -> {
                val arg = if (peek() is Token.LParen) {
                    pos++
                    group()
                } else {
                    power()
                }
                if (token.name == "exp") Expression.Binary('^', Expression.Constant("e"), arg)
                else Expression.Call(token.name, arg, angle)
            }
            is Token.Root -> radical(token)
            else -> throw CalcException(CalcError.SYNTAX)
        }
    }

    private fun radical(token: Token.Root): Expression {
        val mark = pos - 1
        try {
            return Expression.Unary(if (token.degree == 2) "√" else "∛", signedPostfix())
        } finally {
            val end = pos.coerceAtMost(tokens.size)
            if (onRadical != null && (mark + 1 until end).any { tokens[it].startsOperand() }) onRadical.invoke(mark, end)
        }
    }

    /** Signs in front of a root's operand, as the keypad offers them: `∛−8` is `∛(−8)`, and the
     * root keeps postfix precedence so `∛−8^2` is `(∛−8)^2`. */
    private fun signedPostfix(): Expression {
        var negate = false
        while (true) {
            when ((peek() as? Token.Op)?.symbol) {
                '−' -> negate = !negate
                '+' -> Unit
                else -> break
            }
            next()
        }
        val arg = postfix()
        return if (negate) Expression.Unary("−", arg) else arg
    }

    /** Parses the inside of a parenthesis; the closing one is optional at the very end. */
    private fun group(): Expression {
        if (peek() == null) throw CalcException(CalcError.SYNTAX)
        val inner = additive()
        when (peek()) {
            is Token.RParen -> pos++
            null -> Unit
            else -> throw CalcException(CalcError.SYNTAX)
        }
        return inner
    }

    private fun Token.startsOperand(): Boolean =
        this is Token.Num || this is Token.Const || this is Token.LParen || this is Token.Func || this is Token.Root ||
            (allowVariables && (this is Token.Var || this is Token.Param))
}

/** The root glyph offset through the end of its radicand, in the unformatted text. */
internal fun radicalRanges(text: String, functions: List<UserFunction>): List<IntRange> {
    if (text.none { it == '√' || it == '∛' }) return emptyList()
    val offsets = mutableListOf<IntRange>()
    val tokens = Tokenizer.locatedTokens(text, functions, offsets)
    val result = mutableListOf<IntRange>()
    try {
        ExpressionParser(tokens, AngleUnit.DEGREES, allowVariables = true, onRadical = { mark, end ->
            result += offsets[mark].first..offsets[end - 1].last
        }).parseAll()
    } catch (_: CalcException) {
        // Roots visited before the unfinished part still have their scope.
    }
    return result
}
