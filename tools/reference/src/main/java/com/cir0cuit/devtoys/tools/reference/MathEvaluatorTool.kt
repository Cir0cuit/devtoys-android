package com.cir0cuit.devtoys.tools.reference

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.MonoTextField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

internal class EvalException(message: String) : Exception(message)

private val MC = MathContext.DECIMAL128

/** Digit limit for exact whole numbers, bitwise ops and radix output, roughly 4000 bits. */
private const val MAX_INT_DIGITS = 1200

/** Largest power of ten either way; expanding a number far beyond it takes seconds. */
private const val MAX_MAGNITUDE = 100_000L

private const val MAX_EXPRESSION_CHARS = 10_000

/** Digits before the decimal point; negative for 0.00x. */
private fun digitsOf(v: BigDecimal): Long = v.precision().toLong() - v.scale()

private fun isWhole(v: BigDecimal) = v.scale() <= 0 || v.stripTrailingZeros().scale() <= 0

private val HALF = BigDecimal("0.5")

/** Relative error between that of decimal rounding, 1e-34, and that of a double, 1e-16. */
private val DECIMAL_NOISE = BigDecimal("1e-20")

/** A number and how far rounding may have moved it from the true value. */
internal class EvalResult(val value: BigDecimal, val error: BigDecimal = BigDecimal.ZERO) {
    /** False when rounding left some of the digits before the decimal point unknown. */
    val exact: Boolean get() = error < HALF

    /** How many leading digits are certain, the last one to within 1, when the result is not [exact]. */
    val certainDigits: Int get() = (digitsOf(value) - maxOf(digitsOf(error), 1)).coerceIn(0, 20).toInt()
}

/** Keeps 34 digits after the decimal point of a number with [digits] before it, or 34 in total when that would be too many. */
private fun contextFor(digits: Long) = if (digits in 1..MAX_INT_DIGITS + 1) MathContext(digits.toInt() + MC.precision) else MC

/**
 * Recursive-descent evaluator over BigDecimal. Precedence, lowest first:
 * `|`, `xor`, `&`, `<< >>`, `+ -`, `* / %`, unary `- + ~`, `^` (power, right-assoc).
 * Literals: 12, 1.5e3, 0xFF, 0b1010, 0o17, `_` separators. Constants pi, e.
 * Whole results are exact up to [MAX_INT_DIGITS]; everything else is rounded, and the error is carried along.
 */
internal fun evaluateExpression(text: String): EvalResult {
    if (text.length > MAX_EXPRESSION_CHARS) throw EvalException("The expression is too long. The limit is $MAX_EXPRESSION_CHARS characters.")
    val p = ExprParser(text)
    val v = p.parseOr()
    p.skipWs()
    if (p.pos < text.length) throw p.unexpected()
    if (!v.exact && v.certainDigits == 0) throw EvalException("Rounding leaves no certain digit in this result. Use smaller or whole numbers.")
    return v
}

private class ExprParser(val s: String) {
    var pos = 0

    /** Keeps a whole number and rounds a fraction to [contextFor]; rejects what is too large or too small to handle. */
    private fun keep(v: BigDecimal, error: BigDecimal = BigDecimal.ZERO): EvalResult {
        if (v.signum() == 0) return EvalResult(BigDecimal.ZERO, error)
        val digits = digitsOf(v)
        if (digits !in -MAX_MAGNITUDE..MAX_MAGNITUDE) throw EvalException("A number here is too large or too small. The limit is 1e$MAX_MAGNITUDE.")
        if (digits <= MAX_INT_DIGITS && isWhole(v)) return EvalResult(v.stripTrailingZeros(), error)
        val r = v.round(contextFor(digits))
        return EvalResult(r, error.add(v.subtract(r).abs(), MC))
    }

    private fun isShort(v: BigDecimal) = digitsOf(v) <= MAX_INT_DIGITS && v.scale() <= MAX_INT_DIGITS

    private fun multiply(a: EvalResult, b: EvalResult): EvalResult {
        val error = a.value.abs().add(a.error, MC).multiply(b.error, MC).add(b.value.abs().multiply(a.error, MC), MC)
        return keep(a.value.multiply(b.value), error)
    }

