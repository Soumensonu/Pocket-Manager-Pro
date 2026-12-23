package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode

sealed class CalcEvalResult {
    data class Value(val value: BigDecimal, val display: String, val plain: String) : CalcEvalResult()
    data object DivideByZero : CalcEvalResult()
    data object Empty : CalcEvalResult()
}

object CalculatorEngine {
    private val HUNDRED = BigDecimal(100)
    private const val INTERNAL_SCALE = 10
    private const val MAX_DISPLAY_SCALE = 8

    private sealed class Token {
        data class Num(val value: BigDecimal, val isPercent: Boolean) : Token()
        data class Op(val symbol: Char) : Token()
    }

    private fun isOperator(ch: Char): Boolean = ch == '+' || ch == '−' || ch == '-' || ch == '×' || ch == '*' || ch == '÷' || ch == '/'

    private fun normalizeOp(ch: Char): Char = when (ch) {
        '-' -> '−'
        '*' -> '×'
        '/' -> '÷'
        else -> ch
    }

    fun appendDigit(expr: String, digit: String): String {
        if (expr.endsWith("%")) return expr
        val segment = currentNumberSegment(expr)
        if (digit == "00") {
            if (segment.isEmpty() || segment == "0") return if (segment.isEmpty()) expr + "0" else expr
        }
        if (segment == "0" && digit != ".") {
            return expr.dropLast(1) + digit
        }
        return expr + digit
    }

    fun appendDecimal(expr: String): String {
        if (expr.endsWith("%")) return expr
        val segment = currentNumberSegment(expr)
        if (segment.contains('.')) return expr
        return if (segment.isEmpty()) expr + "0." else expr + "."
    }

    fun appendPercent(expr: String): String {
        if (expr.isEmpty()) return expr
        val last = expr.last()
        if (isOperator(last) || last == '%' || last == '.') return expr
        return expr + "%"
    }

    fun appendOperator(expr: String, rawOp: Char): String {
        val op = normalizeOp(rawOp)
        if (expr.isEmpty()) {
            return if (op == '−') "−" else ""
        }
        val last = expr.last()
        if (last == '.') {
            return expr.dropLast(1) + op
        }
        if (isOperator(last)) {
            // Avoid wiping out a leading unary minus
            if (expr.length == 1 && expr[0] == '−') return expr
            return expr.dropLast(1) + op
        }
        return expr + op
    }

    fun backspace(expr: String): String {
        return if (expr.isNotEmpty()) expr.dropLast(1) else ""
    }

    fun currentNumberSegment(expr: String): String {
        var i = expr.length - 1
        while (i >= 0 && !isOperator(expr[i])) {
            i--
        }
        return expr.substring(i + 1)
    }

    fun evaluate(expression: String): CalcEvalResult {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return CalcEvalResult.Empty

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty()) return CalcEvalResult.Empty

        // Strip trailing operator or dangling dot so live preview stays clean
        val usableTokens = if (tokens.last() is Token.Op) tokens.dropLast(1) else tokens
        if (usableTokens.isEmpty()) return CalcEvalResult.Empty

