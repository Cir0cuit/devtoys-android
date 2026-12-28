package com.cir0cuit.devtoys.tools.developer

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
        title = "Semver Compare",
        description = "Compare, sort and range-check versions",
        icon = Icons.Default.NewReleases,
        category = ToolCategory.TEXT,
        keywords = listOf("semver", "version", "compare", "sort", "range", "npm", "cargo", "caret", "tilde", "dependency")
    )

    @Composable override fun Content(modifier: Modifier) {
        var mode by rememberSaveable { mutableStateOf(0) }
        var a by rememberText("1.2.3")
        var b by rememberText("1.10.0-rc.1")
        var list by rememberText("1.10.0\n1.2.3\n1.10.0-rc.1\n2.0.0\n1.2.3-beta")
        var range by rememberText("^1.2.3")
        var cargo by rememberSaveable { mutableStateOf(false) }
        var descending by rememberSaveable { mutableStateOf(false) }

        ToolScaffold(descriptor.title, modifier = modifier) {
            SegmentedRow(listOf(0, 1, 2), mode, { mode = it }) { listOf("Compare", "Sort", "Range")[it] }
            Spacer(Modifier.height(16.dp))
            when (mode) {
                0 -> {
                    MonoTextField(a, { a = it }, "Version A", minLines = 1, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    MonoTextField(b, { b = it }, "Version B", minLines = 1, maxLines = 1)
                    Spacer(Modifier.height(16.dp))
                    val va = parseSemver(a)
                    val vb = parseSemver(b)
                    when {
                        va == null -> SemverError("Version A is not SemVer. Use MAJOR.MINOR.PATCH, like 1.2.3 or 1.2.3-rc.1.")
                        vb == null -> SemverError("Version B is not SemVer. Use MAJOR.MINOR.PATCH, like 1.2.3 or 1.2.3-rc.1.")
                        else -> {
                            val (result, why) = explainCompare(va, vb)
                            LabeledValueSlab(listOf("Result" to result, "Decided by" to why))
                        }
                    }
                }
                1 -> {
                    MonoTextField(list, { list = it }, "Versions, one per line", minLines = 4)
                    Spacer(Modifier.height(8.dp))
                    SegmentedRow(listOf(false, true), descending, { descending = it }) { if (it) "Descending" else "Ascending" }
                    Spacer(Modifier.height(16.dp))
                    val result by produceState("" to emptyList<String>(), list, descending) {
                        if (value.first.isNotEmpty()) delay(200)
                        value = withContext(Dispatchers.Default) { sortVersions(list.lines(), descending).let { (ok, bad) -> ok.joinToString("\n") to bad } }
                    }
                    val (sorted, bad) = result
                    OutputPanel(sorted, label = "Sorted")
                    if (bad.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        SemverError("Skipped ${bad.size} line(s) that are not SemVer: ${bad.take(3).joinToString(", ")}${if (bad.size > 3) ", ..." else ""}")
                    }
                }
                else -> {
                    MonoTextField(list, { list = it }, "Versions, one per line", minLines = 3)
                    Spacer(Modifier.height(8.dp))
                    MonoTextField(range, { range = it }, if (cargo) "Requirement, like >=1.2, <1.5" else "Range, like ^1.2.3 || >=2.0 <3", minLines = 1, maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    SegmentedRow(listOf(false, true), cargo, { cargo = it }) { if (it) "Cargo" else "npm" }
                    Spacer(Modifier.height(16.dp))
                    val parsedRange = remember(range, cargo) { runCatching { parseRange(range, cargo) } }
                    val sets = parsedRange.getOrNull()
                    if (sets == null) {
                        SemverError("${parsedRange.exceptionOrNull()?.message ?: "Can't read this range."} Use forms like ^1.2.3, ~1.2, 1.x or >=1.0 <2.0.")
                    } else {
                        // Kept with its range, so the reasons below never belong to another one.
                        val checked by produceState<Pair<String, RangeCheck>?>(null, list, sets) {
                            if (value != null) delay(200)
                            value = withContext(Dispatchers.Default) { sets.joinToString(" || ") { it.joinToString(" ") } to checkRange(list, sets, MAX_ROWS) }
                        }
                        checked?.let { (meaning, check) ->
                            LabeledValueSlab(listOf("Range means" to meaning, "Highest match" to (check.best?.toString() ?: "None")) + check.rows)
                            if (check.total > check.rows.size) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Showing the first ${check.rows.size} of ${check.total} versions. The highest match is from all of them.",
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