    private fun divide(a: EvalResult, b: EvalResult): EvalResult {
        val smallest = smallestDivisor(b)
        val q = a.value.divide(b.value, contextFor(digitsOf(a.value) - digitsOf(b.value) + 1))
        val rounding = if (q.multiply(b.value).compareTo(a.value) == 0) BigDecimal.ZERO else q.ulp()
        return keep(q, q.abs().multiply(b.error, MC).add(a.error, MC).divide(smallest, MC).add(rounding, MC))
    }

    private fun remainder(a: EvalResult, b: EvalResult): EvalResult {
        smallestDivisor(b)
        certain(a, "%")
        certain(b, "%")
        val r = if (isShort(a.value) && isShort(b.value)) a.value.remainder(b.value) else a.value.remainder(b.value, MC)
        if (a.error.signum() == 0 && b.error.signum() == 0) return keep(r)
        val error = a.value.divide(b.value, MC).abs().multiply(b.error, MC).add(a.error, MC)
        if (error >= b.value.abs()) throw EvalException("\"%\" needs more digits than are certain here. Use smaller or whole numbers.")
        return keep(r, error)
    }

    /** The least absolute value [b] can have. */
    private fun smallestDivisor(b: EvalResult): BigDecimal {
        if (b.value.signum() == 0 && b.error.signum() == 0) throw divByZero()
        val least = b.value.abs().subtract(b.error, MC)
        if (least.signum() <= 0) throw EvalException("The divisor cannot be told apart from zero after rounding. Change it to a larger value.")
        return least
    }

    fun skipWs() { while (pos < s.length && s[pos].isWhitespace()) pos++ }

    fun eat(token: String): Boolean {
        skipWs()
        if (!s.startsWith(token, pos, ignoreCase = true)) return false
        // "<" must not match the start of "<<" and words must end at a word boundary.
        val end = pos + token.length
        if (token.last().isLetter() && end < s.length && s[end].isLetterOrDigit()) return false
        pos = end
        return true
    }

    fun unexpected(): EvalException {
        skipWs()
        return if (pos >= s.length) EvalException("The expression ends too early. Add the missing number or closing parenthesis.")
        else EvalException("Unexpected \"${s[pos]}\" at position ${pos + 1}. Check for a missing operator or parenthesis.")
    }

    fun parseOr(): EvalResult {
        var v = parseXor()
        while (eat("|")) v = EvalResult(int(v, "|").or(int(parseXor(), "|")).toBigDecimal())
        return v
    }

    fun parseXor(): EvalResult {
        var v = parseAnd()
        while (eat("xor")) v = EvalResult(int(v, "xor").xor(int(parseAnd(), "xor")).toBigDecimal())
        return v
    }

    fun parseAnd(): EvalResult {
        var v = parseShift()
        while (eat("&")) v = EvalResult(int(v, "&").and(int(parseShift(), "&")).toBigDecimal())
        return v
    }

    fun parseShift(): EvalResult {
        var v = parseAdd()
        while (true) {
            val left = when {
                eat("<<") -> true
                eat(">>") -> false
                else -> return v
            }
            val n = int(parseAdd(), "shift")
            if (n.abs() > BigInteger.valueOf(4096)) throw EvalException("Shift amounts above 4096 are not supported.")
            val bits = if (left) n.toInt() else -n.toInt()
            v = EvalResult(int(v, "shift").shiftLeft(bits).toBigDecimal())
        }
    }

    fun parseAdd(): EvalResult {
        var v = parseMul()
        while (true) {
            v = when {
                eat("+") -> parseMul().let { keep(v.value.add(it.value), v.error.add(it.error, MC)) }
                eat("-") -> parseMul().let { keep(v.value.subtract(it.value), v.error.add(it.error, MC)) }
                else -> return v
            }
        }
    }

    fun parseMul(): EvalResult {
        var v = parseUnary()
        while (true) {
            v = when {
                eat("*") -> multiply(v, parseUnary())
                eat("/") -> divide(v, parseUnary())
                eat("%") -> remainder(v, parseUnary())
                else -> return v
            }
        }
    }

