package com.cir0cuit.devtoys.tools.developer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class CronOutputFormat(val label: UiText, val formatter: DateTimeFormatter) {
    STANDARD(uiText(R.string.cron_format_standard), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z")),
    ISO_8601(UiText.Plain("ISO 8601"), DateTimeFormatter.ISO_OFFSET_DATE_TIME),
    RFC_1123(UiText.Plain("RFC 1123"), DateTimeFormatter.RFC_1123_DATE_TIME)
}

private val NEXT_RUN_COUNTS = listOf(1, 5, 10, 25, 50, 100)

/** [presets] are names (string resources) with their values. */
private class CronPart(@StringRes val label: Int, val value: String, val onChange: (String) -> Unit, val presets: List<Pair<Int, String>>)

class CronTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "cron",
        title = R.string.cron_title,
        description = R.string.cron_description,
        icon = Icons.Default.Event,
        category = ToolCategory.CONVERTERS,
        keywords = R.string.cron_keywords
    )

    @Composable override fun Content(modifier: Modifier) {
        var tabIndex by rememberSaveable { mutableStateOf(0) }
        var input by rememberText(CronDialect.UNIX.sample)
        var dialect by rememberSaveable { mutableStateOf(CronDialect.UNIX) }
        var outputFormat by rememberSaveable { mutableStateOf(CronOutputFormat.STANDARD) }
        var nextExecutionsCount by rememberSaveable { mutableStateOf(5) }
        var zoneId by rememberSaveable { mutableStateOf(ZoneId.systemDefault().id) }
        var picking by rememberSaveable { mutableStateOf(false) }
        val zone = remember(zoneId) { runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault()) }

        var bSec by rememberText("0")
        var bMin by rememberText("*")
        var bHour by rememberText("*")
        var bDay by rememberText("*")
        var bMonth by rememberText("*")
        var bDayWeek by rememberText("*")

        // True once a Builder field was changed; only then does the Parser take the expression over.
        var built by rememberSaveable { mutableStateOf(false) }

        val activeCron = if (tabIndex == 0) input.trim() else buildCron(dialect, bSec, bMin, bHour, bDay, bMonth, bDayWeek)
        val strings = rememberStrings()
        val seconds = dialect.hasSeconds
        val unit = if (seconds) ChronoUnit.SECONDS else ChronoUnit.MINUTES

        var now by remember { mutableStateOf(ZonedDateTime.now(zone).truncatedTo(unit)) }
        LaunchedEffect(seconds, zone) {
            while (true) {
                val current = ZonedDateTime.now(zone)
                now = current.truncatedTo(unit)
                val elapsedMs = current.nano / 1_000_000L + if (seconds) 0L else current.second * 1000L
                val periodMs = if (seconds) 1000L else 60_000L
                delay((periodMs - elapsedMs).coerceAtLeast(1L))
            }
        }

        val parsed = remember(activeCron, dialect) { runCatching { parseCron(dialect, activeCron) }.getOrNull() }
        val rangeError = remember(parsed, activeCron, dialect) { if (parsed == null) cronRangeError(dialect, activeCron) else null }
        val meaning = remember(parsed, strings) { parsed?.let { describeCron(it, strings) }.orEmpty() }
        // Null until the first result. Computed again only when the first upcoming run has started.
        val runs by produceState<CronRuns?>(null, parsed, nextExecutionsCount, zone) {
            val cron = parsed ?: return@produceState
            if (value != null) delay(150)
            while (true) {
                val result = withContext(Dispatchers.Default) {
                    runCatching { cronRuns(cron, ZonedDateTime.now(zone), unit, nextExecutionsCount) }.getOrElse { CronRuns(emptyList(), emptyList()) }
                }
                value = result
                val first = result.next.firstOrNull() ?: break
                snapshotFlow { now }.first { !it.isBefore(first) }
            }
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(0, 1), tabIndex, { picked ->
                if (picked == 1 && tabIndex == 0) {
                    builderFields(dialect, input)?.let { f -> bSec = f[0]; bMin = f[1]; bHour = f[2]; bDay = f[3]; bMonth = f[4]; bDayWeek = f[5] }
                } else if (picked == 0 && tabIndex == 1 && built) input = activeCron
                built = false
                tabIndex = picked
            }) { stringResource(if (it == 0) R.string.cron_tab_parser else R.string.cron_tab_builder) }
            Spacer(Modifier.height(16.dp))

            if (tabIndex == 0) {
                MonoInputField(input, { input = it }, stringResource(R.string.cron_input), isError = activeCron.isNotEmpty() && parsed == null && !activeCron.equals("@reboot", ignoreCase = true))
            } else {
                val parts = listOfNotNull(
                    CronPart(R.string.cron_field_second, bSec, { bSec = it }, listOf(R.string.cron_every_second to "*", R.string.cron_at_second_0 to "0", R.string.cron_every_5_seconds to "*/5", R.string.cron_every_15_seconds to "*/15", R.string.cron_every_30_seconds to "*/30"))
                        .takeIf { seconds },
                    CronPart(R.string.cron_field_minute, bMin, { bMin = it }, listOf(R.string.cron_every_minute to "*", R.string.cron_at_minute_0 to "0", R.string.cron_every_5_minutes to "*/5", R.string.cron_every_15_minutes to "*/15", R.string.cron_every_30_minutes to "*/30", R.string.cron_minute_15 to "15", R.string.cron_minute_30 to "30", R.string.cron_minute_45 to "45")),
                    CronPart(R.string.cron_field_hour, bHour, { bHour = it }, listOf(R.string.cron_every_hour to "*", R.string.cron_midnight to "0", R.string.cron_noon to "12", R.string.cron_every_2_hours to "*/2", R.string.cron_every_6_hours to "*/6", R.string.cron_every_12_hours to "*/12", R.string.cron_working_hours to "9-17")),
                    CronPart(R.string.cron_field_day_of_month, bDay, { bDay = it }, listOf(R.string.cron_every_day to "*", R.string.cron_1st_of_month to "1", R.string.cron_15th_of_month to "15", R.string.cron_every_2_days to "*/2")),
                    CronPart(R.string.cron_field_month, bMonth, { bMonth = it }, listOf(R.string.cron_every_month to "*", R.string.cron_month_january to "1", R.string.cron_month_june to "6", R.string.cron_month_december to "12", R.string.cron_every_3_months to "*/3", R.string.cron_every_6_months to "*/6")),
                    // Names, not numbers: Quartz counts weekdays from 1 = Sunday, Unix from 0.
                    CronPart(R.string.cron_field_day_of_week, bDayWeek, { bDayWeek = it }, listOf(R.string.cron_every_day to "*", R.string.cron_weekday_monday to "MON", R.string.cron_weekday_friday to "FRI", R.string.cron_monday_to_friday to "MON-FRI", R.string.cron_weekend to "SAT,SUN"))
                )
                // Two fields side by side cut their labels and values at large font sizes.
                val columns = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
                parts.chunked(columns).forEachIndexed { i, pair ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { CronPartField(it, rangeError?.field == it.label, Modifier.weight(1f)) { built = true } }
                        if (pair.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // Full width: "AWS EventBridge" does not fit a half-width field.
            SelectField(stringResource(R.string.cron_dialect), dialect, CronDialect.entries, {
                // The untouched sample would be an error in most other dialects.
                if (input.trim() == dialect.sample) input = it.sample
                bDayWeek = weekdayFor(dialect, it, bDayWeek)
                dialect = it
            }, Modifier.fillMaxWidth()) { it.label }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Public, contentDescription = stringResource(R.string.timestamp_zone_title), modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                FitText(cityName(zone))
            }
            Spacer(Modifier.height(8.dp))
            SegmentedRow(CronOutputFormat.entries, outputFormat, { outputFormat = it }) { it.label.asString() }
            Spacer(Modifier.height(16.dp))

            if (tabIndex == 1) {
                OutputPanel(activeCron, label = stringResource(R.string.cron_expression))
                Spacer(Modifier.height(8.dp))
            }
            when {
                activeCron.isEmpty() -> OutputPanel("", label = stringResource(R.string.cron_meaning), isCopyable = false)
                activeCron.equals("@reboot", ignoreCase = true) -> OutputPanel(stringResource(R.string.cron_reboot), label = stringResource(R.string.cron_meaning))
                parsed == null -> Text(
                    rangeError?.text?.asString() ?: stringResource(dialect.invalid, dialect.sample),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                else -> {
                    OutputPanel(listOfNotNull(meaning, dayRule(dialect, activeCron)?.asString()).joinToString("\n"), label = stringResource(R.string.cron_meaning))
                    Spacer(Modifier.height(8.dp))
                    CopyAsButton(dialect, activeCron, zone)
                    Spacer(Modifier.height(8.dp))
                    val nextRuns = runs?.next?.firstOrNull()?.let { stringResource(R.string.cron_next_runs_first, relativeTime(it.toInstant(), now.toInstant(), strings)) }
                        ?: stringResource(R.string.cron_next_runs)
                    RunsPanel(nextRuns, stringResource(R.string.cron_copy_next_runs), runs?.next, outputFormat, stringResource(R.string.cron_no_next_runs), nextExecutionsCount) { nextExecutionsCount = it }
                    Spacer(Modifier.height(8.dp))
                    RunsPanel(stringResource(R.string.cron_previous_runs), stringResource(R.string.cron_copy_previous_runs), runs?.previous, outputFormat, stringResource(R.string.cron_no_previous_runs), nextExecutionsCount, null)
                }
            }
        }

        if (picking) ZonePickerDialog(zone, onPick = { zoneId = it.id; picking = false }, onDismiss = { picking = false })
    }
}

