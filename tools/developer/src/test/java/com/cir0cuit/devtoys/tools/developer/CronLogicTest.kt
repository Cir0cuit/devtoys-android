package com.cir0cuit.devtoys.tools.developer

import com.cronutils.model.time.ExecutionTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class CronLogicTest {
    private val utc = ZoneId.of("UTC")
    private val noon = ZonedDateTime.of(2026, 10, 17, 12, 0, 0, 0, utc) // a Saturday

    private fun next(d: CronDialect, e: String) = ExecutionTime.forCron(parseCron(d, e).first).nextExecution(noon).get()
    private fun reason(block: () -> Any) = runCatching(block).exceptionOrNull()?.message.orEmpty()

    @Test fun dialectsParse() {
        assertEquals(ZonedDateTime.of(2026, 10, 19, 9, 0, 0, 0, utc), next(CronDialect.UNIX, "0 9 * * MON-FRI"))
        assertEquals(ZonedDateTime.of(2026, 10, 18, 0, 0, 0, 0, utc), next(CronDialect.UNIX, "@daily"))
        assertEquals(ZonedDateTime.of(2026, 10, 18, 0, 0, 0, 0, utc), next(CronDialect.SPRING, "@daily"))
        assertEquals(ZonedDateTime.of(2026, 10, 31, 9, 0, 0, 0, utc), next(CronDialect.QUARTZ, "0 0 9 L * ?"))
        assertEquals(ZonedDateTime.of(2026, 10, 17, 12, 5, 0, 0, utc), next(CronDialect.AWS, "cron(0/5 * ? * * *)"))
        assertEquals(ZonedDateTime.of(2026, 10, 19, 9, 0, 0, 0, utc), next(CronDialect.CRON4J, "0 9 * * MON-FRI"))
        assertTrue(runCatching { parseCron(CronDialect.UNIX, "0 0 9 * * *") }.isFailure)
    }

    @Test fun rangeErrorNamesFieldAndRange() {
        val unix = cronRangeError(CronDialect.UNIX, "61 * * * *")!!
        assertEquals("Minute", unix.field)
        assertEquals("Minute 61 is out of range. Unix allows 0-59.", unix.message)
        assertEquals("Hour 99 is out of range. cron4j allows 0-23.", cronRangeError(CronDialect.CRON4J, "* 99 * * *")!!.message)
        assertEquals("Day of week", cronRangeError(CronDialect.CRON4J, "0 0 * * 1-7")!!.field)
        assertEquals("Second", cronRangeError(CronDialect.SPRING, "60 0 0 * * *")!!.field)
        assertEquals("Day of week", cronRangeError(CronDialect.QUARTZ, "0 0 0 ? * 0")!!.field)
        assertEquals("Month", cronRangeError(CronDialect.AWS, "cron(0 0 ? 13 * *)")!!.field)
        assertEquals("Hour", cronRangeError(CronDialect.AWS, buildCron(CronDialect.AWS, "0", "*", "99", "*", "*", "*"))!!.field)
        // Steps and nth weekday are not field values.
        assertEquals(null, cronRangeError(CronDialect.UNIX, "*/90 * * * *"))
        assertEquals(null, cronRangeError(CronDialect.QUARTZ, "0 0 0 ? * 2#5"))
        assertEquals(null, cronRangeError(CronDialect.UNIX, "5 * * * *"))
    }

    @Test fun builderAddsQuestionMarkForQuartz() {
        assertEquals("0 0 9 * * ?", buildCron(CronDialect.QUARTZ, "0", "0", "9", "*", "*", "*"))
        assertEquals("0 0 9 ? * MON-FRI", buildCron(CronDialect.QUARTZ, "0", "0", "9", "*", "*", "MON-FRI"))
        assertEquals("cron(0 9 * * ? *)", buildCron(CronDialect.AWS, "0", "0", "9", "*", "*", "*"))
        assertEquals("0 9 * * MON-FRI", buildCron(CronDialect.UNIX, "0", "0", "9", "*", "*", "MON-FRI"))
        parseCron(CronDialect.QUARTZ, buildCron(CronDialect.QUARTZ, "0", "*/5", "*", "*", "*", "*"))
        parseCron(CronDialect.AWS, buildCron(CronDialect.AWS, "0", "*/5", "*", "*", "*", "SAT,SUN"))
    }

    @Test fun builderFieldsFitEveryDialect() {
        for (from in CronDialect.entries) {
            val f = builderFields(from, from.sample)!!
            for (to in CronDialect.entries) parseCron(to, buildCron(to, f[0], f[1], f[2], f[3], f[4], weekdayFor(from, to, f[5])))
        }
        assertEquals("0/5 * * * *", buildCron(CronDialect.UNIX, "0", "0/5", "*", "?", "*", "*"))
        assertEquals("0 9 1 * *", buildCron(CronDialect.CRON4J, "0", "0", "9", "1", "*", "?"))
    }

    // Quartz counts weekdays 1-7 from Sunday, Unix, Spring and cron4j 0-6 from Sunday with 7 as a second Sunday.
    @Test fun builderKeepsTheWeekdaysOfAnotherDialect() {
        fun toQuartz(w: String, from: CronDialect = CronDialect.UNIX) = weekdayFor(from, CronDialect.QUARTZ, w)
        fun toUnix(w: String) = weekdayFor(CronDialect.QUARTZ, CronDialect.UNIX, w)
        assertEquals("2-6", toQuartz("1-5"))
        assertEquals("1-5", toQuartz("0-4"))
        assertEquals("1", toQuartz("7"))
        assertEquals("1-7", toQuartz("1-7"))
        assertEquals("2-6/2", toQuartz("1-5/2"))
        assertEquals("MON-FRI", toQuartz("MON-FRI"))
        assertEquals("*", toQuartz("*"))
        assertEquals("3#1", toQuartz("2#1", CronDialect.SPRING))
        assertEquals("6L", toQuartz("5L", CronDialect.SPRING))
        assertEquals("1-5", toUnix("2-6"))
        assertEquals("0,1,6", toUnix("7-2"))
        assertEquals("5#3", weekdayFor(CronDialect.QUARTZ, CronDialect.SPRING, "6#3"))
        assertEquals("5L", weekdayFor(CronDialect.AWS, CronDialect.SPRING, "6L"))
        // Same base, or not a weekday yet.
        assertEquals("1-5", weekdayFor(CronDialect.UNIX, CronDialect.SPRING, "1-5"))
        assertEquals("2-6", weekdayFor(CronDialect.QUARTZ, CronDialect.AWS, "2-6"))
        assertEquals("1-", toQuartz("1-"))
        assertEquals("0", toUnix("0"))
    }

    @Test fun convertsToUnixFields() {
        assertEquals("0 9 * * 1-5", toUnixFields(CronDialect.QUARTZ, "0 0 9 ? * 2-6").joinToString(" "))
        assertEquals("*/5 * * * *", toUnixFields(CronDialect.AWS, "cron(0/5 * ? * * *)").joinToString(" "))
        assertEquals("10-59/15 * * * *", toUnixFields(CronDialect.QUARTZ, "0 10/15 * * * ?").joinToString(" "))
        assertEquals("0 9 * * MON-FRI", toUnixFields(CronDialect.SPRING, "0 0 9 * * MON-FRI").joinToString(" "))
        assertEquals("0 0 * * *", toUnixFields(CronDialect.UNIX, "@daily").joinToString(" "))
        // Sunday to Thursday: SUN is 0 in crontab(5).
        assertEquals("0 9 * * 0-4", toUnixFields(CronDialect.QUARTZ, "0 0 9 ? * SUN-THU").joinToString(" "))
        assertEquals("0 9 * * 0-4", toUnixFields(CronDialect.AWS, "cron(0 9 ? * SUN-THU *)").joinToString(" "))
        assertEquals("0 9 * * 0-4", toUnixFields(CronDialect.CRON4J, "0 9 * * SUN-THU").joinToString(" "))
        assertEquals("0 9 * * 0-6", toUnixFields(CronDialect.SPRING, "0 0 9 * * SUN-SAT").joinToString(" "))
        assertEquals("0 9 * * SUN", toUnixFields(CronDialect.QUARTZ, "0 0 9 ? * SUN").joinToString(" "))
        assertTrue(reason { toUnixFields(CronDialect.SPRING, "*/5 * * * * *") }.contains("second"))
        assertTrue(reason { toUnixFields(CronDialect.QUARTZ, "0 0 9 L * ?") }.contains("L, W or #"))
        assertTrue(reason { toUnixFields(CronDialect.QUARTZ, "0 0 9 ? * 6#3") }.contains("L, W or #"))
        assertTrue(reason { toUnixFields(CronDialect.QUARTZ, "0 0 9 ? * * 2027") }.contains("year"))
    }

    @Test fun snippets() {
        val ams = ZoneId.of("Europe/Amsterdam")
        assertEquals("CRON_TZ=Europe/Amsterdam\n*/5 * * * * /path/to/command", cronSnippet(CronTarget.CRONTAB, CronDialect.UNIX, "*/5 * * * *", ams))
        assertTrue(cronSnippet(CronTarget.KUBERNETES, CronDialect.UNIX, "*/5 * * * *", ams).contains("  schedule: \"*/5 * * * *\"\n  timeZone: \"Europe/Amsterdam\""))
        assertTrue(cronSnippet(CronTarget.GITHUB, CronDialect.UNIX, "0 9 * * 1-5", ams).contains("- cron: \"0 9 * * 1-5\""))
        assertEquals("@Scheduled(cron = \"0 0 9 * * 1-5\", zone = \"Europe/Amsterdam\")", cronSnippet(CronTarget.SPRING, CronDialect.UNIX, "0 9 * * 1-5", ams))
        assertEquals("[Timer]\nOnCalendar=Mon..Fri *-*-* 9:0/15:00 Europe/Amsterdam\nPersistent=true", cronSnippet(CronTarget.SYSTEMD, CronDialect.UNIX, "*/15 9 * * 1-5", ams))
    }

    @Test fun onCalendarRefusesWhatItCannotExpress() {
        assertEquals("*-*-1,15 0:0:00", toOnCalendar("0 0 1,15 * *".split(" ")))
        assertEquals("*-1..6-* 3:30:00", toOnCalendar("30 3 * 1-6 *".split(" ")))
        assertTrue(reason { toOnCalendar("0 0 * * */2".split(" ")) }.contains("weekday"))
        assertTrue(reason { toOnCalendar("1-30/5 0 * * *".split(" ")) }.contains("1-30/5"))
    }

    // systemd counts weekdays from Monday and refuses a range whose start is after its end.
    @Test fun onCalendarWeekdaysAndNames() {
        fun days(w: String) = toOnCalendar("0 0 * * $w".split(" ")).substringBefore("*-").trim()
        assertEquals("Mon..Fri", days("MON-FRI"))
        assertEquals("Sat,Sun", days("sat,sun"))
        assertEquals("Fri..Sun", days("FRI-SUN"))
        assertEquals("Sun,Mon..Fri", days("0-5"))
        assertEquals("Sun,Mon", days("0-1"))
        assertEquals("", days("0-6"))
        assertEquals("", days("0-7"))
        assertEquals("*-1..3-* 0:0:00", toOnCalendar("0 0 * JAN-MAR *".split(" ")))
    }

    private fun unix(d: CronDialect, e: String) = toUnixFields(d, e).joinToString(" ")

    // cronie takes a step only after * or a range and no descending range; robfig/cron (Kubernetes) allows weekdays 0-6.
    @Test fun rewritesWhatCrontabOrKubernetesReject() {
        assertEquals("*/15 * * * *", unix(CronDialect.UNIX, "0/15 * * * *"))
        assertEquals("0 0 * * 0", unix(CronDialect.UNIX, "0 0 * * 7"))
        assertEquals("0 0 * * 0,5,6", unix(CronDialect.UNIX, "0 0 * * 5-7"))
        assertEquals("0 0 * * 0,5,6", unix(CronDialect.UNIX, "0 0 * * FRI-SUN"))
        assertEquals("0 0 * * *", unix(CronDialect.UNIX, "0 0 * * 1-7"))
        assertEquals("0 0 * * 0,1,6", unix(CronDialect.QUARTZ, "0 0 0 ? * SAT-MON"))
        assertEquals("0 0 * * 0,1,6", unix(CronDialect.QUARTZ, "0 0 0 ? * 7-2"))
        assertEquals("0 0 * * 0,2,4,6", unix(CronDialect.QUARTZ, "0 0 0 ? * 1/2"))
        assertEquals("0 0 * * 1-5", unix(CronDialect.UNIX, "0 0 * * 1-5"))
        // Every weekday next to a set day still means "every day" for Unix cron, so the field must not become a star.
        assertEquals("0 0 13 * 0-6", unix(CronDialect.UNIX, "0 0 13 * 1-7"))
        assertTrue(reason { unix(CronDialect.CRON4J, "0 0 L * *") }.contains("L, W or #"))
    }

    // Quartz allows "overflowing" ranges such as 22-2 and NOV-FEB.
    @Test fun quartzRangesMayWrapAround() {
        assertEquals("0 0,1,22,23 * * *", unix(CronDialect.QUARTZ, "0 0 22-1 * * ?"))
        assertEquals("0 0 1 1,2,11,12 *", unix(CronDialect.QUARTZ, "0 0 0 1 NOV-FEB ?"))
        val runs = cronRuns(parseCron(CronDialect.QUARTZ, "0 0 22-1 * * ?").first, noon, ChronoUnit.SECONDS, 4)
        assertEquals(listOf(10L, 11L, 12L, 13L).map { noon.plusHours(it) }, runs.next)
        // 58-1 in the seconds field: 12:00:01, then :58, :59, 12:01:00 and 12:01:01.
        val seconds = cronRuns(parseCron(CronDialect.QUARTZ, "58-1 * * * * ?").first, noon, ChronoUnit.SECONDS, 5)
        assertEquals(listOf(1L, 58L, 59L, 60L, 61L).map { noon.plusSeconds(it) }, seconds.next)
    }

    @Test fun springMacrosConvert() {
        assertEquals("0 0 * * *", unix(CronDialect.SPRING, "@daily"))
        assertEquals("0 0 * * 0", unix(CronDialect.SPRING, "@Weekly"))
        assertTrue(cronSnippet(CronTarget.SPRING, CronDialect.SPRING, "@daily", utc).contains("\"@daily\""))
    }

    /** Unix cron runs when either day matches, Spring, cron4j and systemd when both do. */
    @Test fun refusesToSwapEitherDayForBothDays() {
        fun converts(t: CronTarget, d: CronDialect, e: String) = runCatching { cronSnippet(t, d, e, utc) }.isSuccess
        fun targets(d: CronDialect, e: String) = CronTarget.entries.filter { converts(it, d, e) }
        assertEquals(listOf(CronTarget.CRONTAB, CronTarget.KUBERNETES, CronTarget.GITHUB), targets(CronDialect.UNIX, "0 0 13 * 5"))
        assertEquals(listOf(CronTarget.CRONTAB, CronTarget.KUBERNETES, CronTarget.GITHUB), targets(CronDialect.UNIX, "0 0 */2 * 1"))
        assertEquals(listOf(CronTarget.SPRING, CronTarget.SYSTEMD), targets(CronDialect.SPRING, "0 0 0 13 * 5"))
        assertEquals(listOf(CronTarget.SPRING, CronTarget.SYSTEMD), targets(CronDialect.CRON4J, "0 0 13 * 5"))
        // crontab needs both when a day field starts with a star; Kubernetes does not.
        assertEquals(listOf(CronTarget.CRONTAB, CronTarget.SPRING, CronTarget.SYSTEMD), targets(CronDialect.SPRING, "0 0 0 */2 * 1"))
        assertEquals(CronTarget.entries.toList(), targets(CronDialect.UNIX, "0 0 13 * *"))
        // robfig/cron and cronie both treat */1 like *, so only the other day field counts.
        assertEquals(CronTarget.entries.toList(), targets(CronDialect.UNIX, "0 0 */1 * 1"))
        assertEquals(CronTarget.entries.toList(), targets(CronDialect.UNIX, "0 0 13 * */1"))
    }

    @Test fun dayRuleIsNamedWhenBothDaysAreSet() {
        assertTrue(dayRule(CronDialect.UNIX, "0 0 13 * 5")!!.contains("either"))
        assertTrue(dayRule(CronDialect.SPRING, "0 0 0 13 * 5")!!.contains("both"))
        assertTrue(dayRule(CronDialect.UNIX, "0 0 */2 * 1")!!.contains("Kubernetes"))
        assertEquals(null, dayRule(CronDialect.UNIX, "0 0 * * 5"))
        assertEquals(null, dayRule(CronDialect.UNIX, "0 0 */1 * 1"))
        assertEquals(null, dayRule(CronDialect.UNIX, "0 0 13 * */1"))
        assertEquals(null, dayRule(CronDialect.QUARTZ, "0 0 0 13 * ?"))
        assertEquals(null, dayRule(CronDialect.UNIX, "@daily"))
    }

    @Test fun currentRunIsTheLatestPreviousOne() {
        val cron = parseCron(CronDialect.UNIX, "*/5 * * * *").first
        val runs = cronRuns(cron, noon.plusMinutes(5).plusSeconds(30), ChronoUnit.MINUTES, 2)
        assertEquals(listOf(noon.plusMinutes(10), noon.plusMinutes(15)), runs.next)
        assertEquals(listOf(noon.plusMinutes(5), noon), runs.previous)
        val seconds = cronRuns(parseCron(CronDialect.SPRING, "0 */5 * * * *").first, noon.plusMinutes(4).plusSeconds(59), ChronoUnit.SECONDS, 1)
        assertEquals(listOf(noon.plusMinutes(5)), seconds.next)
        assertEquals(listOf(noon), seconds.previous)
    }

    @Test fun samplesAreValid() {
        CronDialect.entries.forEach { parseCron(it, it.sample) }
    }

    @Test fun builderTakesPlainExpressionsOnly() {
        assertEquals(listOf("0", "30", "2", "*", "*", "1-5"), builderFields(CronDialect.UNIX, " 30 2 * * 1-5 "))
        assertEquals(listOf("0", "0", "9", "?", "*", "MON-FRI"), builderFields(CronDialect.QUARTZ, "0 0 9 ? * MON-FRI"))
        assertEquals(listOf("0", "0/5", "*", "?", "*", "*"), builderFields(CronDialect.AWS, "cron(0/5 * ? * * *)"))
        assertEquals(listOf("0", "0", "12", "1/1", "*", "?"), builderFields(CronDialect.QUARTZ, "0 0 12 1/1 * ? *"))
        assertEquals(null, builderFields(CronDialect.UNIX, "@daily"))
        assertEquals(null, builderFields(CronDialect.SPRING, "@daily"))
        assertEquals(null, builderFields(CronDialect.QUARTZ, "0 0 9 ? * MON 2027"))
        assertEquals(null, builderFields(CronDialect.AWS, "cron(0 9 ? * MON 2027)"))
        assertEquals(null, builderFields(CronDialect.UNIX, "61 * * * *"))
    }
}