    fun parseUnary(): EvalResult = when {
        eat("-") -> parseUnary().let { EvalResult(it.value.negate(), it.error) }
        eat("+") -> parseUnary()
        eat("~") -> EvalResult(int(parseUnary(), "~").not().toBigDecimal())
        else -> parsePower()
    }

    fun parsePower(): EvalResult {
        val base = parsePrimary()
        if (!eat("^")) return base
        return power(base, parseUnary())
    }

    fun parsePrimary(): EvalResult {
        skipWs()
        if (eat("(")) {
            val v = parseOr()
            if (!eat(")")) throw EvalException("A \"(\" is never closed. Add the missing \")\".")
            return v
        }
        if (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) return number()
        if (pos < s.length && s[pos].isLetter()) {
            val start = pos
            while (pos < s.length && s[pos].isLetterOrDigit()) pos++
            val name = s.substring(start, pos).lowercase()
            if (!eat("(")) return when (name) {
                "pi" -> fromDouble(Math.PI)
                "e" -> fromDouble(Math.E)
                else -> throw EvalException("Unknown name \"$name\". Use pi, e or a function such as sqrt(2).")
            }
            val args = mutableListOf(parseOr())
            while (eat(",")) args += parseOr()
            if (!eat(")")) throw EvalException("The call to $name( is never closed. Add the missing \")\".")
            return call(name, args)
        }
        throw unexpected()
    }

