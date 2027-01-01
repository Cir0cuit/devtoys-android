package com.cir0cuit.devtoys.tools.data
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.tools.base.*
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.composer.Composer
import org.yaml.snakeyaml.constructor.AbstractConstruct
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.nodes.MappingNode
import org.yaml.snakeyaml.nodes.Node
import org.yaml.snakeyaml.nodes.ScalarNode
import org.yaml.snakeyaml.nodes.SequenceNode
import org.yaml.snakeyaml.nodes.Tag
import org.yaml.snakeyaml.parser.ParserImpl
import org.yaml.snakeyaml.reader.StreamReader
import org.yaml.snakeyaml.representer.Representer
import org.yaml.snakeyaml.resolver.Resolver
import com.google.gson.JsonElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.util.regex.Pattern

private val YAML_TYPES = arrayOf("application/yaml", "application/x-yaml", "text/*", "application/octet-stream")

// YAML 1.2 core schema (https://yaml.org/spec/1.2.2/#1032-tag-resolution).
private val CORE_BOOL = Pattern.compile("true|True|TRUE|false|False|FALSE")
private val CORE_INT = Pattern.compile("[-+]?[0-9]+|0o[0-7]+|0x[0-9a-fA-F]+")
private val CORE_FLOAT = Pattern.compile("[-+]?(?:\\.[0-9]+|[0-9]+(?:\\.[0-9]*)?)(?:[eE][-+]?[0-9]+)?|[-+]?\\.(?:inf|Inf|INF)|\\.(?:nan|NaN|NAN)")
private val CORE_NULL = Pattern.compile("~|null|Null|NULL|")

/** INT before FLOAT: "12" matches both. */
private fun Resolver.addCoreSchemaResolvers() {
    addImplicitResolver(Tag.BOOL, CORE_BOOL, "tTfF")
    addImplicitResolver(Tag.INT, CORE_INT, "-+0123456789")
    addImplicitResolver(Tag.FLOAT, CORE_FLOAT, "-+0123456789.")
    addImplicitResolver(Tag.NULL, CORE_NULL, "~nN\u0000")
}

/**
 * Plain scalars typed by the YAML 1.2 core schema instead of SnakeYAML's YAML 1.1 rules: yes/no/on/off,
 * dates and 1:30 stay strings, 012 is decimal 12. "<<" merge keys still work.
 */
private class CoreSchemaResolver : Resolver() {
    override fun addImplicitResolvers() {
        addCoreSchemaResolvers()
        addImplicitResolver(Tag.MERGE, Resolver.MERGE, "<", 10)
    }
}

/** YAML 1.1 plus 1.2 core rules, so the dumper quotes every string that either version would read as another type. */
private class QuotingResolver : Resolver() {
    override fun addImplicitResolvers() {
        super.addImplicitResolvers()
        addCoreSchemaResolvers()
    }
}

/** SnakeYAML's int constructor reads 012 as octal and rejects 0o17. */
internal fun parseCoreInt(s: String): Number {
    val n = try {
        when {
            s.startsWith("0o") -> BigInteger(s.substring(2), 8)
            s.startsWith("0x") -> BigInteger(s.substring(2), 16)
            else -> BigInteger(s)
        }
    } catch (e: NumberFormatException) {
        throw UiException(R.string.yaml_json_error_not_integer, s)
    }
    return if (n.bitLength() < 64) n.toLong() else n
}

/** Decimals stay exact; only .inf, .nan and -0.0 need a Double. */
internal fun parseCoreFloat(s: String): Number = when (s.lowercase().removePrefix("+")) {
    ".inf" -> Double.POSITIVE_INFINITY
    "-.inf" -> Double.NEGATIVE_INFINITY
    ".nan" -> Double.NaN
    else -> try {
        BigDecimal(s).let { if (it.signum() == 0 && s.startsWith("-")) -0.0 else it }
    } catch (e: NumberFormatException) {
        throw UiException(R.string.yaml_json_error_not_number, s)
    }
}

