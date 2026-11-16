package com.nulldnx.launcher.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object MathEvaluator {

    private val df = DecimalFormat("0.######", DecimalFormatSymbols(Locale.US)).apply {
        isGroupingUsed = false
    }

    fun isMathExpression(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.length < 3) return false
        val hasDigit = trimmed.any { it.isDigit() }
        val hasOperator = trimmed.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '%' || it == 'x' || it == 'X' }
        if (!hasDigit || !hasOperator) return false

        // Ensure expression doesn't end with a bare trailing operator while typing
        val lastChar = trimmed.last()
        if (lastChar == '+' || lastChar == '-' || lastChar == '*' || lastChar == '/' || lastChar == 'x' || lastChar == 'X') {
            return false
        }

        // Should only contain valid math chars
        return trimmed.all {
            it.isDigit() || it == '.' || it == '+' || it == '-' || it == '*' || it == '/' ||
                    it == '%' || it == 'x' || it == 'X' || it == '(' || it == ')' || it == ' '
        }
    }

    fun evaluate(expression: String): String? {
        val sanitized = expression.replace("x", "*", ignoreCase = true).replace(" ", "")
        return try {
            val result = Parser(sanitized).parse()
            if (result.isInfinite() || result.isNaN()) null else df.format(result)
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) throw RuntimeException("Unexpected: " + ch.toChar())
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> {
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x /= divisor
                    }
                    eat('%'.code) -> x %= parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return +parseFactor()
            if (eat('-'.code)) return -parseFactor()

            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                eat(')'.code)
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw RuntimeException("Unexpected: " + ch.toChar())
            }

            return x
        }
    }
}
