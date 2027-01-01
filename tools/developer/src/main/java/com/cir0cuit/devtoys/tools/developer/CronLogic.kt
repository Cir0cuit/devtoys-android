package com.cir0cuit.devtoys.tools.developer

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.UiException
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.requireUi
import com.cir0cuit.devtoys.core.ui.uiText
import com.cronutils.model.Cron
import com.cronutils.model.CronType
import com.cronutils.model.definition.CronDefinitionBuilder
import com.cronutils.model.field.CronFieldName
import com.cronutils.model.field.definition.DayOfWeekFieldDefinition
import com.cronutils.model.field.expression.Always
import com.cronutils.model.field.expression.And
import com.cronutils.model.field.expression.Between
import com.cronutils.model.field.expression.Every
import com.cronutils.model.field.expression.FieldExpression
import com.cronutils.model.field.expression.On
import com.cronutils.model.field.value.FieldValue
import com.cronutils.model.field.value.IntegerFieldValue
import com.cronutils.model.field.value.SpecialChar
import com.cronutils.model.time.ExecutionTime
import com.cronutils.parser.CronParser
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** A cron flavour; [invalid] takes [sample], a valid expression that runs every five minutes. */
internal enum class CronDialect(val label: String, val type: CronType, val hasSeconds: Boolean, @StringRes val invalid: Int, val sample: String) {
    UNIX("Unix", CronType.UNIX, false, R.string.cron_error_invalid_unix, "*/5 * * * *"),
    SPRING("Spring", CronType.SPRING53, true, R.string.cron_error_invalid_spring, "0 */5 * * * *"),
    QUARTZ("Quartz", CronType.QUARTZ, true, R.string.cron_error_invalid_quartz, "0 0/5 * ? * *"),
    CRON4J("cron4j", CronType.CRON4J, false, R.string.cron_error_invalid_cron4j, "*/5 * * * *"),
    AWS("AWS EventBridge", CronType.QUARTZ, false, R.string.cron_error_invalid_aws, "cron(0/5 * ? * * *)");

    /** Spring and cron4j run when day and weekday both match; Unix cron when either does; Quartz never has both. */
    val needsBothDays get() = this == SPRING || this == CRON4J
}

/** Known to Unix cron and, with a leading second, to Spring. */
private val MACROS = mapOf(
    "@yearly" to "0 0 1 1 *", "@annually" to "0 0 1 1 *", "@monthly" to "0 0 1 * *", "@weekly" to "0 0 * * 0",
    "@daily" to "0 0 * * *", "@midnight" to "0 0 * * *", "@hourly" to "0 * * * *"
)

private val SPACES = Regex("\\s+")

/**
 * The expression cron-utils parses for [dialect]: macros expanded, the AWS cron(...) wrapper stripped, and Quartz
 * ranges like 22-4 or NOV-FEB written out, because cron-utils would run only their first value.
 */
internal fun normalizeCron(dialect: CronDialect, expr: String): String {
    val e = expr.trim()
    return when (dialect) {
        CronDialect.UNIX -> MACROS[e.lowercase()] ?: e
        CronDialect.SPRING -> MACROS[e.lowercase()]?.let { "0 $it" } ?: e
        CronDialect.AWS -> writeOutWrapped("0 " + e.removePrefix("cron(").removeSuffix(")").trim())
        CronDialect.QUARTZ -> writeOutWrapped(e)
        CronDialect.CRON4J -> e
    }
}

private fun writeOutWrapped(expr: String) = expr.split(SPACES).mapIndexed { i, field ->
    // Quartz has the seconds first; cron-utils handles weekday ranges itself.
    val range = if (i == 0) 0..59 else FIELD_RANGES.getOrNull(i - 1) ?: return@mapIndexed field
    field.split(",").joinToString(",") { wrappedRange(it, range, if (i == 4) MONTHS else emptyList()) ?: it }
}.joinToString(" ")