/** "Copy as" menu; targets the schedule can't be converted to stay disabled with the reason. */
@Composable
private fun CopyAsButton(dialect: CronDialect, expr: String, zone: ZoneId) {
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.cron_copy_as))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            CronTarget.entries.forEach { target ->
                val snippet = remember(target, dialect, expr, zone) { runCatching { cronSnippet(target, dialect, expr, zone) } }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(target.label.asString())
                            snippet.exceptionOrNull()?.let {
                                Text(it.uiText()?.asString() ?: stringResource(R.string.cron_not_convertible), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    enabled = snippet.isSuccess,
                    onClick = { clipboard.setText(AnnotatedString(snippet.getOrThrow())); menu = false }
                )
            }
        }
    }
}

/** Compact preset-or-type field for one cron part. */
@Composable
private fun CronPartField(part: CronPart, isError: Boolean, modifier: Modifier, onEdit: () -> Unit) {
    fun set(value: String) {
        part.onChange(value)
        onEdit()
    }
    var menu by remember { mutableStateOf(false) }
    var fieldWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    Box(modifier.onSizeChanged { fieldWidth = it.width }) {
        OutlinedTextField(
            value = part.value,
            onValueChange = ::set,
            label = { Text(stringResource(part.label), maxLines = 1) },
            singleLine = true,
            isError = isError,
            textStyle = CodeTextStyle,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrect = false),
            trailingIcon = {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.ArrowDropDown, contentDescription = stringResource(R.string.cron_presets, stringResource(part.label))) }
            },
            modifier = Modifier.fillMaxWidth()
        )
        // Same rules as SelectField: as wide as the field, capped height (the menu scrolls), current value in primary.
        DropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            modifier = Modifier.width(with(density) { fieldWidth.toDp() }).heightIn(max = 280.dp)
        ) {
            part.presets.forEach { (name, code) ->
                val current = code == part.value.trim()
                DropdownMenuItem(
                    text = { Text(stringResource(name), color = if (current) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                    trailingIcon = { Text(code, style = CodeTextStyle, color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = { set(code); menu = false }
                )
            }
        }
    }
}

/** Slab of up to [count] [runs], null while they are calculated; the count picker sits in the header when [onCount] is set. */
@Composable
private fun RunsPanel(title: String, copyLabel: String, runs: List<ZonedDateTime>?, format: CronOutputFormat, empty: String, count: Int, onCount: ((Int) -> Unit)?) {
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    // The formatter keeps the locale it was created with; the zone abbreviation follows the app's language.
    val locale = LocalConfiguration.current.locales[0]
    val text = remember(runs, format, locale) {
        val formatter = format.formatter.withLocale(locale)
        runs.orEmpty().joinToString("\n") { it.format(formatter) }
    }
    Surface(Modifier.fillMaxWidth(), color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (onCount != null) Box {
                    TextButton(onClick = { menu = true }) {
                        Text(stringResource(R.string.cron_show_count, count))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        NEXT_RUN_COUNTS.forEach { n ->
                            DropdownMenuItem(
                                text = { Text("$n", color = if (n == count) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                                onClick = { onCount(n); menu = false }
                            )
                        }
                    }
                }
                IconButton(onClick = { clipboard.setText(AnnotatedString(text)) }, enabled = text.isNotEmpty()) {
                    Icon(Icons.Default.ContentCopy, contentDescription = copyLabel, modifier = Modifier.size(20.dp))
                }
            }
            SelectionContainer {
                Text(
                    if (runs == null) stringResource(R.string.cron_calculating) else text.ifEmpty { empty },
                    style = CodeTextStyle,
                    // As tall as the result, so the scroll position survives a rotation.
                    minLines = if (runs == null) count else 1,
                    color = if (text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
            }
        }
    }
}
