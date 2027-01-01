package com.cir0cuit.devtoys

import android.annotation.SuppressLint
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * The language of the app. Android 13 and newer keep the choice themselves, also when it is made in the system
 * settings. On older versions it is kept here and applied when the activity is created.
 */
object AppLanguage {
    private const val PREFS = "language"
    private const val TAG_KEY = "tag"
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    private val systemKeepsIt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Language tags of the available translations, English included. */
    fun available(context: Context): List<String> = buildList {
        context.resources.getXml(R.xml.locales_config).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") add(xml.getAttributeValue(ANDROID_NS, "name"))
            }
        }
    }

    /** The chosen language tag, or null while the app follows the system. */
    @SuppressLint("NewApi")
    fun chosen(context: Context): String? {
        if (!systemKeepsIt) return saved(context)
        val locale = context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0) ?: return null
        val tags = available(context)
        // The system settings may add a region, for example de-DE for de.
        return tags.firstOrNull { Locale.forLanguageTag(it) == locale }
            ?: tags.firstOrNull { LocaleList.matchesLanguageAndScript(Locale.forLanguageTag(it), locale) }
    }

    /** Changes the language, null for the one of the system. The activity is created again with it. */
    @SuppressLint("NewApi")
    fun choose(activity: Activity, tag: String?) {
        if (systemKeepsIt) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            save(activity, tag)
            activity.recreate()
        }
    }

    /** What an activity on Android 12 or older has to override for the chosen language. */
    fun override(context: Context): Configuration? {
        if (systemKeepsIt) return null
        // Android has already put the first system language with a translation in front.
        val system = context.resources.configuration.locales
        val locale = saved(context)?.let(Locale::forLanguageTag)
        val locales = if (locale == null) system else LocaleList(locale, *(0 until system.size()).map(system::get).filter { it != locale }.toTypedArray())
        // Dates and numbers follow the default locale.
        LocaleList.setDefault(locales)
        if (locale == null) return null
        // A new Configuration sets the font scale to 1; 0 leaves the user's font size alone.
        return Configuration().apply { fontScale = 0f; setLocales(locales) }
    }

    /** Hands a language chosen before the update to Android 13 over to the system. */
    @SuppressLint("NewApi")
    fun handOver(activity: Activity) {
        if (!systemKeepsIt) return
        val tag = saved(activity) ?: return
        save(activity, null)
        if (chosen(activity) == null) choose(activity, tag)
    }

    /** The language's own name, for example "Deutsch". */
    fun nameOf(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun saved(context: Context): String? = prefs(context).getString(TAG_KEY, null)
    private fun save(context: Context, tag: String?) = prefs(context).edit().putString(TAG_KEY, tag).apply()
}