/** A range that wraps around the end of [range], like 22-4 for hours, as a list; null for anything else. */
private fun wrappedRange(part: String, range: IntRange, names: List<String>): String? {
    val m = Regex("(\\w+)-(\\w+)(?:/(\\d+))?").matchEntire(part) ?: return null
    fun number(s: String) = names.indexOf(s.uppercase()).let { if (it >= 0) it + range.first else s.toIntOrNull() }?.takeIf { it in range }
    val from = number(m.groupValues[1]) ?: return null
    val to = number(m.groupValues[2]) ?: return null
    val step = m.groupValues[3].ifEmpty { "1" }.toIntOrNull() ?: return null
    if (from <= to || step < 1) return null
    val size = range.last - range.first + 1
    return (from..to + size step step).map { (it - range.first) % size + range.first }.sorted().joinToString(",")
}

/** Parsed cron; throws when invalid. "@reboot" has no schedule and is rejected. */
internal fun parseCron(dialect: CronDialect, expr: String): Cron =
    CronParser(CronDefinitionBuilder.instanceDefinitionFor(dialect.type)).parse(normalizeCron(dialect, expr))

/** Weekday names from Monday. */
internal val WEEKDAY_NAMES = listOf(
    R.string.cron_weekday_monday, R.string.cron_weekday_tuesday, R.string.cron_weekday_wednesday, R.string.cron_weekday_thursday,
    R.string.cron_weekday_friday, R.string.cron_weekday_saturday, R.string.cron_weekday_sunday
)

private val MONTH_NAMES = listOf(
    R.string.cron_month_january, R.string.cron_month_february, R.string.cron_month_march, R.string.cron_month_april,
    R.string.cron_month_may, R.string.cron_month_june, R.string.cron_month_july, R.string.cron_month_august,
    R.string.cron_month_september, R.string.cron_month_october, R.string.cron_month_november, R.string.cron_month_december
)

/** How a field is described: every one, every n, at its only value, at one value before other parts, at several values. */
private class CronUnit(
    @StringRes val every: Int, @PluralsRes val everyN: Int, @StringRes val at: Int, @StringRes val atFirst: Int, @StringRes val atAll: Int
)

private val SECOND = CronUnit(R.string.cron_desc_every_second, R.plurals.cron_desc_every_n_seconds, R.string.cron_desc_at_second, R.string.cron_desc_at_second_first, R.string.cron_desc_at_seconds)
private val MINUTE = CronUnit(R.string.cron_desc_every_minute, R.plurals.cron_desc_every_n_minutes, R.string.cron_desc_at_minute, R.string.cron_desc_at_minute_first, R.string.cron_desc_at_minutes)
private val HOUR = CronUnit(R.string.cron_desc_every_hour, R.plurals.cron_desc_every_n_hours, R.string.cron_desc_at_hour, R.string.cron_desc_at_hour_first, R.string.cron_desc_at_hours)
private val DAY = CronUnit(R.string.cron_desc_every_day, R.plurals.cron_desc_every_n_days, R.string.cron_desc_at_day, R.string.cron_desc_at_day_first, R.string.cron_desc_at_days)
private val MONTH = CronUnit(R.string.cron_desc_every_month, R.plurals.cron_desc_every_n_months, R.string.cron_desc_at_month, R.string.cron_desc_at_month_first, R.string.cron_desc_at_months)
private val WEEKDAY = CronUnit(R.string.cron_desc_every_day, R.plurals.cron_desc_every_n_days, R.string.cron_desc_at_weekday, R.string.cron_desc_at_weekday_first, R.string.cron_desc_at_weekdays)
private val YEAR = CronUnit(R.string.cron_desc_every_year, R.plurals.cron_desc_every_n_years, R.string.cron_desc_at_year, R.string.cron_desc_at_year_first, R.string.cron_desc_at_years)

