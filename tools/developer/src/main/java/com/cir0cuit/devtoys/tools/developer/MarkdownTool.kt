package com.cir0cuit.devtoys.tools.developer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Picture
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Spanned
import android.util.DisplayMetrics
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.designsystem.LocalSlabColor
import com.cir0cuit.devtoys.core.ui.*
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.tools.base.*
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_OPEN_BYTES = 256 * 1024

/**
 * A footnote definition and the lines that continue its paragraph. A line indented by less than 4 spaces does not
 * when it starts a block: heading, quote, list, table, HTML, masked code fence (NUL), link or footnote definition, or rule.
 */
private val FOOTNOTE_LINES = Regex(
    """(?m)^\[\^[^\]]+\]:.*(?:\r?\n(?:(?: {4}|\t)[ \t]*\S|(?! {0,3}(?:#{1,6}[ \t]|>|[-*+][ \t]|1[.)][ \t]|[|<\u0000]|\[[^\]]+\]:|(?:[-*_][ \t]*){3,}$)) {0,3}\S).*)++"""
)

/** Title and Markdown of each element. The sample words are translated, the syntax is not. */
private fun cheatsheet(strings: Strings): List<Pair<String, String>> {
    fun text(@StringRes id: Int) = strings.get(id)
    fun header(n: Int) = strings.get(R.string.markdown_placeholder_table_header, n)
    fun cell(n: Int) = strings.get(R.string.markdown_placeholder_table_cell, n)
    val first = text(R.string.markdown_sample_first_item)
    val second = text(R.string.markdown_sample_second_item)
    return listOf(
        R.string.markdown_heading_1 to "# ${text(R.string.markdown_heading_1)}",
        R.string.markdown_heading_2 to "## ${text(R.string.markdown_heading_2)}",
        R.string.markdown_heading_3 to "### ${text(R.string.markdown_heading_3)}",
        R.string.markdown_bold to "**${text(R.string.markdown_placeholder_bold)}**",
        R.string.markdown_italic to "*${text(R.string.markdown_sample_italic)}*",
        R.string.markdown_strikethrough to "~~${text(R.string.markdown_sample_strikethrough)}~~",
        R.string.markdown_blockquote to "> ${text(R.string.markdown_sample_blockquote)}",
        R.string.markdown_ordered_list to "1. $first\n2. $second",
        R.string.markdown_unordered_list to "- $first\n- $second",
        R.string.markdown_task_list to "- [x] ${text(R.string.markdown_sample_task_done)}\n- [ ] ${text(R.string.markdown_sample_task_todo)}",
        R.string.markdown_code to "`${text(R.string.markdown_placeholder_code)}`",
        R.string.markdown_code_block to "```\n${text(R.string.markdown_sample_code_block)}\n```",
        R.string.markdown_horizontal_rule to "---",
        R.string.markdown_link to "[${text(R.string.markdown_sample_link)}](https://www.example.com)",
        R.string.markdown_image to "![${text(R.string.markdown_placeholder_image)}](image.jpg)",
        R.string.markdown_table to "| ${header(1)} | ${header(2)} |\n|----------|----------|\n| ${cell(1)} | ${cell(2)} |\n| ${cell(3)} | ${cell(4)} |",
        R.string.markdown_html to "<div>${text(R.string.markdown_sample_html)}</div>",
        R.string.markdown_footnote to "${text(R.string.markdown_sample_footnote_reference)}\n\n[^1]: ${text(R.string.markdown_sample_footnote)}"
    ).map { (title, markdown) -> text(title) to markdown }
}

