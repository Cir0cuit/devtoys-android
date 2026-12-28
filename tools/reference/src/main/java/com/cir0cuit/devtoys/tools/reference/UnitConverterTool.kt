package com.cir0cuit.devtoys.tools.reference

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.math.BigDecimal
import java.math.MathContext
import java.text.DecimalFormatSymbols
import java.time.Duration
import java.util.Locale

/** base = (value + offset) * factor; offset is only non-zero for temperatures. */
internal class ConvUnit(val symbol: String, val name: String, val factor: BigDecimal, val offset: BigDecimal = BigDecimal.ZERO)

internal class Quantity(val name: String, val units: List<ConvUnit>, val defaultUnit: String)

private fun d(s: String) = BigDecimal(s)
private fun ratio(a: String, b: String) = d(a).divide(d(b), MathContext.DECIMAL128)
private fun pow(base: Int, exp: Int) = BigDecimal(base).pow(exp)

private val SI_PREFIXES = listOf("k" to "Kilo", "M" to "Mega", "G" to "Giga", "T" to "Tera", "P" to "Peta", "E" to "Exa")
private val IEC_PREFIXES = listOf("Ki" to "Kibi", "Mi" to "Mebi", "Gi" to "Gibi", "Ti" to "Tebi", "Pi" to "Pebi", "Ei" to "Exbi")

/** The unit itself, then every decimal (1000ⁿ) and binary (1024ⁿ) multiple of it. */
private fun withPrefixes(symbol: String, name: String, factor: BigDecimal, suffix: String = "", nameSuffix: String = ""): List<ConvUnit> =
    listOf(ConvUnit(symbol + suffix, name.replaceFirstChar { it.uppercase() } + nameSuffix, factor)) +
        listOf(SI_PREFIXES to 1000, IEC_PREFIXES to 1024).flatMap { (prefixes, base) ->
            prefixes.mapIndexed { i, (p, n) -> ConvUnit(p + symbol + suffix, n + name + nameSuffix, factor * pow(base, i + 1)) }
        }

