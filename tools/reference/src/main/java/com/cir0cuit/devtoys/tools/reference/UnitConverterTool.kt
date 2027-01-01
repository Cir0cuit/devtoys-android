package com.cir0cuit.devtoys.tools.reference

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.math.BigDecimal
import java.math.MathContext
import java.text.DecimalFormatSymbols
import java.time.Duration
import java.util.Locale

/** base = (value + offset) * factor; offset is only non-zero for temperatures. */
internal class ConvUnit(val symbol: String, @StringRes val name: Int, val factor: BigDecimal, val offset: BigDecimal = BigDecimal.ZERO)

internal class Quantity(val id: String, @StringRes val name: Int, val units: List<ConvUnit>, val defaultUnit: String)

private fun d(s: String) = BigDecimal(s)
private fun ratio(a: String, b: String) = d(a).divide(d(b), MathContext.DECIMAL128)
private fun pow(base: Int, exp: Int) = BigDecimal(base).pow(exp)

private val SI_PREFIXES = listOf("k", "M", "G", "T", "P", "E")
private val IEC_PREFIXES = listOf("Ki", "Mi", "Gi", "Ti", "Pi", "Ei")

// The names in the order of withPrefixes.
private val BITS = listOf(
    R.string.units_name_bits,
    R.string.units_name_kilobits, R.string.units_name_megabits, R.string.units_name_gigabits,
    R.string.units_name_terabits, R.string.units_name_petabits, R.string.units_name_exabits,
    R.string.units_name_kibibits, R.string.units_name_mebibits, R.string.units_name_gibibits,
    R.string.units_name_tebibits, R.string.units_name_pebibits, R.string.units_name_exbibits
)
private val BYTES = listOf(
    R.string.units_name_bytes,
    R.string.units_name_kilobytes, R.string.units_name_megabytes, R.string.units_name_gigabytes,
    R.string.units_name_terabytes, R.string.units_name_petabytes, R.string.units_name_exabytes,
    R.string.units_name_kibibytes, R.string.units_name_mebibytes, R.string.units_name_gibibytes,
    R.string.units_name_tebibytes, R.string.units_name_pebibytes, R.string.units_name_exbibytes
)
private val BITS_PER_SECOND = listOf(
    R.string.units_name_bits_per_second,
    R.string.units_name_kilobits_per_second, R.string.units_name_megabits_per_second, R.string.units_name_gigabits_per_second,
    R.string.units_name_terabits_per_second, R.string.units_name_petabits_per_second, R.string.units_name_exabits_per_second,
    R.string.units_name_kibibits_per_second, R.string.units_name_mebibits_per_second, R.string.units_name_gibibits_per_second,
    R.string.units_name_tebibits_per_second, R.string.units_name_pebibits_per_second, R.string.units_name_exbibits_per_second
)
private val BYTES_PER_SECOND = listOf(
    R.string.units_name_bytes_per_second,
    R.string.units_name_kilobytes_per_second, R.string.units_name_megabytes_per_second, R.string.units_name_gigabytes_per_second,
    R.string.units_name_terabytes_per_second, R.string.units_name_petabytes_per_second, R.string.units_name_exabytes_per_second,
    R.string.units_name_kibibytes_per_second, R.string.units_name_mebibytes_per_second, R.string.units_name_gibibytes_per_second,
    R.string.units_name_tebibytes_per_second, R.string.units_name_pebibytes_per_second, R.string.units_name_exbibytes_per_second
)

/** The unit itself, then every decimal (1000ⁿ) and binary (1024ⁿ) multiple of it. */
private fun withPrefixes(symbol: String, names: List<Int>, factor: BigDecimal, suffix: String = ""): List<ConvUnit> {
    val multiples = listOf("" to BigDecimal.ONE) +
        listOf(SI_PREFIXES to 1000, IEC_PREFIXES to 1024).flatMap { (prefixes, base) -> prefixes.mapIndexed { i, p -> p to pow(base, i + 1) } }
    return multiples.zip(names) { (prefix, multiple), name -> ConvUnit(prefix + symbol + suffix, name, factor * multiple) }
}

private const val TIME = "time"
private const val TEMPERATURE = "temperature"

