package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Most versions explained one by one; the best match still looks at all of them. */
private const val MAX_ROWS = 500

class SemverTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "semver",
        title = R.string.semver_title,
        description = R.string.semver_description,
        icon = Icons.Default.NewReleases,
        category = ToolCategory.TEXT,
        keywords = R.string.semver_keywords
    )

    @Composable override fun Content(modifier: Modifier) {
        var mode by rememberSaveable { mutableStateOf(0) }
        var a by rememberText("1.2.3")
        var b by rememberText("1.10.0-rc.1")
        var list by rememberText("1.10.0\n1.2.3\n1.10.0-rc.1\n2.0.0\n1.2.3-beta")
        var range by rememberText("^1.2.3")
        var cargo by rememberSaveable { mutableStateOf(false) }
        var descending by rememberSaveable { mutableStateOf(false) }
        val strings = rememberStrings()

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(0, 1, 2), mode, { mode = it }) { stringResource(listOf(R.string.semver_mode_compare, R.string.semver_mode_sort, R.string.semver_mode_range)[it]) }
            Spacer(Modifier.height(16.dp))
            when (mode) {
                0 -> {
                    MonoTextField(a, { a = it }, stringResource(R.string.semver_version_a), minLines = 1, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    MonoTextField(b, { b = it }, stringResource(R.string.semver_version_b), minLines = 1, maxLines = 1)
                    Spacer(Modifier.height(16.dp))
                    val va = parseSemver(a)
                    val vb = parseSemver(b)
                    when {
                        va == null -> SemverError(stringResource(R.string.semver_error_a))
                        vb == null -> SemverError(stringResource(R.string.semver_error_b))
                        else -> {
                            val (result, why) = explainCompare(va, vb)
                            LabeledValueSlab(listOf(stringResource(R.string.semver_result) to result, stringResource(R.string.semver_decided_by) to why.get(strings)))
                        }
                    }
                }
                1 -> {
                    MonoTextField(list, { list = it }, stringResource(R.string.semver_list), minLines = 4)
                    Spacer(Modifier.height(8.dp))
                    SegmentedRow(listOf(false, true), descending, { descending = it }) { stringResource(if (it) R.string.semver_descending else R.string.semver_ascending) }
                    Spacer(Modifier.height(16.dp))
                    val result by produceState("" to emptyList<String>(), list, descending) {
                        if (value.first.isNotEmpty()) delay(200)
                        value = withContext(Dispatchers.Default) { sortVersions(list.lines(), descending).let { (ok, bad) -> ok.joinToString("\n") to bad } }
                    }
                    val (sorted, bad) = result
                    OutputPanel(sorted, label = stringResource(R.string.semver_sorted))
                    if (bad.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        SemverError(strings.plural(R.plurals.semver_skipped, bad.size, bad.size, bad.take(3).joinToString(", ") + if (bad.size > 3) ", ..." else ""))
                    }
                }
                else -> {
                    MonoTextField(list, { list = it }, stringResource(R.string.semver_list), minLines = 3)
                    Spacer(Modifier.height(8.dp))
                    MonoTextField(range, { range = it }, stringResource(if (cargo) R.string.semver_requirement else R.string.semver_range), minLines = 1, maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    SegmentedRow(listOf(false, true), cargo, { cargo = it }) { if (it) "Cargo" else "npm" }
                    Spacer(Modifier.height(16.dp))
                    val parsedRange = remember(range, cargo) { runCatching { parseRange(range, cargo) } }
                    val sets = parsedRange.getOrNull()
                    if (sets == null) {
                        val reason = parsedRange.exceptionOrNull()?.uiText()?.asString() ?: stringResource(R.string.semver_error_range)
                        SemverError(reason + " " + stringResource(R.string.semver_range_forms))
                    } else {
                        // Kept with its range, so the reasons below never belong to another one.
                        val checked by produceState<Pair<String, RangeCheck>?>(null, list, sets, strings) {
                            if (value != null) delay(200)
                            value = withContext(Dispatchers.Default) { sets.joinToString(" || ") { it.joinToString(" ") } to checkRange(list, sets, MAX_ROWS, strings) }
                        }
                        checked?.let { (meaning, check) ->
                            LabeledValueSlab(listOf(stringResource(R.string.semver_range_means) to meaning, stringResource(R.string.semver_highest) to (check.best?.toString() ?: stringResource(R.string.semver_none))) + check.rows)
                            if (check.total > check.rows.size) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    strings.plural(R.plurals.semver_shown, check.total, check.rows.size, check.total),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SemverError(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}
