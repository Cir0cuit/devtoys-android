package com.cir0cuit.devtoys.tools.developer

import androidx.annotation.PluralsRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.abs

/** .NET ticks at the Unix epoch. */
private const val TICKS_EPOCH = 621355968000000000L

/** ponytail: one slab per line, capped; switch to a LazyColumn if people paste thousands. */
private const val MAX_BLOCKS = 50
private const val MAX_HEADER_CHARS = 200

private val ZONES: List<ZoneId> by lazy {
    (ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") } + "UTC")
        .sorted().map(ZoneId::of)
}

internal class ParsedTime(val kind: UiText, val instant: Instant)

/**
 * Reads one value: an integer is Unix seconds, milliseconds, microseconds, Windows FILETIME, .NET ticks or
 * nanoseconds, picked by magnitude; a decimal is Unix seconds, milliseconds or microseconds; text is ISO 8601
 * or RFC 1123. Null when unreadable.
 */
internal fun parseTimestamp(text: String, zone: ZoneId): ParsedTime? = readTimestamp(text, zone)?.takeIf { it.instant.orNullIfExtreme() != null }

private fun readTimestamp(text: String, zone: ZoneId): ParsedTime? = try {
    val s = text.trim()
    val v = s.toLongOrNull()
    when {
        v != null -> {
            val a = if (v == Long.MIN_VALUE) Long.MAX_VALUE else abs(v)
            when {
                a < 100_000_000_000L -> ParsedTime(Epoch.UNIX_S.label, Instant.ofEpochSecond(v))
                a < 100_000_000_000_000L -> ParsedTime(Epoch.UNIX_MS.label, Instant.ofEpochMilli(v))
                a < 100_000_000_000_000_000L ->
                    ParsedTime(Epoch.UNIX_US.label, Instant.ofEpochSecond(Math.floorDiv(v, 1_000_000L), Math.floorMod(v, 1_000_000L) * 1000))
                // FILETIME for the years 1917 to 2551; as .NET ticks these would be the years 317 to 951.
                v in 100_000_000_000_000_000L until 300_000_000_000_000_000L -> fromEpoch(Epoch.FILETIME, s, zone)?.let { ParsedTime(Epoch.FILETIME.label, it) }
                v in 300_000_000_000_000_000L until 1_000_000_000_000_000_000L -> (v - TICKS_EPOCH).let {
                    ParsedTime(Epoch.DOTNET.label, Instant.ofEpochSecond(Math.floorDiv(it, 10_000_000L), Math.floorMod(it, 10_000_000L) * 100))
                }
                else -> ParsedTime(Epoch.UNIX_NS.label, Instant.ofEpochSecond(Math.floorDiv(v, 1_000_000_000L), Math.floorMod(v, 1_000_000_000L)))
            }
        }
        s.matches(Regex("-?\\d+\\.\\d+")) -> {
            val a = decimalOf(s).abs()
            val epoch = when {
                a < BigDecimal(100_000_000_000L) -> Epoch.UNIX_S
                a < BigDecimal(100_000_000_000_000L) -> Epoch.UNIX_MS
                a < BigDecimal(100_000_000_000_000_000L) -> Epoch.UNIX_US
                else -> null
            }
            epoch?.let { parseAs(s, it, zone) }
        }
        else -> {
            val iso = toIsoForm(s)
            val city = cityName(zone)
            runCatching { ParsedTime(UiText.Plain("ISO 8601"), ZonedDateTime.parse(iso, DateTimeFormatter.ISO_ZONED_DATE_TIME).toInstant()) }.getOrNull()
                ?: runCatching { ParsedTime(uiText(R.string.timestamp_kind_iso_local, city), LocalDateTime.parse(iso).atZone(zone).toInstant()) }.getOrNull()
                ?: runCatching { ParsedTime(uiText(R.string.timestamp_kind_date, city), LocalDate.parse(iso).atStartOfDay(zone).toInstant()) }.getOrNull()
                ?: ParsedTime(UiText.Plain("RFC 1123"), ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant())
        }
    }
} catch (e: Exception) { null }

private val DATE_SPACE = Regex("^([+-]?\\d{4,}-\\d{2}-\\d{2}) ")
private val UTC_SUFFIX = Regex("(T[\\d:.]+)\\s*(?:UTC|GMT|Z)$", RegexOption.IGNORE_CASE)
private val OFFSET_SUFFIX = Regex("(T[\\d:.]+)\\s*([+-]\\d{2})(?::?(\\d{2}))?$")

/** The ISO 8601 spelling of common variants: a space before the time or offset, a UTC suffix, an offset like +0200. */
private fun toIsoForm(s: String): String = s
    .replaceFirst(DATE_SPACE, "$1T")
    .replaceFirst(UTC_SUFFIX, "$1Z")
    .replace(OFFSET_SUFFIX) { m -> m.groupValues[1] + m.groupValues[2] + ":" + m.groupValues[3].ifEmpty { "00" } }

private class RelativeUnit(val seconds: Long, @PluralsRes val ahead: Int, @PluralsRes val ago: Int)

private val RELATIVE_UNITS = listOf(
    RelativeUnit(31_536_000L, R.plurals.timestamp_in_years, R.plurals.timestamp_years_ago),
    RelativeUnit(2_592_000L, R.plurals.timestamp_in_months, R.plurals.timestamp_months_ago),
    RelativeUnit(604_800L, R.plurals.timestamp_in_weeks, R.plurals.timestamp_weeks_ago),
    RelativeUnit(86_400L, R.plurals.timestamp_in_days, R.plurals.timestamp_days_ago),
    RelativeUnit(3_600L, R.plurals.timestamp_in_hours, R.plurals.timestamp_hours_ago),
    RelativeUnit(60L, R.plurals.timestamp_in_minutes, R.plurals.timestamp_minutes_ago),
    RelativeUnit(1L, R.plurals.timestamp_in_seconds, R.plurals.timestamp_seconds_ago)
)

/** "in 3 hours", "2 days ago", "now". */
internal fun relativeTime(then: Instant, now: Instant, strings: Strings): String {
    val secs = Duration.between(now, then).seconds
    if (secs == 0L) return strings.get(R.string.timestamp_relative_now)
    val a = abs(secs)
    val unit = RELATIVE_UNITS.first { a >= it.seconds }
    return strings.plural(if (secs > 0) unit.ahead else unit.ago, (a / unit.seconds).toInt())
}

internal fun cityName(zone: ZoneId) = zone.id.substringAfterLast('/').replace('_', ' ')

private fun offsetText(zone: ZoneId, at: Instant) = "UTC" + zone.rules.getOffset(at).id.let { if (it == "Z") "+00:00" else it }

/**
 * Labeled results for one instant, without the relative time, which changes every second. The offset comes from the
 * zone rules at that instant, so DST is right.
 */
internal fun timestampRows(t: Instant, zone: ZoneId, strings: Strings, allEpochs: Boolean = false): List<Pair<UiText, String>> {
    val z = t.atZone(zone)
    val ms = if (t.nano == 0) "" else ".SSS"
    fun safe(f: () -> String) = runCatching(f).getOrDefault(strings.get(R.string.timestamp_out_of_range))
    return listOf(
        uiText(R.string.timestamp_row_local, cityName(zone)) to safe { z.format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss$ms xxx")) },
        UiText.Plain("UTC") to safe { t.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss$ms 'UTC'")) },
        UiText.Plain("ISO 8601") to safe { z.toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) },
        UiText.Plain("RFC 1123") to safe { z.format(DateTimeFormatter.RFC_1123_DATE_TIME) },
        Epoch.UNIX_S.label to t.epochSecond.toString(),
        Epoch.UNIX_MS.label to safe { t.toEpochMilli().toString() },
        uiText(R.string.timestamp_row_day_and_week) to safe {
            val day = strings.get(WEEKDAY_NAMES[z.dayOfWeek.value - 1])
            String.format(Locale.ROOT, "%s, %d-W%02d", day, z.get(IsoFields.WEEK_BASED_YEAR), z.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        }
    ) + if (!allEpochs) emptyList() else Epoch.entries.filter { it != Epoch.UNIX_S && it != Epoch.UNIX_MS }.map { it.label to safe { toEpoch(it, t, zone) } }
}

/** Reads one line in the chosen epoch, or by auto-detection when [epoch] is null. */
internal fun parseAs(text: String, epoch: Epoch?, zone: ZoneId): ParsedTime? =
    if (epoch == null) parseTimestamp(text, zone) else fromEpoch(epoch, text, zone)?.let { ParsedTime(epoch.label, it) }

/** The first two lines of Convert as Calculate's dates. A chosen [epoch] is resolved, because Calculate always auto-detects. */
internal fun calculateDates(lines: List<String>, epoch: Epoch?, zone: ZoneId): Pair<String, String> {
    fun date(i: Int) = lines.getOrNull(i)?.let { line -> if (epoch == null) line else parseAs(line, epoch, zone)?.instant?.toString() ?: line }.orEmpty()
    return date(0) to date(1)
}

/**
 * A Calculate date and the text last handed over from Convert, updated with [next]. A date the user typed over the
 * [handed] one stays.
 */
internal fun handOver(current: String, handed: String, next: String): Pair<String, String> =
    if (current.isBlank() || current == handed) next to next else current to handed

/** Convert's input after "Now": a list grows by one line, a single value is replaced. */
internal fun withNow(input: String, now: String): String =
    if (input.lines().count { it.isNotBlank() } > 1) input.trimEnd() + "\n" + now else now

/** Label, its number and the ISO 8601 duration. */
private val QUICK_DURATIONS = listOf(
    Triple(R.string.timestamp_quick_plus_hours, 1, "PT1H"), Triple(R.string.timestamp_quick_plus_days, 1, "P1D"), Triple(R.string.timestamp_quick_plus_days, 7, "P7D"),
    Triple(R.string.timestamp_quick_plus_days, 30, "P30D"), Triple(R.string.timestamp_quick_minus_days, 1, "-P1D")
)

class TimestampTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "timestamp",
        title = R.string.timestamp_title,
        description = R.string.timestamp_description,
        icon = Icons.Default.Schedule,
        category = ToolCategory.CONVERTERS,
        keywords = R.string.timestamp_keywords
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var mode by rememberSaveable { mutableStateOf(0) }
        var input by rememberText(remember { (System.currentTimeMillis() / 1000).toString() })
        var epoch by rememberSaveable { mutableStateOf<Epoch?>(null) }
        var dateA by rememberText()
        var dateB by rememberText()
        var handedA by rememberText()
        var handedB by rememberText()
        var subtract by rememberSaveable { mutableStateOf(true) }
        var durationText by rememberText("P1D")
        var zoneId by rememberSaveable { mutableStateOf(ZoneId.systemDefault().id) }
        var picking by rememberSaveable { mutableStateOf(false) }
        val zone = remember(zoneId) { runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault()) }
        // Read only where the relative time is shown, so the other rows are not rebuilt every second.
        val now = produceState(Instant.now()) { while (true) { delay(1000); value = Instant.now() } }
        val lines = remember(input) { input.lines().map { it.trim() }.filter { it.isNotEmpty() } }
        val parsed = remember(lines, zone, epoch) { lines.take(MAX_BLOCKS).map { it to parseAs(it, epoch, zone) } }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(0, 1), mode, { picked ->
                if (picked == 1 && mode == 0 && lines.isNotEmpty()) {
                    val (a, b) = calculateDates(lines, epoch, zone)
                    handOver(dateA, handedA, a).let { (date, handed) -> dateA = date; handedA = handed }
                    handOver(dateB, handedB, b).let { (date, handed) -> dateB = date; handedB = handed }
                }
                mode = picked
            }) { stringResource(if (it == 0) R.string.timestamp_mode_convert else R.string.timestamp_mode_calculate) }
            Spacer(Modifier.height(16.dp))
            if (mode == 0) {
                MonoTextField(input, { input = it }, stringResource(R.string.timestamp_input), minLines = 2, maxLines = 6)
                Spacer(Modifier.height(8.dp))
                SelectField(stringResource(R.string.timestamp_read_as), epoch, listOf<Epoch?>(null) + Epoch.entries, { epoch = it }, Modifier.fillMaxWidth()) { it?.label?.asString() ?: stringResource(R.string.timestamp_auto_detect) }
            } else {
                MonoInputField(dateA, { dateA = it }, stringResource(R.string.timestamp_date_a), isError = false)
                Spacer(Modifier.height(8.dp))
                SegmentedRow(listOf(true, false), subtract, { subtract = it }) { if (it) "A - B" else stringResource(R.string.timestamp_a_plus_duration) }
                Spacer(Modifier.height(8.dp))
                if (subtract) {
                    MonoInputField(dateB, { dateB = it }, stringResource(R.string.timestamp_date_b), isError = false)
                } else {
                    MonoInputField(durationText, { durationText = it }, stringResource(R.string.timestamp_duration_input), isError = false)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QUICK_DURATIONS.forEach { (label, n, iso) ->
                            FilterChip(selected = durationText == iso, onClick = { durationText = iso }, label = { Text(stringResource(label, n)) })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Public, contentDescription = stringResource(R.string.timestamp_zone_title), modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    FitText(cityName(zone))
                }
                FilledTonalButton(onClick = {
                    if (mode == 0) input = withNow(input, (System.currentTimeMillis() / 1000).toString())
                    else dateA = ZonedDateTime.now(zone).truncatedTo(ChronoUnit.SECONDS).toOffsetDateTime().toString()
                }) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    FitText(stringResource(if (mode == 0) R.string.timestamp_now else R.string.timestamp_a_is_now))
                }
            }
            Spacer(Modifier.height(16.dp))

            if (mode == 1) {
                CalculateResult(dateA, dateB, subtract, durationText, zone, now)
            } else {
                if (lines.isEmpty()) OutputPanel("", label = stringResource(R.string.timestamp_result), isCopyable = false)
                parsed.forEachIndexed { i, (line, p) ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    when {
                        p == null -> ErrorSlab(previewOf(line, MAX_HEADER_CHARS), epoch?.let {
                            stringResource(if (it == Epoch.DOS) R.string.timestamp_error_epoch_or_hex else R.string.timestamp_error_epoch, it.label.asString())
                        } ?: stringResource(R.string.timestamp_error_unreadable))
                        lines.size == 1 -> TimeSlab(stringResource(R.string.timestamp_read_as_kind, p.kind.asString()), p.instant, zone, now, allEpochs = true)
                        else -> TimeSlab("$line · ${p.kind.asString()}", p.instant, zone, now)
                    }
                }
                if (lines.size > MAX_BLOCKS) {
                    Text(
                        pluralStringResource(R.plurals.timestamp_first_values, lines.size, MAX_BLOCKS, lines.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (picking) ZonePickerDialog(zone, onPick = { zoneId = it.id; picking = false }, onDismiss = { picking = false })
    }
}

@Composable
private fun CalculateResult(dateA: String, dateB: String, subtract: Boolean, durationText: String, zone: ZoneId, now: State<Instant>) {
    val a = remember(dateA, zone) { parseTimestamp(dateA, zone) }
    val b = remember(dateB, zone) { parseTimestamp(dateB, zone) }
    val d = remember(durationText) { parseIsoDuration(durationText) }
    val strings = rememberStrings()
    when {
        dateA.isBlank() -> OutputPanel(stringResource(if (subtract) R.string.timestamp_enter_both_dates else R.string.timestamp_enter_date_a), label = stringResource(R.string.timestamp_result), isCopyable = false)
        a == null -> ErrorSlab(stringResource(R.string.timestamp_date_a), stringResource(R.string.timestamp_error_date_a))
        subtract && dateB.isBlank() -> OutputPanel(stringResource(R.string.timestamp_enter_date_b), label = "A - B", isCopyable = false)
        subtract && b == null -> ErrorSlab(stringResource(R.string.timestamp_date_b), stringResource(R.string.timestamp_error_date_b))
        subtract -> Slab("A - B") { remember(a, b, zone, strings) { dateDiffRows(a.instant, b!!.instant, zone, strings) }.forEach { (label, value) -> ValueRow(label, value) } }
        d == null -> ErrorSlab(stringResource(R.string.timestamp_duration), stringResource(R.string.timestamp_error_duration))
        else -> {
            val result = runCatching { addIsoDuration(a.instant, zone, d) }.getOrNull()?.orNullIfExtreme()
            if (result == null) ErrorSlab(stringResource(R.string.timestamp_result), stringResource(R.string.timestamp_error_result_range))
            else TimeSlab("A + ${durationText.trim()}", result, zone, now)
        }
    }
}

/** Recessed slab with a header above its rows. */
@Composable
private fun Slab(header: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                header,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            content()
        }
    }
}

@Composable
private fun ErrorSlab(header: String, error: String) = Slab(header) {
    Text(
        error,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

/** Every form of one instant; only the relative row follows [now]. */
@Composable
private fun TimeSlab(header: String, t: Instant, zone: ZoneId, now: State<Instant>, allEpochs: Boolean = false) {
    val strings = rememberStrings()
    val rows = remember(t, zone, allEpochs, strings) { timestampRows(t, zone, strings, allEpochs) }
    Slab(header) {
        rows.forEach { (label, value) ->
            ValueRow(label.get(strings), value)
            if (label == Epoch.UNIX_MS.label) RelativeRow(t, now)
        }
    }
}

@Composable
private fun RelativeRow(t: Instant, now: State<Instant>) = ValueRow(stringResource(R.string.timestamp_row_relative), relativeTime(t, now.value, rememberStrings()))

/** Tap-to-copy row, label above value. */
@Composable
private fun ValueRow(label: String, value: String) {
    val clipboard = LocalClipboardManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(UiR.string.common_copy_named, label)) { clipboard.setText(AnnotatedString(value)) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = CodeTextStyle, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun ZonePickerDialog(current: ZoneId, onPick: (ZoneId) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val now = remember { Instant.now() }
    val matches = remember(query) { ZONES.filter { it.id.replace('_', ' ').contains(query.trim(), ignoreCase = true) } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation
        ) {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.timestamp_zone_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    query, { query = it.take(200) },
                    placeholder = { Text(stringResource(R.string.timestamp_zone_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                if (matches.isEmpty()) {
                    Text(
                        stringResource(R.string.timestamp_zone_no_match, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    )
                }
                LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 400.dp)) {
                    items(matches, key = { it.id }) { z ->
                        ListItem(
                            headlineContent = { Text(cityName(z)) },
                            supportingContent = { Text("${z.id} · ${offsetText(z, now)}") },
                            trailingContent = if (z == current) { { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.timestamp_zone_selected)) } } else null,
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onPick(z) }
                        )
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(end = 16.dp)) { Text(stringResource(UiR.string.common_cancel)) }
            }
        }
    }
}
