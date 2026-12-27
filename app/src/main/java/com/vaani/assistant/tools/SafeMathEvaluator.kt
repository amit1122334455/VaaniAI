package com.vaani.assistant.tools

import kotlin.math.pow

/**
 * Simple recursive-descent arithmetic evaluator (supports +, -, *, /, %, ^, parentheses).
 * Safe replacement for any script/eval engine.
 */
object SafeMathEvaluator {

    fun evaluate(expression: String): Double {
        val normalized = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace(",", "")
            .trim()
        require(normalized.isNotEmpty()) { "Empty expression" }
        val parser = Parser(normalized)
        val result = parser.parseExpression()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected character: ${parser.peek()}")
        }
        return result
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean {
            skipWhitespace()
            return pos >= src.length
        }

        fun peek(): Char = src[pos]

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun eat(expected: Char): Boolean {
            skipWhitespace()
            if (pos < src.length && src[pos] == expected) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                value = when {
                    eat('+') -> value + parseTerm()
                    eat('-') -> value - parseTerm()
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parsePower()
            while (true) {
                value = when {
                    eat('*') -> value * parsePower()
                    eat('/') -> {
                        val denom = parsePower()
                        require(denom != 0.0) { "Division by zero" }
                        value / denom
                    }
                    eat('%') -> value % parsePower()
                    else -> return value
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseFactor()
            return if (eat('^')) {
                base.pow(parsePower())
            } else {
                base
            }
        }

        private fun parseFactor(): Double {
            if (eat('+')) return parseFactor()
            if (eat('-')) return -parseFactor()
            if (eat('(')) {
                val value = parseExpression()
                require(eat(')')) { "Missing closing parenthesis" }
                return value
            }
            skipWhitespace()
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            require(start < pos) { "Expected number near position $pos" }
            return src.substring(start, pos).toDouble()
        }
    }
}