/** Reads local tags such as !Ref, which have no meaning of their own, as {"!Ref": value} and reports the first one to [onLocalTag]. */
private class CoreSchemaConstructor(options: LoaderOptions, onLocalTag: (String) -> Unit) : SafeConstructor(options) {
    init {
        yamlConstructors[Tag.INT] = object : AbstractConstruct() {
            override fun construct(node: Node): Any = parseCoreInt((node as ScalarNode).value)
        }
        yamlConstructors[Tag.FLOAT] = object : AbstractConstruct() {
            override fun construct(node: Node): Any = parseCoreFloat((node as ScalarNode).value)
        }
        yamlMultiConstructors["!"] = object : AbstractConstruct() {
            override fun construct(node: Node): Any {
                onLocalTag(node.tag.value)
                return mapOf(node.tag.value to when (node) {
                    is MappingNode -> constructMapping(node)
                    is SequenceNode -> constructSequence(node)
                    else -> constructScalar(node as ScalarNode)
                })
            }
        }
    }
}

/** Numbers used as keys keep their source text, so 3.10 and 3.1 stay different keys. An anchored node is shared with its aliases, so the key gets a copy. */
private class SourceKeyComposer(input: String, options: LoaderOptions) :
    Composer(ParserImpl(StreamReader(input), options), CoreSchemaResolver(), options) {
    override fun composeKeyNode(node: MappingNode): Node =
        super.composeKeyNode(node).let {
            if (it is ScalarNode && (it.tag == Tag.INT || it.tag == Tag.FLOAT)) ScalarNode(Tag.STR, it.value, it.startMark, it.endMark, it.scalarStyle) else it
        }
}

/** The documents in [input]. The limits only have to stop runaway input; [yamlToJsonElement] bounds what aliases can expand to. */
private fun loadYaml(input: String, onLocalTag: (String) -> Unit): List<Any?> {
    val options = LoaderOptions().apply {
        maxAliasesForCollections = 1000
        nestingDepthLimit = 200
    }
    val constructor = CoreSchemaConstructor(options, onLocalTag)
    constructor.isAllowDuplicateKeys = false // Yaml normally copies this from the options.
    constructor.setComposer(SourceKeyComposer(input, options))
    return buildList { while (constructor.checkData()) add(constructor.data) }
}

/** All "---" documents; several become a JSON array. */
internal fun yamlToJson(input: String, indent: JsonIndent, sort: Boolean, onLocalTag: (String) -> Unit = {}): String {
    val text = input.removePrefix("\uFEFF")
    if (text.isBlank()) return ""
    val docs = loadYaml(text, onLocalTag)
    val tree = when (docs.size) {
        0 -> throw UiException(R.string.yaml_json_error_no_content)
        1 -> yamlToJsonElement(docs[0])
        else -> yamlToJsonElement(docs)
    }
    return formatJson(tree, indent, sort)
}

/** With [split], a top-level array becomes one YAML document per item. */
internal fun jsonToYaml(input: String, indent: Int, sort: Boolean, split: Boolean): String {
    val tree = parseJson(input).let { if (sort) sortKeys(it) else it }
    val options = DumperOptions().apply {
        defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
        this.indent = indent
        isPrettyFlow = true
        splitLines = false
    }
    val yaml = Yaml(SafeConstructor(LoaderOptions()), Representer(options), options, QuotingResolver())
    return if (split && tree.isJsonArray && !tree.asJsonArray.isEmpty) yaml.dumpAll(tree.asJsonArray.map { jsonToPlain(it) }.iterator())
    else yaml.dump(jsonToPlain(tree))
}

internal fun convertYamlToJson(input: String, indent: JsonIndent, sort: Boolean): Converted =
    converting({ uiText(R.string.data_error_parse, describeYamlError(it)) }) {
        var tag: String? = null
        val json = yamlToJson(input, indent, sort) { if (tag == null) tag = it }
        Converted(json, notice = tag?.let { uiText(R.string.yaml_json_notice_custom_tags, "$it x", "{\"$it\": \"x\"}") })
    }

