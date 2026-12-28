package com.cir0cuit.devtoys.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Longest text written into the saved-state bundle itself. The bundle holds the state of every tool opened so far
 * and must stay well under the Binder limit of 1 MB, so this is small.
 */
const val MAX_INLINE_CHARS = 2_000

private const val LEFTOVER_MILLIS = 24L * 60 * 60 * 1000

/**
 * Holds texts that are too long for the saved-state bundle. The bundle keeps only the id. Texts stay
 * in memory and, unless they are secret, in a cache file, so they also survive process death.
 * Files are written one after the other on [disk].
 */
internal class LongTextStore(private val disk: Executor) {
    private val texts = HashMap<String, String>()
    private val files = HashMap<String, File>()

    @Synchronized
    fun put(text: String, dir: File?): String {
        val id = UUID.randomUUID().toString()
        texts[id] = text
        if (dir != null) {
            files[id] = File(dir, id)
            disk.execute {
                // Renamed only when complete, so a full disk never leaves a text that is cut off.
                val part = File(dir, "$id.part")
                runCatching { dir.mkdirs(); part.writeText(text); part.renameTo(File(dir, id)) }.onFailure { part.delete() }
            }
        }
        return id
    }

    /** The stored text, or null when it is gone (cache cleared, or a secret after process death). */
    @Synchronized
    fun get(id: String, dir: File?): String? = texts[id] ?: dir?.let { runCatching { File(it, id).readText() }.getOrNull() }?.also {
        texts[id] = it
        files[id] = File(dir, id)
    }

    /** Whether [id] can still be restored, also after process death unless it is a secret. */
    @Synchronized
    fun holds(id: String, dir: File?): Boolean = id in texts && (dir == null || File(dir, id).exists())

    @Synchronized
    fun remove(id: String) {
        texts.remove(id)
        files.remove(id)?.let { disk.execute { it.delete() } }
    }

    /** Forgets every text used since the process started. */
    @Synchronized
    fun clear() = texts.keys.toList().forEach(::remove)
}

private val longTexts = LongTextStore(Executors.newSingleThreadExecutor { Thread(it, "long-texts").apply { isDaemon = true } })

private fun longTextDir(context: Context) = File(context.cacheDir, "texts")

/** Forgets the long texts of this process. Call it when its last screen is closed for good. */
fun clearLongTexts() = longTexts.clear()

/**
 * Deletes cached texts, unsaved files and shared images that are more than a day old. Newer ones are kept,
 * because a window of the app inside another app's task may still need them. Call off the main thread.
 */
fun deleteLeftovers(context: Context, now: Long = System.currentTimeMillis()) {
    for (dir in listOf(longTextDir(context), pendingSaveDir(context), File(context.cacheDir, "images"))) {
        dir.listFiles()?.forEach { if (now - it.lastModified() > LEFTOVER_MILLIS) it.delete() }
    }
}

/** Saves short text in the bundle and long text in [store]; one instance belongs to one text state. */
internal class LongTextSaver(private val store: LongTextStore, private val dir: File?) : Saver<MutableState<String>, Any> {
    private var id: String? = null
    private var stored: String? = null

    override fun SaverScope.save(value: MutableState<String>): Any {
        val text = value.value
        val old = id
        if (old != null && stored == text && store.holds(old, dir)) return arrayListOf(old)
        if (old != null) store.remove(old)
        id = null
        stored = null
        if (text.length <= MAX_INLINE_CHARS) return text
        return arrayListOf(store.put(text, dir).also { id = it; stored = text })
    }

    override fun restore(value: Any): MutableState<String> {
        val saved = (value as? List<*>)?.firstOrNull() as? String ?: return mutableStateOf(value as? String ?: "")
        val text = store.get(saved, dir)
        if (text != null) { id = saved; stored = text }
        return mutableStateOf(text ?: "")
    }
}

/**
 * Text state that survives rotation, closing and reopening the tool, and process death at any length.
 * Use it for every free-text input instead of `rememberSaveable`. A [secret] is never written to storage.
 * Pass [key] to start again from [initial] when it changes.
 */
@Composable
fun rememberText(initial: String = "", secret: Boolean = false, key: Any? = null): MutableState<String> {
    val context = LocalContext.current
    val saver = remember(key) { LongTextSaver(longTexts, if (secret) null else longTextDir(context)) }
    return rememberSaveable(key, saver = saver) { mutableStateOf(initial) }
}

private val secretTexts = HashMap<String, String>()

private class SecretSaver(private val initial: String) : Saver<MutableState<String>, String> {
    private var id = UUID.randomUUID().toString()
    var closed = false

    override fun SaverScope.save(value: MutableState<String>): String = id.also { if (!closed) secretTexts[it] = value.value }
    override fun restore(value: String): MutableState<String> {
        id = value
        return mutableStateOf(secretTexts[value] ?: initial)
    }

    fun close() {
        closed = true
        secretTexts.remove(id)
    }
}

/**
 * Text state for passwords and keys. It survives rotation, but only in memory: neither the saved-state
 * bundle nor a file ever contains it. It is forgotten when the tool is closed or the process ends.
 */
@Composable
fun rememberSecret(initial: String = ""): MutableState<String> {
    val activity = LocalContext.current.findActivity()
    val saver = remember { SecretSaver(initial) }
    val state = rememberSaveable(saver = saver) { mutableStateOf(initial) }
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) saver.close() }
    }
    return state
}

/** The activity a composable runs in, or null in a preview. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The first [max] characters of [text], never cutting a surrogate pair in half. */
fun previewOf(text: String, max: Int = MAX_SHOWN_CHARS): String {
    if (text.length <= max) return text
    val end = if (text[max - 1].isHighSurrogate()) max - 1 else max
    return text.substring(0, end)
}

/** Longest result laid out on screen. Copy, Save and Share still use the full text. */
const val MAX_SHOWN_CHARS = 50_000