    fun number(): EvalResult {
        val radix = if (s[pos] == '0' && pos + 1 < s.length) when (s[pos + 1].lowercaseChar()) {
            'x' -> 16; 'b' -> 2; 'o' -> 8; else -> 10
        } else 10
        if (radix != 10) {
            pos += 2
            val start = pos
            while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
            val digits = s.substring(start, pos).replace("_", "")
            return digits.toBigIntegerOrNull(radix)?.toBigDecimal()?.let(::keep)
                ?: throw EvalException("\"${s.substring(start - 2, pos)}\" is not a valid base-$radix number.")
        }
        val start = pos
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == '_')) pos++
        if (pos < s.length && s[pos].lowercaseChar() == 'e') {
            val mark = pos
            pos++
            if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
            if (pos < s.length && s[pos].isDigit()) while (pos < s.length && s[pos].isDigit()) pos++ else pos = mark
        }
        val raw = s.substring(start, pos)
        return raw.replace("_", "").toBigDecimalOrNull()?.let(::keep) ?: throw EvalException("\"$raw\" is not a valid number.")
    }

    /** Java's functions are right to about one unit in the last place, and so is the decimal form of a double. */
    private fun fromDouble(d: Double, spread: Double = 0.0) = keep(BigDecimal.valueOf(d), BigDecimal(2 * Math.ulp(d)).add(BigDecimal(spread), MC))

    /** [f] of [args] as doubles, or null when it is undefined. The error includes what the inexact arguments change. */
    private fun approximate(args: List<EvalResult>, f: (List<Double>) -> Double): EvalResult? {
        val x = args.map { it.value.toDouble() }
        val r = f(x)
        if (r.isNaN() || r.isInfinite()) return null
        var spread = 0.0
        args.forEachIndexed { i, arg ->
            if (x[i].isInfinite()) return@forEachIndexed
            val off = arg.value.subtract(BigDecimal(x[i])).abs().add(arg.error, MC)
            if (off.signum() == 0) return@forEachIndexed
            val step = maxOf(off.toDouble(), Math.ulp(x[i]))
            spread += listOf(-step, step).map { Math.abs(f(x.toMutableList().apply { this[i] += it }) - r) }.filter { it <= Double.MAX_VALUE }.maxOrNull() ?: 0.0
        }
        return fromDouble(r, spread.coerceAtMost(Double.MAX_VALUE))
    }

    fun call(name: String, args: List<EvalResult>): EvalResult {
        fun arity(n: Int) { if (args.size != n) throw EvalException("$name takes $n argument${if (n == 1) "" else "s"}, not ${args.size}.") }
        fun dbl(f: (Double) -> Double): EvalResult {
            arity(1)
            return approximate(args) { f(it[0]) } ?: throw EvalException("$name(${formatDecimal(args[0])}) is undefined. Check the argument's range.")
        }
        /** Exact when the double, raised to [n] again, gives the argument. */
        fun root(n: Int, f: (Double) -> Double): EvalResult {
            val r = dbl(f)
            val x = args[0]
            val root = BigDecimal(f(x.value.toDouble()))
            return if (x.error.signum() == 0 && root.pow(n).compareTo(x.value) == 0) EvalResult(root) else r
        }
        fun whole(mode: RoundingMode): EvalResult {
            arity(1)
            val x = args[0]
            if (!x.exact) return EvalResult(x.value.setScale(0, mode), x.error.add(BigDecimal.ONE, MC))
            // 1 / 3 * 3 is 0.999...9 here, and its floor has to be 1.
            val nearest = x.value.setScale(0, RoundingMode.HALF_UP)
            val isNoise = x.error < x.value.abs().multiply(DECIMAL_NOISE) && x.value.subtract(nearest).abs() <= x.error
            return EvalResult(if (isNoise) nearest else x.value.setScale(0, mode))
        }
        return when (name) {
            "sqrt" -> root(2, Math::sqrt)
            "cbrt" -> root(3, Math::cbrt)
            "ln" -> dbl(Math::log)
            "log", "log10" -> dbl(Math::log10)
            "log2" -> dbl {
                val r = Math.log(it) / Math.log(2.0)
                // The quotient misses many whole results by one digit.
                Math.rint(r).takeIf { n -> Math.pow(2.0, n) == it } ?: r
            }
            "exp" -> dbl(Math::exp)
            "sin" -> dbl(Math::sin)
            "cos" -> dbl(Math::cos)
            "tan" -> dbl(Math::tan)
            "asin" -> dbl(Math::asin)
            "acos" -> dbl(Math::acos)
            "atan" -> dbl(Math::atan)
            "abs" -> { arity(1); EvalResult(args[0].value.abs(), args[0].error) }
            "floor" -> whole(RoundingMode.FLOOR)
            "ceil" -> whole(RoundingMode.CEILING)
            "round" -> whole(RoundingMode.HALF_UP)
            "min" -> args.minBy { it.value }
            "max" -> args.maxBy { it.value }
            else -> throw EvalException("Unknown function \"$name\". Try sqrt, ln, log, log2, sin, abs, round, min or max.")
        }
    }

    fun power(base: EvalResult, exp: EvalResult): EvalResult {
        val b = base.value
        val n = if (exp.exact) runCatching { exp.value.intValueExact() }.getOrNull() else null
        if (n != null && n in -9999..9999) {
            val nearest = if (n < 0) smallestDivisor(base) else b.abs().add(base.error, MC)
            // The slope of the power, taken where it is steepest.
            val error = if (base.error.signum() == 0) BigDecimal.ZERO else nearest.pow(n - 1, MC).multiply(base.error, MC).multiply(BigDecimal(Math.abs(n)), MC)
            // Estimated first, because 9999^9999 has 40,000 digits.
            val digits = n * if (isWhole(b)) log10(b) else b.precision().toDouble()
            if (n >= 0 && digits <= MAX_INT_DIGITS) return keep(b.pow(n), error)
            val r = b.pow(n, MC)
            return keep(r, if (r.precision() >= MC.precision) error.add(r.ulp(), MC) else error)
        }
        return approximate(listOf(base, exp)) { Math.pow(it[0], it[1]) }
            ?: throw EvalException("${formatDecimal(base)} ^ ${formatDecimal(exp)} is undefined or too large.")
    }

    private fun log10(v: BigDecimal): Double =
        Math.log10(BigDecimal(v.unscaledValue().abs(), v.precision() - 1).toDouble()) + digitsOf(v) - 1

    private fun certain(v: EvalResult, op: String) {
        if (!v.exact) throw EvalException("\"$op\" needs every digit, but only ${v.certainDigits} digits of ${formatDecimal(v)} are certain. Use smaller or whole numbers.")
    }

    fun int(v: EvalResult, op: String): BigInteger {
        if (digitsOf(v.value) > MAX_INT_DIGITS) throw EvalException("\"$op\" supports numbers up to about 4000 bits. Use smaller operands.")
        certain(v, op)
        return runCatching { v.value.toBigIntegerExact() }.getOrElse {
            throw EvalException("\"$op\" needs whole numbers, but got ${formatDecimal(v)}. Wrap it in round().")
        }
    }

    fun divByZero() = EvalException("Division by zero. Change the divisor to a non-zero value.")
}