internal val QUANTITIES = listOf(
    Quantity("data-size", R.string.units_quantity_data_size, withPrefixes("bit", BITS, d("0.125")) + withPrefixes("B", BYTES, BigDecimal.ONE), "MB"),
    Quantity(
        "data-rate", R.string.units_quantity_data_rate,
        withPrefixes("bit", BITS_PER_SECOND, BigDecimal.ONE, "/s") + withPrefixes("B", BYTES_PER_SECOND, d("8"), "/s"),
        "Mbit/s"
    ),
    Quantity(
        TIME, R.string.units_quantity_time, listOf(
            ConvUnit("ns", R.string.units_name_nanoseconds, d("1e-9")),
            ConvUnit("µs", R.string.units_name_microseconds, d("1e-6")),
            ConvUnit("ms", R.string.units_name_milliseconds, d("0.001")),
            ConvUnit("s", R.string.units_name_seconds, BigDecimal.ONE),
            ConvUnit("min", R.string.units_name_minutes, d("60")),
            ConvUnit("h", R.string.units_name_hours, d("3600")),
            ConvUnit("d", R.string.units_name_days, d("86400")),
            ConvUnit("wk", R.string.units_name_weeks, d("604800")),
            ConvUnit("yr", R.string.units_name_years, d("31557600"))
        ), "s"
    ),
    Quantity(
        TEMPERATURE, R.string.units_quantity_temperature, listOf(
            ConvUnit("°C", R.string.units_name_celsius, BigDecimal.ONE, d("273.15")),
            ConvUnit("°F", R.string.units_name_fahrenheit, ratio("5", "9"), d("459.67")),
            ConvUnit("K", R.string.units_name_kelvin, BigDecimal.ONE)
        ), "°C"
    ),
    Quantity(
        "length", R.string.units_quantity_length, listOf(
            ConvUnit("nm", R.string.units_name_nanometers, d("1e-9")),
            ConvUnit("µm", R.string.units_name_micrometers, d("1e-6")),
            ConvUnit("mm", R.string.units_name_millimeters, d("0.001")),
            ConvUnit("cm", R.string.units_name_centimeters, d("0.01")),
            ConvUnit("m", R.string.units_name_meters, BigDecimal.ONE),
            ConvUnit("km", R.string.units_name_kilometers, d("1000")),
            ConvUnit("in", R.string.units_name_inches, d("0.0254")),
            ConvUnit("ft", R.string.units_name_feet, d("0.3048")),
            ConvUnit("yd", R.string.units_name_yards, d("0.9144")),
            ConvUnit("mi", R.string.units_name_miles, d("1609.344")),
            ConvUnit("nmi", R.string.units_name_nautical_miles, d("1852"))
        ), "m"
    ),
    Quantity(
        "mass", R.string.units_quantity_mass, listOf(
            ConvUnit("mg", R.string.units_name_milligrams, d("0.000001")),
            ConvUnit("g", R.string.units_name_grams, d("0.001")),
            ConvUnit("kg", R.string.units_name_kilograms, BigDecimal.ONE),
            ConvUnit("t", R.string.units_name_tonnes, d("1000")),
            ConvUnit("oz", R.string.units_name_ounces, d("0.028349523125")),
            ConvUnit("lb", R.string.units_name_pounds, d("0.45359237")),
            ConvUnit("st", R.string.units_name_stones, d("6.35029318"))
        ), "kg"
    ),
    Quantity(
        "speed", R.string.units_quantity_speed, listOf(
            ConvUnit("m/s", R.string.units_name_meters_per_second, BigDecimal.ONE),
            ConvUnit("km/h", R.string.units_name_kilometers_per_hour, ratio("1000", "3600")),
            ConvUnit("mph", R.string.units_name_miles_per_hour, d("0.44704")),
            ConvUnit("kn", R.string.units_name_knots, ratio("1852", "3600")),
            ConvUnit("ft/s", R.string.units_name_feet_per_second, d("0.3048"))
        ), "km/h"
    ),
    Quantity(
        "volume", R.string.units_quantity_volume, listOf(
            ConvUnit("mL", R.string.units_name_milliliters, d("0.001")),
            ConvUnit("L", R.string.units_name_liters, BigDecimal.ONE),
            ConvUnit("m³", R.string.units_name_cubic_meters, d("1000")),
            ConvUnit("tsp", R.string.units_name_teaspoons_us, d("0.00492892159375")),
            ConvUnit("tbsp", R.string.units_name_tablespoons_us, d("0.01478676478125")),
            ConvUnit("fl oz", R.string.units_name_fluid_ounces_us, d("0.0295735295625")),
            ConvUnit("cup", R.string.units_name_cups_us, d("0.2365882365")),
            ConvUnit("gal", R.string.units_name_gallons_us, d("3.785411784")),
            ConvUnit("imp gal", R.string.units_name_gallons_imperial, d("4.54609"))
        ), "L"
    ),
    Quantity(
        "area", R.string.units_quantity_area, listOf(
            ConvUnit("mm²", R.string.units_name_square_millimeters, d("1e-6")),
            ConvUnit("cm²", R.string.units_name_square_centimeters, d("1e-4")),
            ConvUnit("m²", R.string.units_name_square_meters, BigDecimal.ONE),
            ConvUnit("ha", R.string.units_name_hectares, d("10000")),
            ConvUnit("km²", R.string.units_name_square_kilometers, d("1e6")),
            ConvUnit("ft²", R.string.units_name_square_feet, d("0.09290304")),
            ConvUnit("ac", R.string.units_name_acres, d("4046.8564224")),
            ConvUnit("mi²", R.string.units_name_square_miles, d("2589988.110336"))
        ), "m²"
    ),
    Quantity(
        "pressure", R.string.units_quantity_pressure, listOf(
            ConvUnit("Pa", R.string.units_name_pascals, BigDecimal.ONE),
            ConvUnit("kPa", R.string.units_name_kilopascals, d("1000")),
            ConvUnit("bar", R.string.units_name_bars, d("100000")),
            ConvUnit("atm", R.string.units_name_atmospheres, d("101325")),
            ConvUnit("psi", R.string.units_name_pounds_per_square_inch, d("6894.757293168")),
            ConvUnit("mmHg", R.string.units_name_millimeters_of_mercury, d("133.322387415"))
        ), "bar"
    ),
    Quantity(
        "energy", R.string.units_quantity_energy, listOf(
            ConvUnit("J", R.string.units_name_joules, BigDecimal.ONE),
            ConvUnit("kJ", R.string.units_name_kilojoules, d("1000")),
            ConvUnit("cal", R.string.units_name_calories, d("4.184")),
            ConvUnit("kcal", R.string.units_name_kilocalories, d("4184")),
            ConvUnit("Wh", R.string.units_name_watt_hours, d("3600")),
            ConvUnit("kWh", R.string.units_name_kilowatt_hours, d("3600000")),
            ConvUnit("eV", R.string.units_name_electronvolts, d("1.602176634e-19"))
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
 * Throws [UiException] for years and months.
 */
internal fun parseIsoDuration(text: String): BigDecimal? {
    val s = text.trim().uppercase(Locale.ROOT)
    if (!ISO_DURATION.matches(s)) return null
    ISO_WEEKS.matchEntire(s)?.let { m ->
        val seconds = BigDecimal(m.groupValues[2].replace(',', '.')) * BigDecimal(604_800)
        return if (m.groupValues[1] == "-") seconds.negate() else seconds
    }
    requireUi(s.substringBefore('T').none { it == 'Y' || it == 'M' }) { uiText(R.string.units_error_years_months) }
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
        R.string.units_title,
        R.string.units_description,
        Icons.Default.Straighten,
        ToolCategory.CONVERTERS,
        R.string.units_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var quantityId by rememberSaveable { mutableStateOf(QUANTITIES[0].id) }
        val quantity = QUANTITIES.first { it.id == quantityId }
        var unitSymbol by rememberSaveable(quantityId) { mutableStateOf(quantity.defaultUnit) }
        val unit = quantity.units.firstOrNull { it.symbol == unitSymbol } ?: quantity.units[0]
        var input by rememberText("1")
        // Holds the cursor, which has to move along when the sign changes.
        var field by remember { mutableStateOf(TextFieldValue(input, TextRange(input.length))) }
        fun edit(new: TextFieldValue) { field = new; input = new.text }

        val isTime = quantity.id == TIME
        // Time also accepts ISO 8601 durations such as PT1H30M.
        val iso = if (isTime) runCatching { parseIsoDuration(input) } else null
        val isoSeconds = iso?.getOrNull()
        val number = runCatching { parseQuantity(input) }
        val value = isoSeconds?.let { convertUnit(it, quantity.units.first { u -> u.symbol == "s" }, unit) } ?: number.getOrNull()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SelectField(stringResource(R.string.units_quantity), quantity, QUANTITIES, { quantityId = it.id }, Modifier.fillMaxWidth(), optionLabel = { stringResource(it.name) })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = field,
                onValueChange = { edit(it.copy(text = it.text.take(500))) },
                label = { Text(stringResource(R.string.units_value)) },
                singleLine = true,
                isError = input.isNotBlank() && value == null,
                textStyle = CodeTextStyle,
                // Some number keypads have no minus key.
                trailingIcon = if (quantity.id == TEMPERATURE) {
                    {
                        val changeSign = stringResource(R.string.units_change_sign)
                        IconButton(onClick = { edit(toggleSign(field)) }) {
                            Text("±", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { contentDescription = changeSign })
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = if (isTime) KeyboardType.Ascii else KeyboardType.Decimal, autoCorrect = false),
                modifier = Modifier.fillMaxWidth()
            )
            if (value != null && isoSeconds == null && hasAmbiguousSeparator(input)) {
                Text(
                    stringResource(R.string.units_read_as, value.toPlainString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            // Full width: the menu is as wide as the field, and "Kibit/s  Kibibits per second" needs the room.
            SelectField(stringResource(R.string.units_unit), unit, quantity.units, { unitSymbol = it.symbol }, Modifier.fillMaxWidth(), optionLabel = { "${it.symbol}  ${stringResource(it.name)}" })
            Spacer(Modifier.height(16.dp))
            when {
                input.isBlank() -> Unit
                iso?.isFailure == true -> ErrorText(iso.exceptionOrNull()?.uiText()?.asString().orEmpty())
                number.isFailure -> ErrorText(stringResource(R.string.units_error_out_of_range, "1e$MAX_EXPONENT"))
                value == null -> ErrorText(
                    if (isTime) stringResource(R.string.units_error_not_number_or_duration, input)
                    // No "2e3" here: the decimal keypad has no e key.
                    else stringResource(R.string.units_error_not_number, input)
                )
                else -> {
                    val rows = quantity.units.filter { it !== unit || isoSeconds != null }
                        .map { stringResource(R.string.units_result_label, stringResource(it.name), it.symbol) to formatQuantity(convertUnit(value, unit, it)) }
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