internal val QUANTITIES = listOf(
    Quantity("Data size", withPrefixes("bit", "bits", d("0.125")) + withPrefixes("B", "bytes", BigDecimal.ONE), "MB"),
    Quantity(
        "Data rate",
        withPrefixes("bit", "bits", BigDecimal.ONE, "/s", " per second") + withPrefixes("B", "bytes", d("8"), "/s", " per second"),
        "Mbit/s"
    ),
    Quantity(
        "Time", listOf(
            ConvUnit("ns", "Nanoseconds", d("1e-9")),
            ConvUnit("µs", "Microseconds", d("1e-6")),
            ConvUnit("ms", "Milliseconds", d("0.001")),
            ConvUnit("s", "Seconds", BigDecimal.ONE),
            ConvUnit("min", "Minutes", d("60")),
            ConvUnit("h", "Hours", d("3600")),
            ConvUnit("d", "Days", d("86400")),
            ConvUnit("wk", "Weeks", d("604800")),
            ConvUnit("yr", "Years (365.25 days)", d("31557600"))
        ), "s"
    ),
    Quantity(
        "Temperature", listOf(
            ConvUnit("°C", "Celsius", BigDecimal.ONE, d("273.15")),
            ConvUnit("°F", "Fahrenheit", ratio("5", "9"), d("459.67")),
            ConvUnit("K", "Kelvin", BigDecimal.ONE)
        ), "°C"
    ),
    Quantity(
        "Length", listOf(
            ConvUnit("nm", "Nanometers", d("1e-9")),
            ConvUnit("µm", "Micrometers", d("1e-6")),
            ConvUnit("mm", "Millimeters", d("0.001")),
            ConvUnit("cm", "Centimeters", d("0.01")),
            ConvUnit("m", "Meters", BigDecimal.ONE),
            ConvUnit("km", "Kilometers", d("1000")),
            ConvUnit("in", "Inches", d("0.0254")),
            ConvUnit("ft", "Feet", d("0.3048")),
            ConvUnit("yd", "Yards", d("0.9144")),
            ConvUnit("mi", "Miles", d("1609.344")),
            ConvUnit("nmi", "Nautical miles", d("1852"))
        ), "m"
    ),
    Quantity(
        "Mass", listOf(
            ConvUnit("mg", "Milligrams", d("0.000001")),
            ConvUnit("g", "Grams", d("0.001")),
            ConvUnit("kg", "Kilograms", BigDecimal.ONE),
            ConvUnit("t", "Tonnes", d("1000")),
            ConvUnit("oz", "Ounces", d("0.028349523125")),
            ConvUnit("lb", "Pounds", d("0.45359237")),
            ConvUnit("st", "Stones", d("6.35029318"))
        ), "kg"
    ),
    Quantity(
        "Speed", listOf(
            ConvUnit("m/s", "Meters per second", BigDecimal.ONE),
            ConvUnit("km/h", "Kilometers per hour", ratio("1000", "3600")),
            ConvUnit("mph", "Miles per hour", d("0.44704")),
            ConvUnit("kn", "Knots", ratio("1852", "3600")),
            ConvUnit("ft/s", "Feet per second", d("0.3048"))
        ), "km/h"
    ),
    Quantity(
        "Volume", listOf(
            ConvUnit("mL", "Milliliters", d("0.001")),
            ConvUnit("L", "Liters", BigDecimal.ONE),
            ConvUnit("m³", "Cubic meters", d("1000")),
            ConvUnit("tsp", "Teaspoons (US)", d("0.00492892159375")),
            ConvUnit("tbsp", "Tablespoons (US)", d("0.01478676478125")),
            ConvUnit("fl oz", "Fluid ounces (US)", d("0.0295735295625")),
            ConvUnit("cup", "Cups (US)", d("0.2365882365")),
            ConvUnit("gal", "Gallons (US)", d("3.785411784")),
            ConvUnit("imp gal", "Gallons (imperial)", d("4.54609"))
        ), "L"
    ),
    Quantity(
        "Area", listOf(
            ConvUnit("mm²", "Square millimeters", d("1e-6")),
            ConvUnit("cm²", "Square centimeters", d("1e-4")),
            ConvUnit("m²", "Square meters", BigDecimal.ONE),
            ConvUnit("ha", "Hectares", d("10000")),
            ConvUnit("km²", "Square kilometers", d("1e6")),
            ConvUnit("ft²", "Square feet", d("0.09290304")),
            ConvUnit("ac", "Acres", d("4046.8564224")),
            ConvUnit("mi²", "Square miles", d("2589988.110336"))
        ), "m²"
    ),
    Quantity(
        "Pressure", listOf(
            ConvUnit("Pa", "Pascals", BigDecimal.ONE),
            ConvUnit("kPa", "Kilopascals", d("1000")),
            ConvUnit("bar", "Bars", d("100000")),
            ConvUnit("atm", "Atmospheres", d("101325")),
            ConvUnit("psi", "Pounds per square inch", d("6894.757293168")),
            ConvUnit("mmHg", "Millimeters of mercury", d("133.322387415"))
        ), "bar"
    ),
    Quantity(
        "Energy", listOf(
            ConvUnit("J", "Joules", BigDecimal.ONE),
            ConvUnit("kJ", "Kilojoules", d("1000")),
            ConvUnit("cal", "Calories", d("4.184")),
            ConvUnit("kcal", "Kilocalories", d("4184")),
            ConvUnit("Wh", "Watt-hours", d("3600")),
            ConvUnit("kWh", "Kilowatt-hours", d("3600000")),
            ConvUnit("eV", "Electronvolts", d("1.602176634e-19"))
        ), "kJ"
    )
)

internal fun convertUnit(value: BigDecimal, from: ConvUnit, to: ConvUnit): BigDecimal {
    val base = value.add(from.offset, MathContext.DECIMAL128).multiply(from.factor, MathContext.DECIMAL128)
    return base.divide(to.factor, MathContext.DECIMAL128).subtract(to.offset, MathContext.DECIMAL128)
}

/** 12 significant digits, plain notation unless the number is huge or tiny. */
internal fun formatQuantity(value: BigDecimal): String {
    val r = value.round(MathContext(12)).stripTrailingZeros()
    if (r.signum() == 0) return "0"
    val magnitude = r.precision() - r.scale() - 1
    return if (magnitude in -7..15) r.toPlainString() else r.toString().replace("E+", "e").replace("E", "e")
}

private val NUMBER = Regex("""[+-]?([0-9]+\.?[0-9]*|\.[0-9]+)(e[+-]?[0-9]+)?""", RegexOption.IGNORE_CASE)
private val IGNORED_IN_NUMBER = Regex("[\\s_\u00A0\u2009\u202F]")