class MarkdownTool : Tool {
    override val descriptor = ToolDescriptor(
        id = "markdown",
        title = R.string.markdown_title,
        description = R.string.markdown_description,
        icon = Icons.Default.EditNote,
        category = ToolCategory.TEXT,
        keywords = R.string.markdown_keywords,
        accepts = setOf(ShareKind.TEXT),
        fileTypes = setOf("md", "markdown", "mdown", "mkd", "mkdn")
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable override fun Content(modifier: Modifier) {
        var tabIndex by rememberSaveable { mutableStateOf(0) }
        // The saved copy is split up, because a TextFieldValue with a long text is too large for the saved state.
        var input by rememberText("# Hello World\n\nThis is **Markdown**.")
        var selectionStart by rememberSaveable { mutableIntStateOf(0) }
        var selectionEnd by rememberSaveable { mutableIntStateOf(0) }
        var field by remember { mutableStateOf(TextFieldValue(input, TextRange(selectionStart, selectionEnd))) }
        fun update(value: TextFieldValue) {
            field = value
            input = value.text
            selectionStart = value.selection.start
            selectionEnd = value.selection.end
        }
        var exportMenu by remember { mutableStateOf(false) }

        val context = LocalContext.current
        val strings = rememberStrings()
        val scope = rememberCoroutineScope()
        // The file that Save overwrites, and its name.
        var openedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
        var openedName by rememberSaveable { mutableStateOf<String?>(null) }
        // Shared text is a new document, not an edit of the file opened before.
        OnSharedText { update(TextFieldValue(it)); openedUri = null; openedName = null }
        var showSaveDialog by remember { mutableStateOf(false) }

        val clipboard = LocalClipboardManager.current
        fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

        fun <T> pickFile(launcher: ActivityResultLauncher<T>, request: T) = try {
            launcher.launch(request)
        } catch (e: ActivityNotFoundException) {
            toast(strings.get(UiR.string.common_no_file_manager))
        }
        fun attach(uri: Uri, name: String?) {
            openedUri = uri
            openedName = name
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        }

        val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    val (result, name) = withContext(Dispatchers.IO) { readTextFile(context, uri, MAX_OPEN_BYTES) to fileName(context, uri) }
                    result.onSuccess { text ->
                        update(TextFieldValue(text))
                        attach(uri, name)
                    }.onFailure { e ->
                        toast(strings.get(R.string.markdown_open_failed, e.uiText() ?: uiText(UiR.string.common_file_open_failed)))
                    }
                }
            }
        }

        val saveMdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
            if (uri != null) {
                val text = input
                scope.launch {
                    val (ok, name) = withContext(Dispatchers.IO) { writeUri(context, uri, text.toByteArray()) to fileName(context, uri) }
                    if (ok) attach(uri, name)
                    toast(strings.get(if (ok) UiR.string.common_saved else R.string.markdown_save_failed))
                }
            }
        }
        fun saveAs() = pickFile(saveMdLauncher, openedName ?: "document.md")
        val savePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
            if (uri != null) {
                val text = input
                scope.launch {
                    val ok = withContext(Dispatchers.Default) {
                        try { writeHeadlessPdf(context, text, uri) } catch (e: Exception) { Log.e("MarkdownTool", "PDF export failed", e); false }
                    }
                    toast(strings.get(if (ok) R.string.markdown_pdf_exported else R.string.markdown_pdf_failed))
                }
            }
        }

        val saveHtml = rememberFileSaver("text/html")
        fun withHtml(standalone: Boolean, use: (String) -> Unit) {
            val text = input
            scope.launch {
                val html = withContext(Dispatchers.Default) { markdownToHtml(renderFakeFootnotes(text), standalone) }
                use(html)
            }
        }
        fun edit(change: (TextEdit) -> TextEdit) {
            val result = change(TextEdit(field.text, field.selection.min, field.selection.max))
            update(TextFieldValue(result.text, TextRange(result.start, result.end)))
        }

        if (showSaveDialog) {
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                title = { Text(stringResource(R.string.markdown_save_title)) },
                text = { Text(openedName?.let { stringResource(R.string.markdown_save_message, it) } ?: stringResource(R.string.markdown_save_message_unnamed)) },
                confirmButton = {
                    TextButton(onClick = {
                        showSaveDialog = false
                        val text = input
                        openedUri?.let { uri ->
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { writeUri(context, uri, text.toByteArray()) }
                                toast(strings.get(if (ok) UiR.string.common_saved else R.string.markdown_overwrite_failed))
                            }
                        }
                    }) { Text(stringResource(R.string.markdown_overwrite)) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSaveDialog = false
                        saveAs()
                    }) { Text(stringResource(R.string.markdown_save_as)) }
                }
            )
        }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { FitText(stringResource(R.string.markdown_tab_code)) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { FitText(stringResource(R.string.markdown_tab_preview)) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { FitText(stringResource(R.string.markdown_tab_cheatsheet)) })
            }
            Spacer(modifier = Modifier.height(16.dp))
            val editable = rememberEditable(input)
            if (tabIndex == 0 && editable) {
                FormattingToolbar(::edit)
                Spacer(modifier = Modifier.height(8.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                when (tabIndex) {
                    0 -> if (editable) MarkdownEditor(field, ::update, modifier = Modifier.fillMaxSize())
                    // Shows the size, the beginning and a clear button instead of an editor.
                    else NumberedTextField(input, { update(TextFieldValue(it)) }, Modifier.fillMaxSize(), label = "Markdown")
                    1 -> PreviewMode(input)
                    else -> CheatsheetMode()
                }
            }
            if (tabIndex == 0 || tabIndex == 1) {
                Spacer(modifier = Modifier.height(8.dp))
                // Two groups at the edges; the second one moves to its own line when large text leaves no room.
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ActionButton(Icons.Default.FolderOpen, stringResource(R.string.markdown_open)) {
                            pickFile(openFileLauncher, arrayOf("text/*", "text/markdown", "application/octet-stream"))
                        }
                        ActionButton(Icons.Default.Save, stringResource(UiR.string.common_save)) { if (openedUri != null) showSaveDialog = true else saveAs() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { shareText(context, input) }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.markdown_share))
                        }
                        Box {
                            ActionButton(Icons.Default.SaveAlt, stringResource(R.string.markdown_export)) { exportMenu = true }
                            DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.markdown_export_pdf)) },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = { exportMenu = false; pickFile(savePdfLauncher, "document.pdf") }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.markdown_export_html)) },
                                    leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                                    onClick = { exportMenu = false; withHtml(standalone = true) { saveHtml("document.html", it.toByteArray()) } }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.markdown_copy_html)) },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                    onClick = { exportMenu = false; withHtml(standalone = false) { clipboard.setText(AnnotatedString(it)) } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** Scrolling row of Markdown formatting actions applied to the editor selection. */
    @Composable private fun FormattingToolbar(edit: ((TextEdit) -> TextEdit) -> Unit) {
        val strings = rememberStrings()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            TextAction("H1", stringResource(R.string.markdown_heading_1)) { edit { toggleLinePrefix(it, "# ") } }
            TextAction("H2", stringResource(R.string.markdown_heading_2)) { edit { toggleLinePrefix(it, "## ") } }
            TextAction("H3", stringResource(R.string.markdown_heading_3)) { edit { toggleLinePrefix(it, "### ") } }
            IconAction(Icons.Default.FormatBold, stringResource(R.string.markdown_bold)) { edit { wrapSelection(it, "**", "**", strings.get(R.string.markdown_placeholder_bold)) } }
            IconAction(Icons.Default.FormatItalic, stringResource(R.string.markdown_italic)) { edit { wrapSelection(it, "*", "*", strings.get(R.string.markdown_placeholder_italic)) } }
            IconAction(Icons.Default.FormatStrikethrough, stringResource(R.string.markdown_strikethrough)) { edit { wrapSelection(it, "~~", "~~", strings.get(R.string.markdown_placeholder_strikethrough)) } }
            IconAction(Icons.Default.Code, stringResource(R.string.markdown_inline_code)) { edit { wrapSelection(it, "`", "`", strings.get(R.string.markdown_placeholder_code)) } }
            IconAction(Icons.Default.DataObject, stringResource(R.string.markdown_code_block)) { edit { wrapCodeBlock(it, strings.get(R.string.markdown_placeholder_code)) } }
            IconAction(Icons.Default.Link, stringResource(R.string.markdown_link)) { edit { wrapSelection(it, "[", "](https://)", strings.get(R.string.markdown_placeholder_link)) } }
            IconAction(Icons.Default.Image, stringResource(R.string.markdown_image)) { edit { wrapSelection(it, "![", "](image.png)", strings.get(R.string.markdown_placeholder_image)) } }
            IconAction(Icons.Default.FormatListBulleted, stringResource(R.string.markdown_bulleted_list)) { edit { toggleLinePrefix(it, "- ") } }
            IconAction(Icons.Default.FormatListNumbered, stringResource(R.string.markdown_numbered_list)) { edit { toggleLinePrefix(it, "1. ") } }
            IconAction(Icons.Default.CheckBox, stringResource(R.string.markdown_task_list)) { edit { toggleLinePrefix(it, "- [ ] ") } }
            IconAction(Icons.Default.FormatQuote, stringResource(R.string.markdown_quote)) { edit { toggleLinePrefix(it, "> ") } }
            IconAction(Icons.Default.TableChart, stringResource(R.string.markdown_table)) {
                edit { insertBlock(it, tableSnippet(strings)) }
            }
            IconAction(Icons.Default.HorizontalRule, stringResource(R.string.markdown_horizontal_rule)) { edit { insertBlock(it, "\n---") } }
        }
    }

    @Composable private fun TextAction(label: String, description: String, onClick: () -> Unit) {
        TextButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.semantics { contentDescription = description }
        ) {
            Text(label, style = CodeTextStyle, maxLines = 1)
        }
    }

    @Composable private fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = description) }
    }

    /** NumberedTextField's look, but with a TextFieldValue so the toolbar can read and set the selection. */
    @Composable private fun MarkdownEditor(value: TextFieldValue, onValueChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier) {
        val style = CodeTextStyle.copy(fontSize = 14.sp, lineHeight = 20.sp)
        val lineNumbers = remember(value.text) { (1..value.text.count { it == '\n' } + 1).joinToString("\n") }
        val focusRequester = remember { FocusRequester() }
        val divider = MaterialTheme.colorScheme.outlineVariant
        var gutterWidth by remember { mutableIntStateOf(0) }
        Box(
            modifier
                .background(LocalSlabColor.current, MaterialTheme.shapes.medium)
                .pointerInput(Unit) { detectTapGestures { focusRequester.requestFocus() } }
                .verticalScroll(rememberScrollState())
        ) {
            // The divider is drawn, not laid out: a fixed height of a few thousand lines exceeds what layout can measure.
            Row(Modifier.padding(8.dp).fillMaxWidth().defaultMinSize(minHeight = 100.dp).drawBehind {
                drawLine(divider, Offset(gutterWidth.toFloat(), 0f), Offset(gutterWidth.toFloat(), size.height), 1.dp.toPx())
            }) {
                Text(
                    lineNumbers,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .onSizeChanged { gutterWidth = it.width }
                        .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
                        .clearAndSetSemantics {}
                )
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
                        .horizontalScroll(rememberScrollState())
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = "Markdown" }
                )
            }
        }
    }

    @Composable private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
        TextButton(onClick = onClick, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(label, maxLines = 1)
        }
    }

    private fun markwon(context: Context): Markwon = Markwon.builder(context)
        .usePlugin(TablePlugin.create(context))
        .usePlugin(StrikethroughPlugin.create())
        .usePlugin(TaskListPlugin.create(context))
        .usePlugin(HtmlPlugin.create())
        .usePlugin(LinkifyPlugin.create())
        .build()

    private fun fileName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private fun writeHeadlessPdf(context: Context, markdownText: String, uri: Uri): Boolean {
        val config = Configuration(context.resources.configuration)
        config.densityDpi = DisplayMetrics.DENSITY_DEFAULT
        config.fontScale = 1.0f
        val pdfContext = context.createConfigurationContext(config)

        val textView = TextView(pdfContext)
        textView.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) // setText relayout needs params
        textView.setTextColor(Color.BLACK)
        textView.setBackgroundColor(Color.WHITE)

        val paddingPx = 32
        textView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        textView.textSize = 12f // 12sp scales exactly to 12pt due to 1.0 density

        markwon(pdfContext).setMarkdown(textView, renderFakeFootnotes(markdownText))

        val a4WidthPoints = 595
        fun measure() {
            textView.measure(
                View.MeasureSpec.makeMeasureSpec(a4WidthPoints, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            textView.layout(0, 0, a4WidthPoints, textView.measuredHeight)
        }
        measure()
        // Markwon table rows only know their height after they were drawn once (the on-screen preview
        // re-lays itself out after the first frame). Draw into a pixel-less Picture, then lay out again,
        // otherwise every row keeps a one-line height and its cells overlap.
        Picture().apply {
            textView.draw(beginRecording(a4WidthPoints, textView.measuredHeight.coerceAtLeast(1)))
            endRecording()
        }
        textView.text = textView.text
        measure()

        val a4HeightPoints = 842
        val textLayout = textView.layout ?: return false
        val layoutTop = textView.totalPaddingTop
        val usableHeight = a4HeightPoints - 2 * paddingPx
        val contentHeight = textLayout.height

        val pdfDocument = PdfDocument()
        try {
            var startY = 0
            var pageNumber = 1
            do {
                var endY = startY + usableHeight
                if (endY < contentHeight) {
                    val lineTop = textLayout.getLineTop(textLayout.getLineForVertical(endY))
                    if (lineTop > startY) endY = lineTop
                } else {
                    endY = contentHeight
                }
                val pageInfo = PdfDocument.PageInfo.Builder(a4WidthPoints, a4HeightPoints, pageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.save()
                canvas.clipRect(0, paddingPx, a4WidthPoints, paddingPx + (endY - startY))
                canvas.translate(0f, (paddingPx - layoutTop - startY).toFloat())
                textView.draw(canvas)
                canvas.restore()
                pdfDocument.finishPage(page)
                startY = endY
                pageNumber++
            } while (startY < contentHeight)

            return writeUri(context, uri, ByteArrayOutputStream().also(pdfDocument::writeTo).toByteArray())
        } finally {
            pdfDocument.close()
        }
    }

    @Composable private fun PreviewMode(input: String) {
        val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
        val context = LocalContext.current
        val markwon = remember(context) { markwon(context) }
        val shown = remember(input) { previewOf(input) }
        val rendered by produceState<Spanned?>(null, shown, markwon) {
            value = withContext(Dispatchers.Default) { markwon.toMarkdown(renderFakeFootnotes(shown)) }
        }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                factory = { context -> TextView(context).apply { setTextColor(textColor) } },
                update = { textView ->
                    textView.setTextColor(textColor)
                    rendered?.let { markwon.setParsedMarkdown(textView, it) }
                }
            )
            if (shown.length < input.length) LongTextNote(shown.length, input.length)
        }
    }

    internal fun renderFakeFootnotes(markdown: String): String {
        val stash = mutableListOf<String>()
        fun mask(regex: Regex, text: String) = regex.replace(text) { stash.add(it.value); "\u0000${stash.size - 1}\u0000" }
        fun esc(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        var processed = mask(Regex("""(?ms)^ {0,3}(`{3,}|~{3,})[^\n]*\n.*?(^ {0,3}\1[`~]*[ \t]*$|\z)"""), markdown.replace("\u0000", ""))
        // A wrapped footnote becomes one line; otherwise its next lines are cut off, and indented ones turn into code.
        processed = FOOTNOTE_LINES.replace(processed) { it.value.replace(Regex("[ \\t]*\\r?\\n[ \\t]*"), " ") }
        // CommonMark 4.4 indented code: 4-space/tab lines after a blank line or at document start.
        // Also masks indented paragraphs inside list items; needs real block parsing to tell them apart.
        processed = mask(Regex("""(?:\A|\n[ \t]*\n)(?: {4}|\t)[^\n]*(?:\n(?:[ \t]*\n)*(?: {4}|\t)[^\n]*)*"""), processed)
        processed = mask(Regex("""(`+)(?!`).+?(?<!`)\1(?!`)""", RegexOption.DOT_MATCHES_ALL), processed)
        val defRegex = Regex("""(?m)^\[\^([^\]]+)\]:\s*(.+)""")
        processed = defRegex.replace(processed) { matchResult ->
            val id = esc(matchResult.groupValues[1])
            val text = matchResult.groupValues[2]
            // A paragraph of its own through blank lines: inside a <p> tag Markdown is not rendered.
            "\n<sup id=\"fn$id\">$id.</sup> $text <a href=\"#ref$id\">↩</a>\n"
        }
        val refRegex = Regex("""\[\^([^\]]+)\]""")
        processed = refRegex.replace(processed) { matchResult ->
            val id = esc(matchResult.groupValues[1])
            "<sup><a href=\"#fn$id\" id=\"ref$id\">$id</a></sup>"
        }
        return Regex("\u0000(\\d+)\u0000").replace(processed) { it.groupValues[1].toIntOrNull()?.let(stash::getOrNull) ?: it.value }
    }

    @Composable private fun CheatsheetMode() {
        val clipboardManager = LocalClipboardManager.current
        val strings = rememberStrings()
        val cheats = remember(strings) { cheatsheet(strings) }
        Surface(color = LocalSlabColor.current, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(cheats) { (title, markdown) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(markdown, style = CodeTextStyle, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { clipboardManager.setText(AnnotatedString(markdown)) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(UiR.string.common_copy_named, title), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
