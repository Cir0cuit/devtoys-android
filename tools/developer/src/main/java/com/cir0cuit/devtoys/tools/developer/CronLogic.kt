package com.cir0cuit.devtoys.tools.developer

import com.cronutils.descriptor.CronDescriptor
import com.cronutils.model.Cron
import com.cronutils.model.CronType
import com.cronutils.model.definition.CronDefinitionBuilder
import com.cronutils.model.field.CronFieldName
import com.cronutils.model.time.ExecutionTime
import com.cronutils.parser.CronParser
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A cron flavour; [sample] is a valid expression that runs every five minutes. */
internal enum class CronDialect(val label: String, val type: CronType, val hasSeconds: Boolean, fields: String, val sample: String) {
    UNIX("Unix", CronType.UNIX, false, "@daily or 5 fields (minute hour day month weekday)", "*/5 * * * *"),
    SPRING("Spring", CronType.SPRING53, true, "6 fields (second minute hour day month weekday)", "0 */5 * * * *"),
    QUARTZ("Quartz", CronType.QUARTZ, true, "6 or 7 fields (second minute hour day month weekday [year]) with ? in day or weekday", "0 0/5 * ? * *"),
    CRON4J("cron4j", CronType.CRON4J, false, "5 fields (minute hour day month weekday)", "*/5 * * * *"),
    AWS("AWS EventBridge", CronType.QUARTZ, false, "cron(minute hour day month weekday year) with ? in day or weekday", "cron(0/5 * ? * * *)");

    val hint = "$fields, like $sample"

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

/** Parsed cron and its English description; throws when invalid. "@reboot" has no schedule and is rejected. */
internal fun parseCron(dialect: CronDialect, expr: String): Pair<Cron, String> {
    val cron = CronParser(CronDefinitionBuilder.instanceDefinitionFor(dialect.type)).parse(normalizeCron(dialect, expr))
    return cron to CronDescriptor.instance(Locale.ENGLISH).describe(cron)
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
internal fun dayRule(dialect: CronDialect, expr: String): String? {
    val f = normalizeCron(dialect, expr).split(SPACES).let { if (dialect.hasSeconds) it.drop(1) else it }
    if (f.size != 5 || isEveryDay(f[2]) || isEveryDay(f[4])) return null
    return when {
        dialect.needsBothDays -> "Runs only when both the day of month and the weekday match."
        dialect != CronDialect.UNIX -> null
        f[2].startsWith("*") || f[4].startsWith("*") -> "crontab runs this only when both day and weekday match; Kubernetes when either does."
        else -> "Runs when either the day of month or the weekday matches."
    }
}

/** A step of 1 counts as a plain star, also for crontab and Kubernetes. */
private fun isEveryDay(field: String) = field == "*" || field == "?" || field == "*/1"

/** A number outside its field's range; [field] matches the Builder field label. */
internal class CronFieldError(val field: String, val message: String)

private val FIELD_LABELS = mapOf(
    CronFieldName.SECOND to "Second", CronFieldName.MINUTE to "Minute", CronFieldName.HOUR to "Hour",
    CronFieldName.DAY_OF_MONTH to "Day of month", CronFieldName.MONTH to "Month", CronFieldName.DAY_OF_WEEK to "Day of week",
    CronFieldName.YEAR to "Year", CronFieldName.DAY_OF_YEAR to "Day of year"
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
        if (bad != null) return CronFieldError(label, "$label $bad is out of range. ${dialect.label} allows ${range.first}-${range.last}.")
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
        require(f.size == 5) { "Needs 5 fields." }
    } else {
        require(f.size in 6..7) { "Needs 6 or 7 fields." }
        require(f[0] == "0") { "Runs at a second other than 0; Unix cron has minute precision." }
        if (f.size == 7) {
            require(isEveryDay(f[6])) { "Fixed to year ${f[6]}; Unix cron has no year field." }
            f = f.dropLast(1)
        }
        f = f.drop(1)
    }
    f = f.map { if (isEveryDay(it)) "*" else it }
    require(f.none { Regex("[LW#]").containsMatchIn(it.uppercase().replace(NAMES, "")) }) { "Uses L, W or #, which Unix cron does not have." }
    val quartz = dialect.type == CronType.QUARTZ
    val five = f.take(4).mapIndexed { i, v ->
        // In the day field a star makes crontab need both days, so keep it out when the weekday is set too.
        unixField(v, FIELD_RANGES[i], if (i == 3) MONTHS else emptyList(), starStep = i != 2 || f[4] == "*")
    } + unixWeekday(f[4], if (quartz) 1 else 0, everyDay = if (f[2] == "*" || dialect.needsBothDays) "*" else "0-6")
    require(runCatching { parseCron(CronDialect.UNIX, five.joinToString(" ")) }.isSuccess) { "Can't be written for Unix cron." }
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

internal enum class CronTarget(val label: String) {
    CRONTAB("crontab line"), KUBERNETES("Kubernetes CronJob"), GITHUB("GitHub Actions"), SPRING("Spring @Scheduled"), SYSTEMD("systemd OnCalendar")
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
    val strict = if (dialect.needsBothDays) dialect.label else target.label
    require(sameRule) { "Sets both day and weekday; $strict needs both to match, Unix cron either." }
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
            else -> throw IllegalArgumentException("Uses $part, which this conversion does not handle.")
        }
    }
    val days = if (f[4] == "*") emptyList() else numbers(f[4], WEEKDAYS, 0).split(",").map { part ->
        val r = part.split("-")
        require(r.size <= 2 && r.all { Regex("[0-7]").matches(it) }) { "Uses weekday $part, which this conversion does not handle." }
        val from = r[0].toInt()
        // SUN is 0, but at the end of a range it is the last day.
        val to = r.last().toInt().let { if (it == 0 && from > 0) 7 else it }
        require(from <= to) { "Uses weekday $part, which this conversion does not handle." }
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