        val value = evalTokens(usableTokens) ?: return CalcEvalResult.DivideByZero
        val clean = cleanScale(value)
        return CalcEvalResult.Value(
            value = clean,
            display = formatDisplay(clean),
            plain = formatPlain(clean)
        )
    }

    private fun tokenize(input: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch.isWhitespace() || ch == ',' -> i++
                ch.isDigit() || ch == '.' || (isMinusUnary(input, i, out)) -> {
                    val sb = StringBuilder()
                    if (ch == '−' || ch == '-') {
                        sb.append('-')
                        i++
                    }
                    while (i < input.length && (input[i].isDigit() || input[i] == '.')) {
                        sb.append(input[i])
                        i++
                    }
                    var isPct = false
                    if (i < input.length && input[i] == '%') {
                        isPct = true
                        i++
                    }
                    val numStr = sb.toString()
                    if (numStr != "-" && numStr != "." && numStr != "-.") {
                        val parsed = runCatching { BigDecimal(numStr) }.getOrNull()
                        if (parsed != null) {
                            out.add(Token.Num(parsed, isPct))
                        }
                    }
                }
                isOperator(ch) -> {
                    out.add(Token.Op(normalizeOp(ch)))
                    i++
                }
                else -> i++
            }
        }
        return out
    }

    private fun isMinusUnary(input: String, index: Int, emitted: List<Token>): Boolean {
        val ch = input[index]
        if (ch != '−' && ch != '-') return false
        return emitted.isEmpty() || emitted.last() is Token.Op
    }

    private data class Term(
        val opBefore: Char, // '+' for first term, or '+' / '−'
        val value: BigDecimal,
        val isSinglePercent: Boolean,
        val rawPercent: BigDecimal
    )

    private fun evalTokens(tokens: List<Token>): BigDecimal? {
        // Group into additive terms (handles × / ÷ precedence before + / −)
        val terms = mutableListOf<Term>()
        var idx = 0
        var pendingAddOp = '+'

        while (idx < tokens.size) {
            val first = tokens[idx]
            if (first !is Token.Num) {
                idx++
                continue
            }
            val startIdx = idx
            var termVal = if (first.isPercent) {
                // Keep raw if it stands alone after + / −; otherwise convert immediately
                first.value
            } else {
                first.value
            }
            var factorCount = 1
            var firstIsPercent = first.isPercent
            idx++

            while (idx + 1 < tokens.size) {
                val opTok = tokens[idx]
                val nextTok = tokens[idx + 1]
                if (opTok is Token.Op && (opTok.symbol == '×' || opTok.symbol == '÷') && nextTok is Token.Num) {
                    if (factorCount == 1 && firstIsPercent) {
                        termVal = termVal.divide(HUNDRED, INTERNAL_SCALE, RoundingMode.HALF_UP)
                        firstIsPercent = false
                    }
                    val rhs = if (nextTok.isPercent) {
                        nextTok.value.divide(HUNDRED, INTERNAL_SCALE, RoundingMode.HALF_UP)
                    } else {
                        nextTok.value
                    }
                    termVal = if (opTok.symbol == '×') {
                        termVal.multiply(rhs)
                    } else {
                        if (rhs.compareTo(BigDecimal.ZERO) == 0) return null
                        termVal.divide(rhs, INTERNAL_SCALE, RoundingMode.HALF_UP)
                    }
                    factorCount++
                    idx += 2
                } else {
                    break
                }
            }

            val isSinglePct = (factorCount == 1 && firstIsPercent)
            val resolvedVal = if (isSinglePct && startIdx == 0) {
                // Standalone leading B% -> B / 100
                first.value.divide(HUNDRED, INTERNAL_SCALE, RoundingMode.HALF_UP)
            } else {
                termVal
            }
            terms.add(
                Term(
                    opBefore = pendingAddOp,
                    value = resolvedVal,
                    isSinglePercent = isSinglePct && startIdx > 0,
                    rawPercent = first.value
                )
            )

            if (idx < tokens.size) {
                val nextOp = tokens[idx]
                if (nextOp is Token.Op && (nextOp.symbol == '+' || nextOp.symbol == '−')) {
                    pendingAddOp = nextOp.symbol
                }
                idx++
            }
        }

        if (terms.isEmpty()) return null
        var acc = terms.first().value
        for (t in terms.drop(1)) {
            val delta = if (t.isSinglePercent) {
                acc.multiply(t.rawPercent).divide(HUNDRED, INTERNAL_SCALE, RoundingMode.HALF_UP)
            } else {
                t.value
            }
            acc = if (t.opBefore == '−') acc.subtract(delta) else acc.add(delta)
        }
        return acc
    }

    private fun cleanScale(value: BigDecimal): BigDecimal {
        if (value.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        return value
            .setScale(MAX_DISPLAY_SCALE, RoundingMode.HALF_UP)
            .stripTrailingZeros()
    }

    fun formatPlain(value: BigDecimal): String {
        val cleaned = cleanScale(value)
        return if (cleaned.compareTo(BigDecimal.ZERO) == 0) "0" else cleaned.toPlainString()
    }

    fun formatDisplay(value: BigDecimal): String {
        val plain = formatPlain(value)
        val negative = plain.startsWith("-")
        val unsigned = if (negative) plain.substring(1) else plain
        val parts = unsigned.split('.', limit = 2)
        val intGrouped = groupIndian(parts[0])
        val withFrac = if (parts.size == 2 && parts[1].isNotEmpty()) "$intGrouped.${parts[1]}" else intGrouped
        return if (negative && unsigned != "0") "−$withFrac" else withFrac
    }

    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val sb = StringBuilder()
        var rem = rest
        while (rem.length > 2) {
            sb.insert(0, "," + rem.takeLast(2))
            rem = rem.dropLast(2)
        }
        if (rem.isNotEmpty()) {
            sb.insert(0, rem)
        }
        return "$sb,$lastThree"
    }
}