internal fun convertJsonToYaml(input: String, indent: Int, sort: Boolean, split: Boolean): Converted =
    if (input.isBlank()) Converted("")
    else converting({ uiText(R.string.data_error_parse, describeJsonError(it, input)) }) {
        Converted(jsonToYaml(input, indent, sort, split), notice = jsonNotice(input))
    }

class YamlJsonTool : Tool {
    override val descriptor = ToolDescriptor("yaml-json", R.string.yaml_json_title, R.string.yaml_json_description, Icons.Default.SyncAlt, ToolCategory.CONVERTERS, R.string.yaml_json_keywords, accepts = setOf(ShareKind.TEXT), fileTypes = setOf("yaml", "yml"))

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        val io = rememberTwoWayInput("name: devtoys\ntags:\n  - yaml\n  - json\nstars: 42\n")
        OnSharedText { io.open(it, reversed = false) }
        val toYaml = io.reversed
        val input = io.current
        var jsonIndent by rememberSaveable { mutableStateOf(JsonIndent.TWO) }
        var yamlIndent by rememberSaveable { mutableStateOf(2) }
        var sort by rememberSaveable { mutableStateOf(false) }
        var split by rememberSaveable { mutableStateOf(false) }
        fun convert(text: String, toYaml: Boolean) =
            if (toYaml) convertJsonToYaml(text, yamlIndent, sort, split) else convertYamlToJson(text, jsonIndent, sort)
        var conversion by remember { mutableStateOf(Conversion("", false, Converted(""))) }
        val debounce = rememberDebounce()
        LaunchedEffect(toYaml, input, jsonIndent, yamlIndent, sort, split) {
            if (input.isNotBlank()) debounce.await(300)
            conversion = Conversion(input, toYaml, withContext(Dispatchers.Default) { convert(input, toYaml) })
        }
        // A result is never shown under the other direction while the next one is pending.
        val result = conversion.takeIf { it.reversed == toYaml }?.result ?: Converted("")
        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            SegmentedRow(listOf(false, true), toYaml, { io.select(it, conversion, ::convert) }) { stringResource(if (it) R.string.yaml_json_to_yaml else R.string.yaml_json_to_json) }
            Spacer(modifier = Modifier.height(16.dp))
            if (toYaml) FileInput(input, io::type, stringResource(R.string.data_json_input), isError = result.error != null)
            else FileInput(input, io::type, stringResource(R.string.yaml_json_yaml_input), mimeTypes = YAML_TYPES, isError = result.error != null)
            Text(stringResource(R.string.json_indentation), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            if (toYaml) SegmentedRow(listOf(2, 4), yamlIndent, { yamlIndent = it }) { pluralStringResource(R.plurals.data_indent_spaces, it, it) }
            else SegmentedRow(JsonIndent.entries, jsonIndent, { jsonIndent = it }) { it.label }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = sort, onClick = { sort = !sort }, label = { Text(stringResource(R.string.json_sort_keys)) })
                if (toYaml) FilterChip(selected = split, onClick = { split = !split }, label = { Text(stringResource(R.string.yaml_json_split)) })
            }
            Spacer(modifier = Modifier.height(8.dp))
            ConvertedPanel(
                result, if (toYaml) "YAML" else "JSON",
                if (toYaml) "converted.yaml" else "converted.json", if (toYaml) "application/yaml" else "application/json"
            ) { io.useResult(result.text) }
        }
    }
}

internal fun jsonToPlain(v: JsonElement): Any? = when {
    v.isJsonNull -> null
    v.isJsonObject -> LinkedHashMap<String, Any?>().also { m -> v.asJsonObject.entrySet().forEach { (k, x) -> m[k] = jsonToPlain(x) } }
    v.isJsonArray -> v.asJsonArray.map { jsonToPlain(it) }
    else -> v.asJsonPrimitive.let { p ->
        when {
            p.isBoolean -> p.asBoolean
            p.isNumber -> p.asString.let { n ->
                if (n.any { it == '.' || it == 'e' || it == 'E' }) parseCoreFloat(n)
                else BigInteger(n).let { if (it.bitLength() < 64) it.toLong() else it }
            }
            else -> p.asString
        }
    }
}
