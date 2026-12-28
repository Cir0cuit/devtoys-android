package com.cir0cuit.devtoys.tools.base

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.staticCompositionLocalOf

/** Content another app shared into DevToys through the system share sheet. */
sealed interface SharedContent {
    data class Text(val text: String) : SharedContent
    data class Image(val uri: Uri) : SharedContent
    /** A file opened or shared from another app; its display [name] and MIME [type] decide which tools can open it. */
    data class File(val uri: Uri, val name: String, val type: String? = null) : SharedContent
}

enum class ShareKind { TEXT, IMAGE, FILE }

val SharedContent.kind: ShareKind get() = when (this) {
    is SharedContent.Text -> ShareKind.TEXT
    is SharedContent.Image -> ShareKind.IMAGE
    is SharedContent.File -> ShareKind.FILE
}

/** Lower-case extension of a shared file name, or "" when it has none. */
val SharedContent.File.extension: String get() = name.substringAfterLast('.', "").lowercase()

/**
 * One share handed to a tool. Every handler in the tool takes it once, so content the user has edited since
 * is not overwritten when the pane with the handler is shown again.
 */
class SharedDelivery(val content: SharedContent) {
    private val takenBy = HashSet<Int>()

    /** True the first time [handler] asks. */
    fun take(handler: Int): Boolean = takenBy.add(handler)
}

/** Set while a tool was opened from the share sheet; tools that declare [ToolDescriptor.accepts] read it with the handlers below. */
val LocalSharedContent = staticCompositionLocalOf<SharedDelivery?> { null }

@Composable
private fun OnShared(apply: (SharedContent) -> Unit) {
    val delivery = LocalSharedContent.current
    // The call site's position in the UI: the same handler gets the same key when its pane is shown again.
    val handler = currentCompositeKeyHash
    LaunchedEffect(delivery) { if (delivery != null && delivery.take(handler)) apply(delivery.content) }
}

/** Runs [apply] once with shared text when this tool was opened from the share sheet. */
@Composable
fun OnSharedText(apply: (String) -> Unit) {
    OnShared { (it as? SharedContent.Text)?.let { shared -> apply(shared.text) } }
}

/** Runs [apply] once with a shared image when this tool was opened from the share sheet. */
@Composable
fun OnSharedImage(apply: (Uri) -> Unit) {
    OnShared { (it as? SharedContent.Image)?.let { shared -> apply(shared.uri) } }
}

/** Runs [apply] once with a shared file when this tool was opened with one. Only tools that accept [ShareKind.FILE] get files. */
@Composable
fun OnSharedFile(apply: (SharedContent.File) -> Unit) {
    OnShared { (it as? SharedContent.File)?.let(apply) }
}