/** What [cron] means in words. English reads like cron-utils' CronDescriptor, which has only some of the app's languages and builds sentences word by word. */
internal fun describeCron(cron: Cron, strings: Strings): String = CronDescriber(cron, strings).describe()

private class CronDescriber(private val cron: Cron, private val strings: Strings) {
    private val fields = cron.retrieveFieldsAsMap()

    fun describe(): String = join(listOf(time(), dayOfMonth(), month(), weekday(), year()))

    private fun join(parts: List<String>) = parts.filter { it.isNotEmpty() }.reduceOrNull { a, b -> strings.get(R.string.cron_desc_join, a, b) }.orEmpty()

    /** "a, b and c" */
    private fun enumerate(items: List<String>): String {
        if (items.size < 2) return items.firstOrNull().orEmpty()
        return strings.get(R.string.cron_desc_and, items.dropLast(1).reduce { a, b -> strings.get(R.string.cron_desc_comma, a, b) }, items.last())
    }

    private fun every(n: Int, unit: CronUnit) = if (n > 1) strings.plural(unit.everyN, n) else strings.get(unit.every)

    private fun between(every: String, from: String, to: String) = strings.get(R.string.cron_desc_between, every, from, to)

    /** The parts of [e] in words, its values shown with [name] unless [special] has words for one; empty when it sets nothing. */
    private fun field(e: FieldExpression?, unit: CronUnit, special: (On) -> String? = { null }, name: (Int) -> String = { it.toString() }): String {
        fun value(v: FieldValue<*>) = (v.value as? Int)?.let(name) ?: v.toString()
        return when (e) {
            is On -> special(e) ?: strings.get(unit.at, value(e.time))
            is Between -> between(strings.get(unit.every), value(e.from), value(e.to))
            is Every -> {
                val every = every(e.period.value, unit)
                val range = e.expression as? Between
                if (range == null) every else between(every, value(range.from), value(range.to))
            }
            is And -> {
                val (plain, rest) = e.expressions.partition { it is On && special(it) == null }
                val values = plain.map { value((it as On).time) }
                val others = rest.map { field(it, unit, special, name) }.filter { it.isNotEmpty() }
                val at = when (values.size) {
                    0 -> ""
                    1 -> strings.get(unit.atFirst, values[0])
                    else -> strings.get(unit.atAll, enumerate(values))
                }
                enumerate(listOf(at, enumerate(others)).filter { it.isNotEmpty() })
            }
            else -> ""
        }
    }

    private fun clock(vararg parts: Int) = parts.joinToString(":", transform = { twoDigits(it) })

    private fun twoDigits(n: Int) = n.toString().padStart(2, '0')

