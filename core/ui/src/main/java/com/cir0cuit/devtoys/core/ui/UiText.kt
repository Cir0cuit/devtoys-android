package com.cir0cuit.devtoys.core.ui

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Looks up translated text. Logic takes one of these to build text for the user without depending on Android. */
interface Strings {
    fun get(@StringRes id: Int, vararg args: Any): String

    /** [count] picks the plural form; without [args] it is also the only format argument. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String
}

private class ResourceStrings(private val resources: Resources) : Strings {
    override fun get(id: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *resolved(args))

    override fun plural(id: Int, count: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getQuantityString(id, count, count) else resources.getQuantityString(id, count, *resolved(args))
}

/** Format arguments may be [UiText] themselves. */
fun Strings.resolved(args: Array<out Any>): Array<Any> = Array(args.size) { i -> args[i].let { if (it is UiText) it.get(this) else it } }

/** Text in the language of this context. */
fun Context.strings(): Strings = ResourceStrings(resources)

/** The English text, whatever the app's language is. */
fun Context.englishStrings(): Strings =
    ResourceStrings(createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.ENGLISH) }).resources)

/** The languages of the device. `Locale.getDefault()` is the app's own language when one is chosen. */
fun Context.systemLocales(): LocaleList =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) getSystemService(LocaleManager::class.java).systemLocales
    else Resources.getSystem().configuration.locales

@Composable
fun rememberStrings(): Strings {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current) { context.strings() }
}

/**
 * Text that is looked up when it is shown. Use it for errors and for results that outlive the screen, for example
 * in a ViewModel, so they follow a change of the app's language.
 */
sealed interface UiText {
    fun get(strings: Strings): String

    /** Text without a translation, such as a message from a library. */
    data class Plain(val text: String) : UiText {
        override fun get(strings: Strings) = text
    }

    data class Resource(@StringRes val id: Int, val args: List<Any>) : UiText {
        override fun get(strings: Strings) = strings.get(id, *args.toTypedArray())
    }

    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any>) : UiText {
        override fun get(strings: Strings) = strings.plural(id, count, *args.toTypedArray())
    }
}

fun uiText(@StringRes id: Int, vararg args: Any): UiText = UiText.Resource(id, args.toList())

/** See [Strings.plural]. */
fun uiPlural(@PluralsRes id: Int, count: Int, vararg args: Any): UiText = UiText.Plural(id, count, args.toList())

@Composable
fun UiText.asString(): String = get(rememberStrings())

/** An error whose text is meant for the user. Show it with [uiText], never with [message]. */
class UiException(val text: UiText, cause: Throwable? = null) : IllegalArgumentException(text.toString(), cause) {
    constructor(@StringRes id: Int, vararg args: Any) : this(uiText(id, *args))
}

/** Like [require], with an error text for the user. */
inline fun requireUi(condition: Boolean, text: () -> UiText) {
    if (!condition) throw UiException(text())
}

/** What to tell the user about this error: its own text, or the message of an error that came from a library. */
fun Throwable.uiText(): UiText? = if (this is UiException) text else message?.let { UiText.Plain(it) }