/** Groups of three digits, or of two before the last three as in India: 1,234,567 and 12,34,567. */
private val GROUPED = Regex("""[+-]?[0-9]{1,3}(,[0-9]{2,3})*,[0-9]{3}""")
private val ONE_GROUP = Regex("""[+-]?[1-9][0-9]{0,2}[.,][0-9]{3}""")

/** Largest power of ten either way; expanding a number far beyond it takes seconds. */
private const val MAX_EXPONENT = 400

private val localeDecimal: Char get() = DecimalFormatSymbols.getInstance().decimalSeparator

/** [text] with a "." as decimal mark and without digit grouping, or null when its separators make no sense. */
private fun withoutGrouping(text: String, decimal: Char): String? {
    val s = text.replace(IGNORED_IN_NUMBER, "").replace('\u2212', '-')
    val end = s.indexOfFirst { it == 'e' || it == 'E' }.let { if (it < 0) s.length else it }
    val number = s.substring(0, end)
    val last = number.lastIndexOfAny(charArrayOf('.', ','))
    if (last < 0) return s
    val mark = number[last]
    val other = if (mark == '.') ',' else '.'
    val grouped = when {
        number.count { it == mark } > 1 -> if (other in number) return null else number
        other in number -> number.substring(0, last)
        // "1,500" is ambiguous, "1,5" and "0,500" are not.
        mark == ',' && decimal == '.' && ONE_GROUP.matches(number) -> number
        else -> return number.replace(',', '.') + s.substring(end)
    }
    if (!GROUPED.matches(grouped.replace('.', ','))) return null
    val fraction = number.substring(grouped.length).replace(',', '.')
    return grouped.filter { it != '.' && it != ',' } + fraction + s.substring(end)
}

/**
 * Accepts "1.5", "1,5", "1 000", "2e3", "1_000" and grouped digits such as "1,234.5". Returns null when it is not a
 * number and throws ArithmeticException when it is too large or too small to convert.
 */
internal fun parseQuantity(text: String, decimal: Char = localeDecimal): BigDecimal? {
    val s = withoutGrouping(text, decimal)?.takeIf { NUMBER.matches(it) } ?: return null
    // An exponent beyond Int makes the constructor fail.
    val v = try { BigDecimal(s) } catch (e: NumberFormatException) { throw ArithmeticException("Out of range") }
    if (v.signum() == 0) return BigDecimal.ZERO
    if (v.scale() > MAX_EXPONENT || v.precision().toLong() - v.scale() > MAX_EXPONENT) throw ArithmeticException("Out of range")
    return v
}

/** True when a reader could take the separators in [text] for something else than [parseQuantity] does. */
internal fun hasAmbiguousSeparator(text: String, decimal: Char = localeDecimal): Boolean {
    val s = text.replace(IGNORED_IN_NUMBER, "").lowercase().substringBefore('e')
    val separators = s.filter { it == '.' || it == ',' }
    return separators.length > 1 || (separators.length == 1 && separators[0] != decimal && ONE_GROUP.matches(s))
}

private val ISO_DURATION = Regex("""[+-]?P(?=.*[0-9])[0-9YMWDTHS.,+-]*""")
private val ISO_WEEKS = Regex("""([+-]?)P([+-]?[0-9]+(?:[.,][0-9]+)?)W""")

/**
 * Seconds in an ISO 8601 duration such as PT1H30M, P2W or -PT5M, or null when [text] is not one.
 * Throws IllegalArgumentException for years and months.
 */
internal fun parseIsoDuration(text: String): BigDecimal? {
    val s = text.trim().uppercase(Locale.ROOT)
    if (!ISO_DURATION.matches(s)) return null
    ISO_WEEKS.matchEntire(s)?.let { m ->
        val seconds = BigDecimal(m.groupValues[2].replace(',', '.')) * BigDecimal(604_800)
        return if (m.groupValues[1] == "-") seconds.negate() else seconds
    }
    require(s.substringBefore('T').none { it == 'Y' || it == 'M' }) { "Years and months have no fixed length. Use days, hours, minutes or seconds." }
    return runCatching { Duration.parse(s) }.getOrNull()?.let { BigDecimal(it.seconds) + BigDecimal(it.nano).movePointLeft(9) }
}

/** Adds or removes the minus and keeps the cursor between the same digits. */
internal fun toggleSign(field: TextFieldValue): TextFieldValue {
    val old = field.text.trimStart()
    val new = if (old.startsWith('-') || old.startsWith('\u2212')) old.drop(1) else "-" + old.removePrefix("+")
    val shift = new.length - field.text.length
    return TextFieldValue(new, TextRange((field.selection.start + shift).coerceAtLeast(0), (field.selection.end + shift).coerceAtLeast(0)))
}