    private fun time(): String {
        val hours = fields[CronFieldName.HOUR]?.expression ?: FieldExpression.always()
        val minutes = fields[CronFieldName.MINUTE]?.expression ?: FieldExpression.always()
        val seconds = fields[CronFieldName.SECOND]?.expression ?: On(IntegerFieldValue(0))
        val hour = (hours as? On)?.time?.value
        val minute = (minutes as? On)?.time?.value
        val second = (seconds as? On)?.time?.value
        val everySecond = strings.get(SECOND.every)
        val everyMinute = strings.get(MINUTE.every)

        /** "every 2 hours at minute 5 and second 7" */
        fun hourly(every: String, minute: Int, second: Int) =
            if (second == 0) strings.get(R.string.cron_desc_every_at_minute, every, minute.toString())
            else strings.get(R.string.cron_desc_every_at_minute_second, every, minute.toString(), second.toString())

        if (hours is Always) when {
            minutes is Always && seconds is Always -> return everySecond
            minutes is Always && second == 0 -> return everyMinute
            minutes is Always && second != null -> return strings.get(R.string.cron_desc_every_at_second, everyMinute, twoDigits(second))
            minute == 0 && second == 0 -> return strings.get(HOUR.every)
            minute != null && second != null -> return hourly(strings.get(HOUR.every), minute, second)
            minute != null && seconds is Always -> return strings.get(R.string.cron_desc_every_second_at_minute, twoDigits(minute))
            minutes is Every && minutes.expression !is Between && second == 0 -> return every(minutes.period.value, MINUTE)
        }
        if (hour != null) when {
            minute != null && seconds is Always -> return strings.get(R.string.cron_desc_every_second_at_time, clock(hour, minute))
            minute != null && second == 0 -> return strings.get(R.string.cron_desc_at_time, clock(hour, minute))
            minute != null && second != null -> return strings.get(R.string.cron_desc_at_time, clock(hour, minute, second))
            minutes is Between && (second != null || seconds is Always) -> {
                val from = minutes.from.value as? Int
                val to = minutes.to.value as? Int
                if (from != null && to != null) return between(if (second != null) everyMinute else everySecond, clock(hour, from), clock(hour, to))
            }
        }
        if (hours is Every && minute != null && second != null) {
            val every = field(hours, HOUR)
            return if (hours.period.value == 1 && minute == 0 && second == 0) every else hourly(every, minute, second)
        }
        // "every second at 9 and 10 hours" needs no "every minute".
        val noMinutes = minute == 0 && second != null || minutes is Always && (hours is Always || (hours is And || hours is On) && seconds is Always)
        return join(
            listOf(
                if (second == 0) "" else if (seconds is Always) everySecond else field(seconds, SECOND),
                if (noMinutes) "" else if (minutes is Always) everyMinute else field(minutes, MINUTE),
                field(hours, HOUR)
            )
        )
    }

    private fun dayOfMonth(): String = field(fields[CronFieldName.DAY_OF_MONTH]?.expression, DAY, special = { day ->
        val before = day.nth.value
        when (day.specialChar.value) {
            SpecialChar.W -> strings.get(R.string.cron_desc_nearest_weekday, day.time.value.toString())
            SpecialChar.LW -> strings.get(R.string.cron_desc_last_working_day)
            SpecialChar.L -> when {
                before > 1 -> strings.plural(R.plurals.cron_desc_days_before_last_day, before)
                before == 1 -> strings.get(R.string.cron_desc_day_before_last_day)
                else -> strings.get(R.string.cron_desc_last_day)
            }
            else -> null
        }
    })

    private fun month(): String {
        val e = fields[CronFieldName.MONTH]?.expression
        return if (e is Every) field(e, MONTH) else field(e, MONTH) { n -> MONTH_NAMES.getOrNull(n - 1)?.let { strings.get(it) } ?: n.toString() }
    }

    private fun weekday(): String {
        val monday = (cron.cronDefinition.getFieldDefinition(CronFieldName.DAY_OF_WEEK) as? DayOfWeekFieldDefinition)?.mondayDoWValue?.mondayDoWValue ?: 1
        // Sunday comes before Monday where it is 0 or, in Quartz, 1. A lone L has the value -1 and is every Saturday.
        fun name(n: Int) = strings.get(if (n == -1) R.string.cron_weekday_saturday else WEEKDAY_NAMES.getOrElse(n - monday) { R.string.cron_weekday_sunday })
        return field(fields[CronFieldName.DAY_OF_WEEK]?.expression, WEEKDAY, special = { day ->
            when {
                day.specialChar.value == SpecialChar.HASH -> strings.get(R.string.cron_desc_nth_weekday, name(day.time.value), day.nth.value.toString())
                day.specialChar.value == SpecialChar.L && day.time.value != -1 -> strings.get(R.string.cron_desc_last_weekday, name(day.time.value))
                else -> null
            }
        }, ::name)
    }

    private fun year(): String = field(fields[CronFieldName.YEAR]?.expression, YEAR)
}

/** Runs after and up to a moment, nearest first. */
internal class CronRuns(val next: List<ZonedDateTime>, val previous: List<ZonedDateTime>)

