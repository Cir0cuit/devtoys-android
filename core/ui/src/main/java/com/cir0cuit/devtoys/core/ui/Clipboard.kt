package com.cir0cuit.devtoys.core.ui

import android.content.ClipData
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString

/**
 * Makes every `LocalClipboardManager` below it safe to use: text over the Binder limit shows a message
 * instead of crashing, and a copy is confirmed on Android 12 and older, where the system stays silent.
 */
@Composable
fun ProvideClipboard(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val platform = LocalClipboardManager.current
    val safe = remember(context, platform) {
        object : ClipboardManager by platform {
            override fun setText(annotatedString: AnnotatedString) = copying(context) { platform.setText(annotatedString) }
        }
    }
    CompositionLocalProvider(LocalClipboardManager provides safe, content = content)
}

/** For text shown with zero-width spaces as line-break hints: a selection copied inside [content] leaves them out. */
@Composable
fun WithoutBreakMarks(content: @Composable () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val clean = remember(clipboard) {
        object : ClipboardManager by clipboard {
            override fun setText(annotatedString: AnnotatedString) = clipboard.setText(AnnotatedString(annotatedString.text.replace("\u200B", "")))
        }
    }
    CompositionLocalProvider(LocalClipboardManager provides clean, content = content)
}

/** Copies a password, key or token marked as sensitive, so Android 13 and newer hide it in the clipboard preview. */
fun copySensitive(context: Context, text: String) = copying(context) {
    val clip = ClipData.newPlainText("", text)
    // Value of ClipDescription.EXTRA_IS_SENSITIVE (API 33); older versions ignore it.
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(clip)
}

private inline fun copying(context: Context, copy: () -> Unit) {
    try {
        copy()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.common_copied, Toast.LENGTH_SHORT).show()
    } catch (e: RuntimeException) {
        // TransactionTooLargeException arrives wrapped in a RuntimeException.
        Toast.makeText(context, R.string.common_clipboard_too_large, Toast.LENGTH_LONG).show()
    }
}
