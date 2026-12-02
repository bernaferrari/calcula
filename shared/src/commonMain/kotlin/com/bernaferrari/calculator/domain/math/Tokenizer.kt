package com.bernaferrari.calculator.domain.math


internal sealed interface Token {
    data class Num(val value: Decimal, val error: Decimal? = Decimal.ZERO, val symbolic: SymbolicNumber? = null, val tree: Expression? = null) : Token
    data class Op(val symbol: Char) : Token
    data class Postfix(val symbol: String) : Token
    data class Func(val name: String) : Token
    data class Const(val name: String) : Token
    data class Root(val degree: Int) : Token
    data object LParen : Token
    data object RParen : Token
    /** A plotting variable, `x` or `y`; only meaningful to [Plot]. */
    data class Var(val name: Char) : Token
    /** A graph's slider parameter, `a` to `d`; only meaningful to [Plot]. */
    data class Param(val name: Char) : Token
}

/**
 * The expression language uses the same characters the user sees: `−` `×` `÷` `π` `√` `²` `sin⁻¹(`.
 * ASCII aliases (`-`, `*`, `/`) are accepted too so pasted text works.
 */
internal object Tokenizer {
    /**
     * Longest names first so `sinh⁻¹` wins over `sinh`, `sinh` over `sin` and `log₂` over `log`. The tokenizer
     * also recognizes the parenthesized `exp(` alias before the constant `e`.
     */
    val FUNCTIONS = listOf(
        "sinh⁻¹", "cosh⁻¹", "tanh⁻¹", "sin⁻¹", "cos⁻¹", "tan⁻¹", "floor", "round", "sinh", "cosh", "tanh", "ceil", "log₂", "sin", "cos", "tan", "sec", "csc", "cot", "sgn", "log", "abs", "ln", "exp",
    )

    /** The graph's slider parameters, in the order they are handed out. */
    const val PARAMETERS = "abcd"

    const val BOUND_ANSWER = '\uE000'

    const val BOUND_LAST = '\uE0FF'

    fun tokenize(raw: String, answer: Token.Num? = null, functions: List<UserFunction> = emptyList(), additionalAnswers: List<Token.Num> = emptyList()): List<Token> {
        // The person's own functions are rewritten into what they mean first.
        val input = UserFunctions.expand(raw, functions)
        ExpressionLimits.check(input)
        return buildList { scan(input, answer, additionalAnswers, this) }
    }

    /** Source offsets for display. Keep custom calls intact and retain the readable prefix while editing. */
    fun locatedTokens(raw: String, functions: List<UserFunction>, ranges: MutableList<IntRange>): List<Token> {
        val tokens = mutableListOf<Token>()
        try {
            ExpressionLimits.check(raw)
            scan(raw, null, emptyList(), tokens, functions.sortedByDescending { it.name.length }) { ranges += it }
        } catch (_: CalcException) {
            // The last part of the expression may still be incomplete.
        }
        return tokens
    }

    private fun scan(
        input: String,
        answer: Token.Num?,
        additionalAnswers: List<Token.Num>,
        tokens: MutableList<Token>,
        sourceFunctions: List<UserFunction> = emptyList(),
        onToken: ((IntRange) -> Unit)? = null,
    ) {
        var i = 0
        while (i < input.length) {
            if (tokens.size >= 256) throw CalcException(CalcError.SYNTAX)
            val start = i
            val c = input[i]
            val sourceFunction = if (sourceFunctions.isEmpty()) null else UserFunctions.callAt(input, i, sourceFunctions)
            when {
                c.isWhitespace() -> { i++; continue }
                sourceFunction != null -> { tokens += Token.Func(sourceFunction.name); i += sourceFunction.name.length }
                c in BOUND_ANSWER..BOUND_LAST -> {
                    val index = c - BOUND_ANSWER
                    tokens += (if (index == 0) answer else additionalAnswers.getOrNull(index - 1)) ?: throw CalcException(CalcError.SYNTAX)
                    i++
                }
                c in '0'..'9' || c == '.' -> {
                    // A gap inside digits is ambiguous without the input locale.
                    if (tokens.lastOrNull() is Token.Num) throw CalcException(CalcError.SYNTAX)
                    val end = numberEnd(input, i)
                    tokens += Token.Num(parseNumber(input.substring(i, end)))
                    i = end
                }
                c == '+' -> { tokens += Token.Op('+'); i++ }
                c == '−' || c == '-' -> { tokens += Token.Op('−'); i++ }
                c == '×' || c == '*' -> { tokens += Token.Op('×'); i++ }
                c == '÷' || c == '/' -> { tokens += Token.Op('÷'); i++ }
                c == '^' -> { tokens += Token.Op('^'); i++ }
                c == '(' -> { tokens += Token.LParen; i++ }
                c == ')' -> { tokens += Token.RParen; i++ }
                c == '!' || c == '%' || c == '²' || c == '³' -> { tokens += Token.Postfix(c.toString()); i++ }
                input.startsWith("⁻¹", i) -> { tokens += Token.Postfix("⁻¹"); i += 2 }
                c == '√' -> { tokens += Token.Root(2); i++ }
                c == '∛' -> { tokens += Token.Root(3); i++ }
                c == 'π' -> { tokens += Token.Const("π"); i++ }
                input.startsWith("exp(", i) -> { tokens += Token.Func("exp"); i += 3 }
                c == 'e' -> { tokens += Token.Const("e"); i++ }
                c == 'x' || c == 'y' -> { tokens += Token.Var(c); i++ }
                else -> {
                    val name = functionAt(input, i)
                    when {
                        name != null -> { tokens += Token.Func(name); i += name.length }
                        c in PARAMETERS -> { tokens += Token.Param(c); i++ }
                        else -> throw CalcException(CalcError.SYNTAX)
                    }
                }
            }
            onToken?.invoke(start until i)
        }
    }

    /**
     * The function name starting at [i], if any. Names that begin with a parameter letter (`abs`,
     * `cos`) only count when their `(` follows, so `a` then `b` then `sin(` reads `a·b·sin(`.
     */
    fun functionAt(input: String, i: Int): String? = FUNCTIONS.firstOrNull {
        input.startsWith(it, i) && (it[0] !in PARAMETERS || input.getOrNull(i + it.length) == '(')
    }

    /** A number is digits with an optional fraction and an optional `E±n` exponent. */
    fun numberEnd(input: String, start: Int): Int {
        var i = start
        while (i < input.length && (input[i] in '0'..'9' || input[i] == '.')) i++
        if (i < input.length && input[i] == 'E') {
            var j = i + 1
            if (j < input.length && input[j] in "+−-") j++
            if (j < input.length && input[j] in '0'..'9') {
                while (j < input.length && input[j] in '0'..'9') j++
                i = j
            }
        }
        return i
    }

    private fun parseNumber(text: String): Decimal {
        if (text.substringBefore('E').none { it in '0'..'9' }) throw CalcException(CalcError.SYNTAX)
        val normalized = text.replace('−', '-').let { if (it.startsWith(".")) "0$it" else it }
        if (normalized.count { it == '.' } > 1) throw CalcException(CalcError.SYNTAX)
        return try {
            Decimal(normalized.removeSuffix("."))
        } catch (e: IllegalArgumentException) {
            throw CalcException(CalcError.SYNTAX)
        }
    }
}