/** Up to [count] runs on each side of [now], where a run in the current [unit] (minute or second) counts as previous. */
internal fun cronRuns(cron: Cron, now: ZonedDateTime, unit: ChronoUnit, count: Int): CronRuns {
    val time = ExecutionTime.forCron(cron)
    val start = now.truncatedTo(unit)
    // Both searches leave out the moment they start from.
    return CronRuns(
        generateSequence(time.nextExecution(start).orElse(null)) { time.nextExecution(it).orElse(null) }.take(count).toList(),
        generateSequence(time.lastExecution(start.plus(1, unit)).orElse(null)) { time.lastExecution(it).orElse(null) }.take(count).toList()
    )
}

/** How day and weekday combine when [expr] sets both, else null. */
internal fun dayRule(dialect: CronDialect, expr: String): UiText? {
    val f = normalizeCron(dialect, expr).split(SPACES).let { if (dialect.hasSeconds) it.drop(1) else it }
    if (f.size != 5 || isEveryDay(f[2]) || isEveryDay(f[4])) return null
    return when {
        dialect.needsBothDays -> uiText(R.string.cron_rule_both_days)
        dialect != CronDialect.UNIX -> null
        f[2].startsWith("*") || f[4].startsWith("*") -> uiText(R.string.cron_rule_star_day)
        else -> uiText(R.string.cron_rule_either_day)
    }
}

/** A step of 1 counts as a plain star, also for crontab and Kubernetes. */
private fun isEveryDay(field: String) = field == "*" || field == "?" || field == "*/1"

/** A number outside its field's range; [field] is the label of the Builder field. */
internal class CronFieldError(@StringRes val field: Int, val text: UiText)

private val FIELD_LABELS = mapOf(
    CronFieldName.SECOND to R.string.cron_field_second, CronFieldName.MINUTE to R.string.cron_field_minute, CronFieldName.HOUR to R.string.cron_field_hour,
    CronFieldName.DAY_OF_MONTH to R.string.cron_field_day_of_month, CronFieldName.MONTH to R.string.cron_field_month, CronFieldName.DAY_OF_WEEK to R.string.cron_field_day_of_week,
    CronFieldName.YEAR to R.string.cron_field_year, CronFieldName.DAY_OF_YEAR to R.string.cron_field_day_of_year
)

/** The first number outside the range [dialect] allows for its field, or null when every number is in range. */
internal fun cronRangeError(dialect: CronDialect, expr: String): CronFieldError? {
    val defs = CronDefinitionBuilder.instanceDefinitionFor(dialect.type).fieldDefinitions.sortedBy { it.fieldName.order }
    val fields = normalizeCron(dialect, expr).split(SPACES)
    fields.zip(defs).forEachIndexed { i, (value, def) ->
        // AWS has no seconds: the leading 0 comes from normalizeCron.
        if (dialect == CronDialect.AWS && i == 0) return@forEachIndexed
        val range = def.constraints.startRange..def.constraints.endRange
        val label = FIELD_LABELS.getValue(def.fieldName)
        // Values only: the step after / and the nth after # are not field values.
        val bad = value.split(",").flatMap { it.substringBefore('/').substringBefore('#').split('-') }
            .mapNotNull { it.toIntOrNull() }.firstOrNull { it !in range }
        if (bad != null) return CronFieldError(label, uiText(R.string.cron_error_out_of_range, uiText(label), bad, dialect.label, range.first, range.last))
    }
    return null
}

/**
 * Builder fields joined for [dialect]. Quartz-style dialects need ? in day or weekday, so a * there
 * becomes ? on the side that is not set.
 */