private const val MAX_PLAIN_DIGITS = 100

/**
 * All digits of an exact whole number up to [MAX_PLAIN_DIGITS]; otherwise 20 significant digits, or fewer when fewer are
 * certain, in scientific notation when that leaves digits before the decimal point out.
 */
internal fun formatDecimal(result: EvalResult): String {
    val v = result.value
    if (result.exact && digitsOf(v) <= MAX_PLAIN_DIGITS && isWhole(v)) return v.toBigInteger().toString()
    val r = v.round(MathContext(if (result.exact) 20 else maxOf(result.certainDigits, 1))).stripTrailingZeros()
    if (r.signum() == 0) return "0"
    val magnitude = r.precision() - r.scale() - 1
    return if (result.exact && magnitude in -9..19) r.toPlainString() else r.toString()
}

/** Hex, binary and octal rows for whole results; negatives in 64-bit two's complement when they fit. */
internal fun radixRows(v: BigDecimal): List<Pair<String, String>> {
    if (digitsOf(v) > MAX_INT_DIGITS || (digitsOf(v) <= 0 && v.signum() != 0)) return emptyList()
    val i = runCatching { v.toBigIntegerExact() }.getOrNull() ?: return emptyList()
    if (i.signum() < 0 && i.bitLength() < 64) {
        val l = i.toLong()
        return listOf(
            "Hex (64-bit)" to "0x" + java.lang.Long.toHexString(l).uppercase(),
            "Binary (64-bit)" to "0b" + java.lang.Long.toBinaryString(l),
            "Octal (64-bit)" to "0o" + java.lang.Long.toOctalString(l)
        )
    }
    val sign = if (i.signum() < 0) "-" else ""
    val a = i.abs()
    return listOf(
        "Hex" to sign + "0x" + a.toString(16).uppercase(),
        "Binary" to sign + "0b" + a.toString(2),
        "Octal" to sign + "0o" + a.toString(8)
    )
}

/** The result in every base; the other bases only when each digit is certain. */
internal fun resultRows(r: EvalResult): List<Pair<String, String>> =
    listOf("Decimal" to formatDecimal(r)) + if (r.exact) radixRows(r.value) else emptyList()

class MathEvaluatorTool : Tool {
    override val descriptor = ToolDescriptor(
        "math-evaluator",
        "Math Evaluator",
        "Evaluate math with hex, binary and bitwise ops",
        Icons.Default.Calculate,
        ToolCategory.CONVERTERS,
        listOf("math", "calculator", "expression", "programmer", "hex", "binary", "bitwise", "evaluate")
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var expr by rememberText("(0xFF + 1) * 2 ^ 3")
        var result by remember { mutableStateOf<Result<List<Pair<String, String>>>?>(null) }

        LaunchedEffect(expr) {
            if (expr.isBlank()) { result = null; return@LaunchedEffect }
            delay(150)
            result = withContext(Dispatchers.Default) { runCatching { resultRows(evaluateExpression(expr)) } }
        }

        ToolScaffold(descriptor.title, modifier = modifier) {
            MonoTextField(expr, { expr = it }, "Expression", minLines = 3, isError = result?.isFailure == true)
            Text(
                "Operators: + - * / % ^ (power), & | xor ~ << >>. Functions: sqrt, ln, log, log2, sin, cos, tan, abs, round, min, max.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            result?.onSuccess { LabeledValueSlab(it) }?.onFailure { e ->
                ErrorText(if (e is EvalException) e.message.orEmpty() else "This expression is too large to evaluate. Use smaller numbers.")
            }
        }
    }
}
