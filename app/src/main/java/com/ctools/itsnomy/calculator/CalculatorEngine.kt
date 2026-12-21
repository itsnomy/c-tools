package com.ctools.itsnomy.calculator

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*

/**
 * Recursive-descent math expression evaluator supporting both simple arithmetic
 * and scientific functions (trig in DEG/RAD, inverse trig, logs, powers, factorial, constants).
 */
object CalculatorEngine {

    sealed class EvalResult {
        data class Success(val value: Double, val formatted: String) : EvalResult()
        data class Error(val message: String) : EvalResult()
    }

    fun evaluate(rawExpression: String, isDegreeMode: Boolean): EvalResult {
        val cleaned = rawExpression.trim()
        if (cleaned.isEmpty()) return EvalResult.Success(0.0, "0")

        return try {
            val tokens = tokenize(cleaned)
            if (tokens.isEmpty()) return EvalResult.Success(0.0, "0")
            val parser = Parser(tokens, isDegreeMode)
            val result = parser.parseExpression()
            if (parser.hasMore()) {
                return EvalResult.Error("Syntax error")
            }
            if (result.isNaN()) return EvalResult.Error("Undefined")
            if (result.isInfinite()) return EvalResult.Error("Overflow / ÷0")
            EvalResult.Success(result, formatNumber(result))
        } catch (e: ArithmeticException) {
            EvalResult.Error(e.message ?: "Math error")
        } catch (e: IllegalArgumentException) {
            EvalResult.Error(e.message ?: "Syntax error")
        } catch (_: Exception) {
            EvalResult.Error("Error")
        }
    }

    fun formatNumber(value: Double): String {
        if (value == 0.0) return "0"
        val absVal = abs(value)
        if (absVal >= 1e12 || (absVal > 0 && absVal < 1e-9)) {
            val bd = BigDecimal(value, MathContext(10)).stripTrailingZeros()
            return bd.toString()
        }
        val bd = BigDecimal(value, MathContext(12)).stripTrailingZeros()
        val str = bd.toPlainString()
        return if (str == "-0") "0" else str
    }

    private sealed class Token {
        data class Number(val value: Double) : Token()
        data class Ident(val name: String) : Token()
        data class Op(val ch: Char) : Token()
        object LParen : Token()
        object RParen : Token()
    }

    private fun tokenize(expr: String): List<Token> {
        val raw = mutableListOf<Token>()
        var i = 0
        val n = expr.length
        while (i < n) {
            val c = expr[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var hasDot = (c == '.')
                    i++
                    while (i < n) {
                        val ch = expr[i]
                        if (ch.isDigit()) {
                            i++
                        } else if (ch == '.' && !hasDot) {
                            hasDot = true
                            i++
                        } else if ((ch == 'E' || ch == 'e') && i + 1 < n &&
                            (expr[i + 1].isDigit() || expr[i + 1] == '+' || expr[i + 1] == '-')
                        ) {
                            // Scientific notation inside a literal (e.g. 1.2E-5)
                            i++
                            if (expr[i] == '+' || expr[i] == '-') i++
                        } else {
                            break
                        }
                    }
                    val numStr = expr.substring(start, i)
                    val num = numStr.toDoubleOrNull()
                        ?: throw IllegalArgumentException("Invalid number")
                    raw.add(Token.Number(num))
                }
                c == 'π' -> {
                    raw.add(Token.Number(Math.PI))
                    i++
                }
                c == '√' -> {
                    raw.add(Token.Ident("sqrt"))
                    i++
                }
                c.isLetter() -> {
                    val start = i
                    while (i < n && (expr[i].isLetterOrDigit())) i++
                    val ident = expr.substring(start, i).lowercase()
                    when (ident) {
                        "pi" -> raw.add(Token.Number(Math.PI))
                        "e" -> raw.add(Token.Number(Math.E))
                        else -> raw.add(Token.Ident(ident))
                    }
                }
                c == '(' -> {
                    raw.add(Token.LParen)
                    i++
                }
                c == ')' -> {
                    raw.add(Token.RParen)
                    i++
                }
                c == '×' || c == '*' -> {
                    raw.add(Token.Op('*'))
                    i++
                }
                c == '÷' || c == '/' -> {
                    raw.add(Token.Op('/'))
                    i++
                }
                c == '−' || c == '-' -> {
                    raw.add(Token.Op('-'))
                    i++
                }
                c == '+' || c == '^' || c == '%' || c == '!' -> {
                    raw.add(Token.Op(c))
                    i++
                }
                else -> throw IllegalArgumentException("Unknown symbol: $c")
            }
        }

