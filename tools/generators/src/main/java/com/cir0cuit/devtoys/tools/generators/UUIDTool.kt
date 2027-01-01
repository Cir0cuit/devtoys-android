package com.cir0cuit.devtoys.tools.generators

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.SelectField
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.rememberText
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import java.security.SecureRandom
import java.util.UUID

private val UUID_COUNTS = listOf(1, 5, 25, 100)
private const val CUSTOM_NAMESPACE = "Custom"

/** Batch of [count] UUIDs; time-based ones are sorted so the batch is monotonic. */
internal fun generateUuids(version: UuidVersion, count: Int, namespace: UUID?, name: String, nowMs: Long, rng: java.util.Random): List<UUID> =
    when (version) {
        UuidVersion.V4 -> List(count) { UUID.randomUUID() }
        // ponytail: sorting the batch gives in-batch monotonicity; no cross-batch counter.
        UuidVersion.V7 -> List(count) { uuidV7(nowMs, rng) }.sortedBy { it.toString() }
        UuidVersion.V1 -> List(count) { uuidV1(nowMs, rng) }
        UuidVersion.V5, UuidVersion.V3 -> listOfNotNull(namespace?.let { uuidNameBased(it, name, version == UuidVersion.V5) })
        UuidVersion.NIL -> listOf(UUID_NIL)
        UuidVersion.MAX -> listOf(UUID_MAX)
    }

internal fun uuidListAsJson(items: List<String>) = items.joinToString(",\n  ", "[\n  ", "\n]") { "\"$it\"" }

class UUIDTool : Tool {
    override val descriptor: ToolDescriptor = ToolDescriptor(
        id = "uuid",
        title = R.string.uuid_title,
        description = R.string.uuid_description,
        icon = Icons.Default.Fingerprint,
        category = ToolCategory.GENERATORS,
        keywords = R.string.uuid_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        var tab by rememberSaveable { mutableStateOf(0) }
        val panes = rememberSaveableStateHolder()
        ToolScaffold(title = stringResource(descriptor.title), modifier = modifier) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { FitText(stringResource(R.string.generators_generate)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { FitText(stringResource(UiR.string.common_decode)) })
            }
            Spacer(Modifier.height(16.dp))
            panes.SaveableStateProvider(tab) {
                if (tab == 0) GeneratePane() else InspectPane("UUID")
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun GeneratePane() {
        var version by rememberSaveable { mutableStateOf(UuidVersion.V4) }
        var count by rememberSaveable { mutableStateOf(1) }
        var namespaceKey by rememberSaveable { mutableStateOf("DNS") }
        var customNamespace by rememberText()
        var name by rememberText()
        var format by rememberSaveable { mutableStateOf(UuidFormat.STANDARD) }
        var isUppercase by rememberSaveable { mutableStateOf(false) }
        var hyphens by rememberSaveable { mutableStateOf(true) }
        var asJson by rememberSaveable { mutableStateOf(false) }
        var nonce by rememberSaveable { mutableStateOf(0) }

        val nameBased = version == UuidVersion.V3 || version == UuidVersion.V5
        val namespace = if (namespaceKey == CUSTOM_NAMESPACE) parseUuid(customNamespace) else parseUuid(UUID_NAMESPACES.getValue(namespaceKey))
        val raw: List<String> = rememberSaveable(version, count, namespace, name, nonce) {
            ArrayList(generateUuids(version, count, namespace, name, System.currentTimeMillis(), SecureRandom()).map { it.toString() })
        }
        val formatted = raw.map { formatUuid(UUID.fromString(it), format, isUppercase, hyphens) }
        val output = if (asJson) uuidListAsJson(formatted) else formatted.joinToString("\n")

        SelectField(stringResource(R.string.uuid_version), version, UuidVersion.entries.toList(), { version = it }, optionLabel = { stringResource(it.label) })
        if (nameBased) {
            Spacer(Modifier.height(8.dp))
            SelectField(stringResource(R.string.uuid_namespace), namespaceKey, UUID_NAMESPACES.keys.toList() + CUSTOM_NAMESPACE, { namespaceKey = it }, optionLabel = {
                if (it == CUSTOM_NAMESPACE) stringResource(R.string.uuid_namespace_custom) else it
            })
            if (namespaceKey == CUSTOM_NAMESPACE) {
                Spacer(Modifier.height(8.dp))
                SingleLineField(customNamespace, { customNamespace = it }, stringResource(R.string.uuid_namespace_uuid), isError = customNamespace.isNotEmpty() && namespace == null)
            }
            Spacer(Modifier.height(8.dp))
            SingleLineField(name, { name = it }, stringResource(R.string.uuid_name))
        } else if (version != UuidVersion.NIL && version != UuidVersion.MAX) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.generators_how_many), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            SegmentedRow(UUID_COUNTS, count, { count = it })
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.uuid_format), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        SegmentedRow(UuidFormat.entries, format, { format = it }) { it.label.asString() }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (format != UuidFormat.BASE64) {
                FilterChip(selected = isUppercase, onClick = { isUppercase = !isUppercase }, label = { Text(stringResource(R.string.uuid_uppercase)) })
                FilterChip(selected = hyphens, onClick = { hyphens = !hyphens }, label = { Text(stringResource(R.string.uuid_hyphens)) })
            }
            FilterChip(selected = asJson, onClick = { asJson = !asJson }, label = { Text(stringResource(R.string.uuid_json_array)) })
        }
        Spacer(Modifier.height(16.dp))
        RegenerateButton(stringResource(R.string.generators_generate), enabled = !nameBased) { nonce++ }
        Spacer(Modifier.height(16.dp))
        if (nameBased && namespace == null) {
            if (customNamespace.isEmpty()) {
                Text(stringResource(R.string.uuid_namespace_missing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(R.string.uuid_error_namespace), color = MaterialTheme.colorScheme.error)
            }
        } else {
            // Unwrapped: a quoted JSON item is wider than a phone panel and would break across lines.
            UnwrappedOutputPanel(content = output, label = if (raw.size == 1) "UUID" else pluralStringResource(R.plurals.uuid_count, raw.size, raw.size))
        }
    }
}

/** Paste-an-ID pane shared by the UUID and ID tools; decoding is cheap, so it runs inline. */
@Composable
internal fun InspectPane(label: String) {
    var input by rememberText()
    val strings = rememberStrings()
    val result = if (input.isNotBlank()) runCatching { inspectId(input, strings) } else null
    SingleLineField(input, { input = it }, label, isError = result?.isFailure == true)
    Spacer(Modifier.height(16.dp))
    if (result == null) {
        Text(stringResource(R.string.idinspect_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        result.onSuccess { LabeledValueSlab(it) }
        result.onFailure { Text(it.uiText()?.asString() ?: stringResource(R.string.idinspect_error_unknown), color = MaterialTheme.colorScheme.error) }
    }
}