internal fun buildCron(dialect: CronDialect, sec: String, min: String, hour: String, day: String, month: String, weekday: String): String {
    var d = day
    var w = weekday
    if (dialect == CronDialect.QUARTZ || dialect == CronDialect.AWS) {
        if (w == "*" || w == "?") {
            w = "?"
            if (d == "?") d = "*"
        } else if (d == "*") d = "?"
    } else if (!dialect.hasSeconds) {
        // Unix and cron4j don't know the ? a Quartz schedule brings along.
        if (d == "?") d = "*"
        if (w == "?") w = "*"
    }
    return when (dialect) {
        CronDialect.UNIX, CronDialect.CRON4J -> "$min $hour $d $month $w"
        CronDialect.AWS -> "cron($min $hour $d $month $w *)"
        else -> "$sec $min $hour $d $month $w"
    }
}

private val DAY_NUMBER = Regex("(?<![/#\\d])\\d+")

/** The Builder's weekday for another dialect: Quartz and AWS count from 1 = Sunday, the others from 0. */
internal fun weekdayFor(from: CronDialect, to: CronDialect, field: String): String {
    val quartz = from.type == CronType.QUARTZ
    if (quartz == (to.type == CronType.QUARTZ)) return field
    if (runCatching { parseCron(from, buildCron(from, "0", "0", "0", "*", "*", field)) }.isFailure) return field
    fun shift(s: String) = DAY_NUMBER.replace(s) { m -> m.value.toInt().let { if (quartz) it - 1 else it % 7 + 1 }.toString() }
    // Null for L and #, which have a single day to shift.
    val unix = runCatching { unixWeekday(field, if (quartz) 1 else 0, everyDay = "0-6") }.getOrNull()
    return if (quartz) unix ?: shift(field) else shift(unix ?: field)
}

/**
 * [expr] as the Builder's six fields, seconds first ("0" where the dialect has none). Null when the Builder can't
 * hold it: an invalid expression, a macro or a set year.
 */
internal fun builderFields(dialect: CronDialect, expr: String): List<String>? {
    if (runCatching { parseCron(dialect, expr) }.isFailure) return null
    val f = expr.trim().let { if (dialect == CronDialect.AWS) normalizeCron(dialect, it) else if (dialect.hasSeconds) it else "0 $it" }.split(SPACES)
    return when {
        f.size == 7 && isEveryDay(f[6]) -> f.dropLast(1)
        f.size == 6 -> f
        else -> null
    }
}

/**
 * The schedule as 5 fields that crontab, Kubernetes and GitHub all accept; throws with a reason when it can't be
 * expressed (seconds other than 0, a fixed year, or L, W and #).
 */
internal fun toUnixFields(dialect: CronDialect, expr: String): List<String> {
    var f = normalizeCron(dialect, expr).split(SPACES)
    if (dialect == CronDialect.UNIX || dialect == CronDialect.CRON4J) {
        requireUi(f.size == 5) { uiText(R.string.cron_error_needs_5_fields) }
    } else {
        requireUi(f.size in 6..7) { uiText(R.string.cron_error_needs_6_or_7_fields) }
        requireUi(f[0] == "0") { uiText(R.string.cron_error_uses_seconds) }
        if (f.size == 7) {
            requireUi(isEveryDay(f[6])) { uiText(R.string.cron_error_uses_year, f[6]) }
            f = f.dropLast(1)
        }
        f = f.drop(1)
    }
    f = f.map { if (isEveryDay(it)) "*" else it }
    requireUi(f.none { Regex("[LW#]").containsMatchIn(it.uppercase().replace(NAMES, "")) }) { uiText(R.string.cron_error_uses_special) }
    val quartz = dialect.type == CronType.QUARTZ
    val five = f.take(4).mapIndexed { i, v ->
        // In the day field a star makes crontab need both days, so keep it out when the weekday is set too.
        unixField(v, FIELD_RANGES[i], if (i == 3) MONTHS else emptyList(), starStep = i != 2 || f[4] == "*")
    } + unixWeekday(f[4], if (quartz) 1 else 0, everyDay = if (f[2] == "*" || dialect.needsBothDays) "*" else "0-6")
    requireUi(runCatching { parseCron(CronDialect.UNIX, five.joinToString(" ")) }.isSuccess) { uiText(R.string.cron_error_not_unix) }
    return five
}

