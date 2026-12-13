package com.ankityadav.yadu.intelligence

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class SmartMathResult(
    val category: String,
    val shortAnswer: String,
    val explanationEn: String,
    val explanationHi: String
)

/**
 * Deterministic Smart Mathematics Engine (zero cloud/LLM token cost).
 * Handles arithmetic, scientific expressions, percentages, fractions,
 * linear & quadratic equations, polynomial derivatives & definite integrals,
 * and unit conversions completely offline.
 */
object SmartMathEngine {

    fun solve(rawInput: String): SmartMathResult? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        solvePercentage(trimmed)?.let { return it }
        solveCalculus(trimmed)?.let { return it }
        solveEquation(trimmed)?.let { return it }

        val cleanedExpr = trimmed
            .replace(Regex("(?i)^(?:calculate|compute|solve|evaluate|what\\s+is|kitna\\s+hota\\s+hai|kitna\\s+hai)\\s+"), "")
            .replace(Regex("[?=]+$"), "")
            .trim()

        solveFraction(cleanedExpr)?.let { return it }

        evaluateExpression(cleanedExpr)?.let { value ->
            val ans = formatNum(value)
            val isScientific = Regex("(?i)(sin|cos|tan|sqrt|log|ln|abs|!|\\^|pi|π)").containsMatchIn(cleanedExpr)
            return SmartMathResult(
                category = if (isScientific) "scientific" else "arithmetic",
                shortAnswer = ans,
                explanationEn = "$cleanedExpr = $ans.",
                explanationHi = "$cleanedExpr ka jawab $ans hai."
            )
        }
        return null
    }

    fun convertUnits(rawInput: String): String? {
        val m = Regex("(\\d+(?:\\.\\d+)?)\\s*([a-z°]+)\\s+(?:to|in|into|mein)\\s+([a-z°]+)", RegexOption.IGNORE_CASE)
            .find(rawInput) ?: return null
        val amount = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = m.groupValues[2].lowercase(Locale.ENGLISH).removePrefix("°")
        val to = m.groupValues[3].lowercase(Locale.ENGLISH).removePrefix("°")

        if ((from == "c" || from == "celsius") && (to == "f" || to == "fahrenheit")) {
            val out = ((amount * 9.0 / 5.0 + 32.0) * 100.0).roundToInt() / 100.0
            return "$amount°C is $out°F"
        }
        if ((from == "f" || from == "fahrenheit") && (to == "c" || to == "celsius")) {
            val out = (((amount - 32.0) * 5.0 / 9.0) * 100.0).roundToInt() / 100.0
            return "$amount°F is $out°C"
        }

        val tables = listOf(
            mapOf("km" to (1000.0 to "km"), "kilometers" to (1000.0 to "km"), "m" to (1.0 to "m"), "meters" to (1.0 to "m"),
                "cm" to (0.01 to "cm"), "mm" to (0.001 to "mm"), "mile" to (1609.344 to "mi"), "miles" to (1609.344 to "mi"),
                "mi" to (1609.344 to "mi"), "ft" to (0.3048 to "ft"), "feet" to (0.3048 to "ft")),
            mapOf("kg" to (1.0 to "kg"), "kilograms" to (1.0 to "kg"), "g" to (0.001 to "g"), "grams" to (0.001 to "g"),
                "lb" to (0.45359237 to "lb"), "lbs" to (0.45359237 to "lb")),
            mapOf("kb" to ((1.0 / 1024.0) to "KB"), "mb" to (1.0 to "MB"), "gb" to (1024.0 to "GB"), "tb" to ((1024.0 * 1024.0) to "TB")),
            mapOf("sec" to (1.0 to "sec"), "seconds" to (1.0 to "sec"), "min" to (60.0 to "min"), "minutes" to (60.0 to "min"),
                "hr" to (3600.0 to "hr"), "hours" to (3600.0 to "hr"), "day" to (86400.0 to "days"), "days" to (86400.0 to "days"))
        )

        for (table in tables) {
            val f = table[from]
            val t = table[to]
            if (f != null && t != null) {
                val out = formatNum((amount * f.first) / t.first)
                return "$amount ${f.second} is $out ${t.second}"
            }
        }
        return null
    }

    private fun solvePercentage(raw: String): SmartMathResult? {
        val pctOf = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent)\\s*(?:of|ka)\\s*(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
            .find(raw)
        if (pctOf != null) {
            val p = pctOf.groupValues[1].toDoubleOrNull() ?: return null
            val base = pctOf.groupValues[2].toDoubleOrNull() ?: return null
            val ans = formatNum((p / 100.0) * base)
            return SmartMathResult(
                category = "percentage",
                shortAnswer = ans,
                explanationEn = "$p% of $base = $ans.",
                explanationHi = "$base ka $p% = $ans hota hai."
            )
        }
        val adj = Regex("(\\d+(?:\\.\\d+)?)\\s*([+-])\\s*(\\d+(?:\\.\\d+)?)\\s*%").find(raw)
        if (adj != null) {
            val base = adj.groupValues[1].toDoubleOrNull() ?: return null
            val sign = if (adj.groupValues[2] == "-") -1 else 1
            val pct = adj.groupValues[3].toDoubleOrNull() ?: return null
            val ans = formatNum(base + sign * (base * pct / 100.0))
            return SmartMathResult(
                category = "percentage",
                shortAnswer = ans,
                explanationEn = "$base ${adj.groupValues[2]} $pct% = $ans.",
                explanationHi = "$base ${adj.groupValues[2]} $pct% = $ans hota hai."
            )
        }
        return null
    }

    private fun solveFraction(raw: String): SmartMathResult? {
        val m = Regex("^(-?\\d+)\\s*/\\s*(\\d+)\\s*([+\\-*/])\\s*(-?\\d+)\\s*/\\s*(\\d+)$").find(raw.trim()) ?: return null
        val n1 = m.groupValues[1].toLongOrNull() ?: return null
        val d1 = m.groupValues[2].toLongOrNull() ?: return null
        val op = m.groupValues[3]
        val n2 = m.groupValues[4].toLongOrNull() ?: return null
        val d2 = m.groupValues[5].toLongOrNull() ?: return null
        if (d1 == 0L || d2 == 0L) return null

        var num = 0L
        var den = 1L
        when (op) {
            "+" -> { num = n1 * d2 + n2 * d1; den = d1 * d2 }
            "-" -> { num = n1 * d2 - n2 * d1; den = d1 * d2 }
            "*" -> { num = n1 * n2; den = d1 * d2 }
            "/" -> { if (n2 == 0L) return null; num = n1 * d2; den = d1 * n2 }
        }
        if (den < 0) { num = -num; den = -den }
        val g = gcd(num, den)
        val sn = num / g
        val sd = den / g
        val frac = if (sd == 1L) "$sn" else "$sn/$sd"
        val dec = formatNum(sn.toDouble() / sd.toDouble())
        return SmartMathResult(
            category = "fraction",
            shortAnswer = "$frac ($dec)",
            explanationEn = "$n1/$d1 $op $n2/$d2 = $frac (decimal $dec).",
            explanationHi = "$n1/$d1 $op $n2/$d2 ka exact answer $frac ($dec) hai."
        )
    }

    private fun parseQuadraticSide(expr: String): DoubleArray? {
        var clean = expr.lowercase(Locale.ENGLISH)
            .replace("²", "^2")
            .replace(" ", "")
            .replace("−", "-")
        if (clean.isEmpty() || !Regex("^[0-9x.+\\-^*]+$").matches(clean)) return null
        if (clean[0] != '+' && clean[0] != '-') clean = "+$clean"
        val terms = Regex("[+-][^+-]+").findAll(clean).map { it.value }.toList()
        if (terms.isEmpty()) return null
        var c0 = 0.0
        var c1 = 0.0
        var c2 = 0.0
        for (rawT in terms) {
            val t = rawT.replace("*", "")
            when {
                t.contains("x^2") -> {
                    val cs = t.replace("x^2", "")
                    val c = when (cs) { "+", "" -> 1.0; "-" -> -1.0; else -> cs.toDoubleOrNull() ?: return null }
                    c2 += c
                }
                t.contains("x") -> {
                    if (t.contains("^")) return null
                    val cs = t.replace("x", "")
                    val c = when (cs) { "+", "" -> 1.0; "-" -> -1.0; else -> cs.toDoubleOrNull() ?: return null }
                    c1 += c
                }
                else -> c0 += t.toDoubleOrNull() ?: return null
            }
        }
        return doubleArrayOf(c0, c1, c2)
    }

    private fun solveEquation(raw: String): SmartMathResult? {
        val cleaned = raw.replace(Regex("(?i)^(?:solve|calculate|find\\s+x\\s+(?:in|for)|equation)[:\\s-]*"), "").trim()
        if (!cleaned.contains("=") || !cleaned.contains("x", ignoreCase = true)) return null
        val parts = cleaned.split("=")
        if (parts.size != 2) return null
        val left = parseQuadraticSide(parts[0]) ?: return null
        val right = parseQuadraticSide(parts[1]) ?: return null
        val c = left[0] - right[0]
        val b = left[1] - right[1]
        val a = left[2] - right[2]

        if (abs(a) < 1e-9) {
            if (abs(b) < 1e-9) {
                val inf = abs(c) < 1e-9
                return SmartMathResult(
                    category = "linear_equation",
                    shortAnswer = if (inf) "Infinite solutions" else "No solution",
                    explanationEn = if (inf) "Identity equation: infinite solutions." else "No solution.",
                    explanationHi = if (inf) "Is equation ke infinite solutions hain." else "Iska koi solution nahi hai."
                )
            }
            val ans = formatNum(-c / b)
            return SmartMathResult(
                category = "linear_equation",
                shortAnswer = "x = $ans",
                explanationEn = "Solving linear equation gives x = $ans.",
                explanationHi = "Linear equation solve karne par x = $ans mila."
            )
        }

        val disc = b * b - 4 * a * c
        return when {
            disc > 1e-9 -> {
                val r1 = formatNum((-b + sqrt(disc)) / (2 * a))
                val r2 = formatNum((-b - sqrt(disc)) / (2 * a))
                SmartMathResult(
                    category = "quadratic_equation",
                    shortAnswer = "x = $r1, $r2",
                    explanationEn = "Discriminant D = ${formatNum(disc)}. Roots: x₁ = $r1, x₂ = $r2.",
                    explanationHi = "Quadratic formula se D = ${formatNum(disc)}. Roots mile: x = $r1 aur x = $r2."
                )
            }
            abs(disc) <= 1e-9 -> {
                val r = formatNum(-b / (2 * a))
                SmartMathResult(
                    category = "quadratic_equation",
                    shortAnswer = "x = $r",
                    explanationEn = "Repeated real root: x = $r.",
                    explanationHi = "Discriminant D = 0 hai, isliye root x = $r hai."
                )
            }
            else -> {
                val realP = formatNum(-b / (2 * a))
                val imagP = formatNum(sqrt(-disc) / abs(2 * a))
                SmartMathResult(
                    category = "quadratic_equation",
                    shortAnswer = "x = $realP ± ${imagP}i",
                    explanationEn = "Complex roots: $realP ± ${imagP}i.",
                    explanationHi = "Complex roots mile: $realP ± ${imagP}i."
                )
            }
        }
    }

    private data class PolyTerm(val coeff: Double, val power: Double)

    private fun parsePoly(expr: String): List<PolyTerm>? {
        var clean = expr.lowercase(Locale.ENGLISH)
            .replace("²", "^2")
            .replace("³", "^3")
            .replace(" ", "")
            .replace("*", "")
        if (clean.isEmpty() || !Regex("^[0-9x.+\\-^]+$").matches(clean)) return null
        if (clean[0] != '+' && clean[0] != '-') clean = "+$clean"
        val rawTerms = Regex("[+-][^+-]+").findAll(clean).map { it.value }.toList()
        if (rawTerms.isEmpty()) return null
        return rawTerms.mapNotNull { t ->
            when {
                t.contains("x^") -> {
                    val split = t.split("x^")
                    val c = when (split[0]) { "+", "" -> 1.0; "-" -> -1.0; else -> split[0].toDoubleOrNull() ?: return null }
                    val p = split[1].toDoubleOrNull() ?: return null
                    PolyTerm(c, p)
                }
                t.contains("x") -> {
                    val cs = t.replace("x", "")
                    val c = when (cs) { "+", "" -> 1.0; "-" -> -1.0; else -> cs.toDoubleOrNull() ?: return null }
                    PolyTerm(c, 1.0)
                }
                else -> PolyTerm(t.toDoubleOrNull() ?: return null, 0.0)
            }
        }
    }

    private fun formatPoly(terms: List<PolyTerm>): String {
        val nonZero = terms.filter { abs(it.coeff) > 1e-9 }
        if (nonZero.isEmpty()) return "0"
        return nonZero.mapIndexed { idx, t ->
            val sign = if (t.coeff < 0) "-" else if (idx == 0) "" else "+"
            val absC = abs(t.coeff)
            val cStr = if (t.power == 0.0 || abs(absC - 1.0) > 1e-9) formatNum(absC) else ""
            val xPart = when {
                t.power == 0.0 -> ""
                t.power == 1.0 -> "x"
                else -> "x^${formatNum(t.power)}"
            }
            val body = "$cStr$xPart"
            if (idx == 0) "$sign$body" else " $sign $body"
        }.joinToString("").trim()
    }

    private fun solveCalculus(raw: String): SmartMathResult? {
        val deriv = Regex("(?:d\\s*/\\s*dx\\s*\\(?|derivative\\s+of\\s+)([0-9xX+\\-^.*\\s²³]+?)(?:\\)|$)", RegexOption.IGNORE_CASE)
            .find(raw)
        if (deriv != null) {
            val poly = parsePoly(deriv.groupValues[1]) ?: return null
            val dTerms = poly.filter { it.power != 0.0 }.map { PolyTerm(it.coeff * it.power, it.power - 1.0) }
            val ans = formatPoly(dTerms)
            return SmartMathResult(
                category = "derivative",
                shortAnswer = ans,
                explanationEn = "d/dx(${deriv.groupValues[1].trim()}) = $ans.",
                explanationHi = "${deriv.groupValues[1].trim()} ka derivative $ans hai."
            )
        }

        val intA = Regex("(?:integral|integrate)\\s+(-?\\d+(?:\\.\\d+)?)\\s+to\\s+(-?\\d+(?:\\.\\d+)?)\\s+(?:of\\s+)?([0-9xX+\\-^.*\\s²³]+)", RegexOption.IGNORE_CASE)
            .find(raw)
        val intB = Regex("(?:integral|integrate)\\s+(?:of\\s+)?([0-9xX+\\-^.*\\s²³]+?)\\s+from\\s+(-?\\d+(?:\\.\\d+)?)\\s+to\\s+(-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
            .find(raw)
        if (intA != null || intB != null) {
            val a = (intA?.groupValues?.get(1) ?: intB!!.groupValues[2]).toDoubleOrNull() ?: return null
            val b = (intA?.groupValues?.get(2) ?: intB!!.groupValues[3]).toDoubleOrNull() ?: return null
            val expr = (intA?.groupValues?.get(3) ?: intB!!.groupValues[1]).trim()
            val poly = parsePoly(expr) ?: return null
            if (poly.any { it.power == -1.0 }) return null
            val anti = poly.map { PolyTerm(it.coeff / (it.power + 1.0), it.power + 1.0) }
            fun evalAt(x: Double) = anti.sumOf { it.coeff * x.pow(it.power) }
            val area = formatNum(evalAt(b) - evalAt(a))
            val antiStr = formatPoly(anti)
            return SmartMathResult(
                category = "integral",
                shortAnswer = area,
                explanationEn = "Antiderivative: $antiStr. Definite integral from $a to $b = $area.",
                explanationHi = "Antiderivative $antiStr hai. Limit $a se $b tak definite integral = $area."
            )
        }
        return null
    }

    fun evaluateExpression(raw: String): Double? {
        val norm = raw.lowercase(Locale.ENGLISH)
            .replace("×", "*")
            .replace("÷", "/")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace(Regex("\\bpi\\b|π"), "(${PI})")
            .replace(Regex("\\be\\b"), "(${kotlin.math.E})")
            .replace("^", "**")
            .replace(Regex("\\s+"), "")
        if (norm.isEmpty()) return null
        val noFn = norm.replace(Regex("(sin|cos|tan|sqrt|abs|log|ln)"), "")
        if (Regex("[a-z]").containsMatchIn(noFn)) return null

        var pos = 0

        fun parseExpression(): Double? {
            fun parsePrimary(): Double? {
                if (pos < norm.length && norm[pos] == '(') {
                    pos++
                    val inner = parseExpression() ?: return null
                    if (pos >= norm.length || norm[pos] != ')') return null
                    pos++
                    return inner
                }
                for (fn in listOf("sqrt", "sin", "cos", "tan", "abs", "log", "ln")) {
                    if (norm.startsWith(fn, pos)) {
                        pos += fn.length
                        if (pos >= norm.length || norm[pos] != '(') return null
                        pos++
                        val arg = parseExpression() ?: return null
                        if (pos >= norm.length || norm[pos] != ')') return null
                        pos++
                        return when (fn) {
                            "sqrt" -> if (arg < 0) null else sqrt(arg)
                            "sin" -> sin(arg * PI / 180.0)
                            "cos" -> cos(arg * PI / 180.0)
                            "tan" -> tan(arg * PI / 180.0)
                            "abs" -> abs(arg)
                            "log" -> if (arg <= 0) null else log10(arg)
                            "ln" -> if (arg <= 0) null else ln(arg)
                            else -> null
                        }
                    }
                }
                val start = pos
                var sawDot = false
                while (pos < norm.length) {
                    val c = norm[pos]
                    if (c in '0'..'9') {
                        pos++
                    } else if (c == '.' && !sawDot) {
                        sawDot = true
                        pos++
                    } else break
                }
                if (pos == start) return null
                return norm.substring(start, pos).toDoubleOrNull()?.takeIf { it.isFinite() }
            }

            fun parseUnary(): Double? {
                if (pos < norm.length && (norm[pos] == '+' || norm[pos] == '-')) {
                    val sign = if (norm[pos] == '-') -1.0 else 1.0
                    pos++
                    return parseUnary()?.let { sign * it }
                }
                return parsePrimary()
            }

            fun parsePostfix(): Double? {
                var v = parseUnary() ?: return null
                while (pos < norm.length && norm[pos] == '!') {
                    pos++
                    val n = v.roundToInt()
                    if (abs(v - n) > 1e-9 || n < 0 || n > 20) return null
                    var f = 1.0
                    for (i in 2..n) f *= i
                    v = f
                }
                return v
            }

            fun parsePower(): Double? {
                val base = parsePostfix() ?: return null
                if (pos + 1 < norm.length && norm.substring(pos, pos + 2) == "**") {
                    pos += 2
                    val exp = parsePower() ?: return null
                    return base.pow(exp)
                }
                return base
            }

            fun parseTerm(): Double? {
                var left = parsePower() ?: return null
                while (pos < norm.length) {
                    if (pos + 1 < norm.length && norm.substring(pos, pos + 2) == "**") break
                    val ch = norm[pos]
                    if (ch == '*' || ch == '/' || ch == '%') {
                        pos++
                        val right = parsePower() ?: return null
                        if ((ch == '/' || ch == '%') && abs(right) < 1e-12) return null
                        left = when (ch) {
                            '*' -> left * right
                            '/' -> left / right
                            else -> left % right
                        }
                    } else break
                }
                return left
            }

            var left = parseTerm() ?: return null
            while (pos < norm.length) {
                val ch = norm[pos]
                if (ch == '+' || ch == '-') {
                    pos++
                    val right = parseTerm() ?: return null
                    left = if (ch == '+') left + right else left - right
                } else break
            }
            return left
        }

        val res = parseExpression() ?: return null
        if (pos != norm.length || !res.isFinite()) return null
        return (res * 1e6).roundToLong() / 1e6
    }

    private fun gcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) {
            val t = y
            y = x % y
            x = t
        }
        return if (x == 0L) 1L else x
    }

    private fun formatNum(value: Double): String {
        val rounded = (value * 1e6).roundToLong() / 1e6
        if (abs(rounded) < 1e-9) return "0"
        if (abs(rounded - rounded.roundToLong()) < 1e-9) return rounded.roundToLong().toString()
        return String.format(Locale.ENGLISH, "%.4f", rounded).trimEnd('0').trimEnd('.')
    }
}