        // Insert implicit multiplication where appropriate
        val result = mutableListOf<Token>()
        for (idx in raw.indices) {
            val curr = raw[idx]
            if (idx > 0) {
                val prev = raw[idx - 1]
                val prevEndsValue = prev is Token.Number || prev is Token.RParen ||
                    (prev is Token.Op && (prev.ch == '!' || prev.ch == '%'))
                val currStartsValue = curr is Token.Number || curr is Token.LParen || curr is Token.Ident
                if (prevEndsValue && currStartsValue) {
                    result.add(Token.Op('*'))
                }
            }
            result.add(curr)
        }
        return result
    }

    private class Parser(
        private val tokens: List<Token>,
        private val isDegreeMode: Boolean
    ) {
        private var pos = 0

        fun hasMore(): Boolean = pos < tokens.size

        private fun peek(): Token? = tokens.getOrNull(pos)
        private fun consume(): Token = tokens[pos++]

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.ch == '+' || t.ch == '-')) {
                    consume()
                    val right = parseTerm()
                    left = if (t.ch == '+') left + right else left - right
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.ch == '*' || t.ch == '/')) {
                    consume()
                    val right = parsePower()
                    if (t.ch == '*') {
                        left *= right
                    } else {
                        if (right == 0.0) throw ArithmeticException("Divide by zero")
                        left /= right
                    }
                } else {
                    break
                }
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            val t = peek()
            return if (t is Token.Op && t.ch == '^') {
                consume()
                val exp = parsePower() // Right-associative
                base.pow(exp)
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            val t = peek()
            if (t is Token.Op && (t.ch == '+' || t.ch == '-')) {
                consume()
                val v = parseUnary()
                return if (t.ch == '-') -v else v
            }
            return parsePostfix()
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.ch == '!' || t.ch == '%')) {
                    consume()
                    value = if (t.ch == '%') {
                        value / 100.0
                    } else {
                        factorial(value)
                    }
                } else {
                    break
                }
            }
            return value
        }

        private fun parsePrimary(): Double {
            val t = peek() ?: throw IllegalArgumentException("Incomplete expression")
            return when (t) {
                is Token.Number -> {
                    consume()
                    t.value
                }
                is Token.LParen -> {
                    consume()
                    val v = parseExpression()
                    if (peek() is Token.RParen) {
                        consume()
                    }
                    // Allow auto-closing unmatched '(' at end of expression
                    v
                }
                is Token.Ident -> {
                    consume()
                    val arg = if (peek() is Token.LParen) {
                        consume()
                        val inner = parseExpression()
                        if (peek() is Token.RParen) consume()
                        inner
                    } else {
                        parseUnary()
                    }
                    applyFunction(t.name, arg)
                }
                else -> throw IllegalArgumentException("Unexpected token")
            }
        }

        private companion object {
            const val DOMAIN_EPS = 1e-12
        }

        private fun applyFunction(name: String, arg: Double): Double {
            val toRad = if (isDegreeMode) Math.toRadians(arg) else arg
            return when (name) {
                "sin" -> {
                    val res = sin(toRad)
                    if (abs(res) < 1e-15) 0.0 else res
                }
                "cos" -> {
                    val res = cos(toRad)
                    if (abs(res) < 1e-15) 0.0 else res
                }
                "tan" -> {
                    val c = cos(toRad)
                    if (abs(c) < 1e-15) throw ArithmeticException("Undefined")
                    val res = tan(toRad)
                    if (abs(res) < 1e-15) 0.0 else res
                }
                "asin" -> {
                    val input = inverseTrigInput(name, arg)
                    val rad = asin(input)
                    if (isDegreeMode) Math.toDegrees(rad) else rad
                }
                "acos" -> {
                    val input = inverseTrigInput(name, arg)
                    val rad = acos(input)
                    if (isDegreeMode) Math.toDegrees(rad) else rad
                }
                "atan" -> {
                    val rad = atan(arg)
                    if (isDegreeMode) Math.toDegrees(rad) else rad
                }
                "ln" -> {
                    if (arg <= 0.0) throw ArithmeticException("Domain error (x > 0)")
                    ln(arg)
                }
                "log" -> {
                    if (arg <= 0.0) throw ArithmeticException("Domain error (x > 0)")
                    log10(arg)
                }
                "sqrt" -> {
                    if (arg < -DOMAIN_EPS) throw ArithmeticException("Domain error (x ≥ 0)")
                    sqrt(arg.coerceAtLeast(0.0))
                }
                "abs" -> abs(arg)
                else -> throw IllegalArgumentException("Unknown function: $name")
            }
        }

        private fun inverseTrigInput(name: String, arg: Double): Double {
            // Inverse sine/cosine take a ratio, not an angle, in both DEG and RAD modes.
            // Only tolerate a few floating-point rounding steps beyond the endpoints;
            // clamping arbitrary values silently produces incorrect endpoint angles.
            val roundingTolerance = 4 * Math.ulp(1.0)
            if (!arg.isFinite() || arg < -1.0 - roundingTolerance || arg > 1.0 + roundingTolerance) {
                throw ArithmeticException("$name input must be between -1 and 1")
            }
            return arg.coerceIn(-1.0, 1.0)
        }

        private fun factorial(x: Double): Double {
            if (x < 0.0 || x != floor(x)) throw ArithmeticException("Invalid factorial")
            if (x > 170.0) throw ArithmeticException("Overflow")
            var acc = 1.0
            for (k in 2..x.toInt()) acc *= k
            return acc
        }
    }
}