/** [field] without a/n steps and without ranges that wrap around, which only other dialects allow. */
private fun unixField(field: String, range: IntRange, names: List<String>, starStep: Boolean): String = field.split(",").joinToString(",") { part ->
    val m = Regex("(\\w+)/(\\d+)").matchEntire(part) ?: return@joinToString wrappedRange(part, range, names) ?: part
    val (start, step) = m.destructured
    val first = names.indexOf(start.uppercase()).let { if (it >= 0) it + range.first else start.toInt() }
    if (first == range.first && starStep) "*/$step" else "$first-${range.last}/$step"
}

/**
 * The weekday field with numbers 0-6 from Sunday, where [base] is the number [field] uses for Sunday. Names and
 * ascending ranges stay as they are, except that a range from SUN gets numbers: cron-utils reads that SUN as 7. A 7, a range over the end of the week or an a/n step turns the field into a
 * list, or into [everyDay] when it covers the week.
 */
private fun unixWeekday(field: String, base: Int, everyDay: String): String {
    fun number(s: String) = WEEKDAYS.indexOf(s.uppercase()).let { if (it >= 0) it else s.toInt() - base }
    var portable = true
    val days = sortedSetOf<Int>()
    val text = field.split(",").joinToString(",") { part ->
        val step = part.substringAfter('/', "")
        val by = step.toIntOrNull() ?: 1
        if (part.startsWith("*")) {
            days += 0..6 step by
            return@joinToString part
        }
        val names = part.substringBefore('/').split('-')
        val ends = names.map(::number)
        val to = if (ends.size == 2) ends[1] else if (step.isNotEmpty()) 6 else ends[0]
        val from = if (ends[0] == 7 && to != 7) 0 else ends[0]
        if (ends.any { it > 6 } || to < from || ends.size == 1 && step.isNotEmpty()) portable = false
        days += (from..(if (to < from) to + 7 else to) step by).map { it % 7 }
        names.joinToString("-") { if (it.toIntOrNull() == null && (from > 0 || to == 0)) it else number(it).toString() } + if (step.isEmpty()) "" else "/$step"
    }
    return if (portable) text else if (days.size == 7) everyDay else days.joinToString(",")
}

private val WEEKDAYS = listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT")
private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

private val NAMES = Regex((WEEKDAYS + MONTHS).joinToString("|"))

/** Values of minute, hour, day and month. */
private val FIELD_RANGES = listOf(0..59, 0..23, 1..31, 1..12)

internal enum class CronTarget(val label: UiText) {
    CRONTAB(uiText(R.string.cron_target_crontab)),
    KUBERNETES(UiText.Plain("Kubernetes CronJob")),
    GITHUB(UiText.Plain("GitHub Actions")),
    SPRING(UiText.Plain("Spring @Scheduled")),
    SYSTEMD(UiText.Plain("systemd OnCalendar"))
}

/** Refuses a conversion that would swap "day and weekday" for "day or weekday". */
private fun requireSameDayRule(target: CronTarget, dialect: CronDialect, five: List<String>) {
    if (five[2] == "*" || five[4] == "*") return
    val sameRule = when (target) {
        CronTarget.SPRING, CronTarget.SYSTEMD -> dialect.needsBothDays
        // crontab needs both when one of them starts with a star, like */2; Kubernetes and GitHub never do.
        CronTarget.CRONTAB -> !dialect.needsBothDays || five[2].startsWith("*") || five[4].startsWith("*")
        CronTarget.KUBERNETES, CronTarget.GITHUB -> !dialect.needsBothDays
    }
    val strict = if (dialect.needsBothDays) UiText.Plain(dialect.label) else target.label
    requireUi(sameRule) { uiText(R.string.cron_error_day_rule, strict) }
}