class UnitConverterTool : Tool {
    override val descriptor = ToolDescriptor(
        "unit-converter",
        "Unit Converter",
        "Convert data size, time, temperature and more",
        Icons.Default.Straighten,
        ToolCategory.CONVERTERS,
        listOf("unit", "convert", "bytes", "mib", "temperature", "celsius", "length", "mass", "speed", "duration", "bandwidth")
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var quantityName by rememberSaveable { mutableStateOf(QUANTITIES[0].name) }
        val quantity = QUANTITIES.first { it.name == quantityName }
        var unitSymbol by rememberSaveable(quantityName) { mutableStateOf(quantity.defaultUnit) }
        val unit = quantity.units.firstOrNull { it.symbol == unitSymbol } ?: quantity.units[0]
        var input by rememberText("1")
        // Holds the cursor, which has to move along when the sign changes.
        var field by remember { mutableStateOf(TextFieldValue(input, TextRange(input.length))) }
        fun edit(new: TextFieldValue) { field = new; input = new.text }

        val isTime = quantity.name == "Time"
        // Time also accepts ISO 8601 durations such as PT1H30M.
        val iso = if (isTime) runCatching { parseIsoDuration(input) } else null
        val isoSeconds = iso?.getOrNull()
        val number = runCatching { parseQuantity(input) }
        val value = isoSeconds?.let { convertUnit(it, quantity.units.first { u -> u.symbol == "s" }, unit) } ?: number.getOrNull()

        ToolScaffold(descriptor.title, modifier = modifier) {
            SelectField("Quantity", quantity, QUANTITIES, { quantityName = it.name }, Modifier.fillMaxWidth(), optionLabel = { it.name })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = field,
                onValueChange = { edit(it.copy(text = it.text.take(500))) },
                label = { Text("Value") },
                singleLine = true,
                isError = input.isNotBlank() && value == null,
                textStyle = CodeTextStyle,
                // Some number keypads have no minus key.
                trailingIcon = if (quantity.name == "Temperature") {
                    {
                        IconButton(onClick = { edit(toggleSign(field)) }) {
                            Text("±", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { contentDescription = "Change sign" })
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = if (isTime) KeyboardType.Ascii else KeyboardType.Decimal, autoCorrect = false),
                modifier = Modifier.fillMaxWidth()
            )
            if (value != null && isoSeconds == null && hasAmbiguousSeparator(input)) {
                Text(
                    "Read as ${value.toPlainString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            // Full width: the menu is as wide as the field, and "Kibit/s  Kibibits per second" needs the room.
            SelectField("Unit", unit, quantity.units, { unitSymbol = it.symbol }, Modifier.fillMaxWidth(), optionLabel = { "${it.symbol}  ${it.name}" })
            Spacer(Modifier.height(16.dp))
            when {
                input.isBlank() -> Unit
                iso?.isFailure == true -> ErrorText(iso.exceptionOrNull()?.message.orEmpty())
                number.isFailure -> ErrorText("This number is too large or too small to convert. The limit is 1e$MAX_EXPONENT.")
                value == null -> ErrorText(
                    if (isTime) "\"$input\" is not a number or an ISO 8601 duration. Enter something like 90 or PT1H30M."
                    // No "2e3" here: the decimal keypad has no e key.
                    else "\"$input\" is not a number. Enter something like 1.5 or -40."
                )
                else -> {
                    val rows = quantity.units.filter { it !== unit || isoSeconds != null }
                        .map { "${it.name} (${it.symbol})" to formatQuantity(convertUnit(value, unit, it)) }
                        .toMutableList()
                    if (isTime) {
                        val seconds = convertUnit(value, unit, quantity.units.first { it.symbol == "s" })
                        isoDuration(seconds)?.let { rows += "ISO 8601" to it }
                    }
                    LabeledValueSlab(rows)
                }
            }
        }
    }
}

/** ISO 8601 duration for [seconds], or null when it does not fit java.time.Duration. */
internal fun isoDuration(seconds: BigDecimal): String? = runCatching {
    val whole = seconds.setScale(0, java.math.RoundingMode.FLOOR)
    val nanos = (seconds - whole).movePointRight(9).setScale(0, java.math.RoundingMode.HALF_UP)
    Duration.ofSeconds(whole.longValueExact(), nanos.longValueExact()).toString()
}.getOrNull()