/** Copy-ready snippet for [target]; throws with a reason when the schedule can't be converted. */
internal fun cronSnippet(target: CronTarget, dialect: CronDialect, expr: String, zone: ZoneId): String {
    if (target == CronTarget.SPRING) {
        val six = if (dialect == CronDialect.SPRING) expr.trim() else "0 " + toUnixFields(dialect, expr).also { requireSameDayRule(target, dialect, it) }.joinToString(" ")
        return "@Scheduled(cron = \"$six\", zone = \"${zone.id}\")"
    }
    val five = toUnixFields(dialect, expr).also { requireSameDayRule(target, dialect, it) }.joinToString(" ")
    return when (target) {
        CronTarget.CRONTAB -> "CRON_TZ=${zone.id}\n$five /path/to/command"
        CronTarget.KUBERNETES -> """
            |apiVersion: batch/v1
            |kind: CronJob
            |metadata:
            |  name: my-job
            |spec:
            |  schedule: "$five"
            |  timeZone: "${zone.id}"
            |  jobTemplate:
            |    spec:
            |      template:
            |        spec:
            |          containers:
            |            - name: my-job
            |              image: busybox
            |              command: ["/bin/sh", "-c", "echo hello"]
            |          restartPolicy: OnFailure
        """.trimMargin()
        CronTarget.GITHUB -> "on:\n  schedule:\n    # GitHub runs schedules in UTC.\n    - cron: \"$five\""
        CronTarget.SYSTEMD -> "[Timer]\nOnCalendar=${toOnCalendar(five.split(" "))} ${zone.id}\nPersistent=true"
        CronTarget.SPRING -> error("handled above")
    }
}

private val SYSTEMD_DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** Simple cases only: *, numbers, names, lists, ranges and * /n steps. systemd needs day and weekday to match both. */
internal fun toOnCalendar(f: List<String>): String {
    fun numbers(v: String, names: List<String>, first: Int) =
        Regex("[A-Za-z]{3}").replace(v) { m -> names.indexOf(m.value.uppercase()).let { if (it >= 0) "${it + first}" else m.value } }
    val (min, hour, day) = f
    val month = numbers(f[3], MONTHS, 1)
    fun field(v: String, stepStart: Int): String = v.split(",").joinToString(",") { part ->
        when {
            part == "*" -> "*"
            Regex("\\*/\\d+").matches(part) -> "$stepStart/${part.substringAfter('/')}"
            Regex("\\d+(-\\d+)?").matches(part) -> part.replace("-", "..")
            else -> throw UiException(R.string.cron_error_uses_part, part)
        }
    }
    val days = if (f[4] == "*") emptyList() else numbers(f[4], WEEKDAYS, 0).split(",").map { part ->
        val r = part.split("-")
        requireUi(r.size <= 2 && r.all { Regex("[0-7]").matches(it) }) { uiText(R.string.cron_error_uses_weekday, part) }
        val from = r[0].toInt()
        // SUN is 0, but at the end of a range it is the last day.
        val to = r.last().toInt().let { if (it == 0 && from > 0) 7 else it }
        requireUi(from <= to) { uiText(R.string.cron_error_uses_weekday, part) }
        when {
            to - from >= 6 -> ""
            from == to -> SYSTEMD_DAYS[from]
            // systemd counts from Monday and rejects a range that starts on Sunday.
            from == 0 -> "Sun,Mon" + if (to > 1) "..${SYSTEMD_DAYS[to]}" else ""
            else -> "${SYSTEMD_DAYS[from]}..${SYSTEMD_DAYS[to]}"
        }
    }
    val weekday = if (days.isEmpty() || "" in days) "" else days.joinToString(",") + " "
    return "$weekday*-${field(month, 1)}-${field(day, 1)} ${field(hour, 0)}:${field(min, 0)}:00"
}
