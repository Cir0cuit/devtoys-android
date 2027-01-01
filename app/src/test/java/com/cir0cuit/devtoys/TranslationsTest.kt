package com.cir0cuit.devtoys

import com.cir0cuit.devtoys.core.testing.ResourceText
import com.cir0cuit.devtoys.core.testing.projectRoot
import com.cir0cuit.devtoys.core.testing.resourceTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks every translation against the English texts. A text without a translation is fine, it is shown in English. */
class TranslationsTest {
    /** Resource qualifier to the plural forms its language needs for whole numbers (Unicode CLDR). */
    private val languages: Map<String, Set<String>> = buildMap {
        for (q in listOf("in", "ja", "ko", "vi", "zh-rCN", "zh-rTW")) put(q, setOf("other"))
        for (q in listOf("bg", "da", "de", "el", "fi", "hi", "hu", "nb", "nl", "sv", "tr")) put(q, setOf("one", "other"))
        for (q in listOf("ca", "es", "fr", "it", "pt-rBR", "pt-rPT")) put(q, setOf("one", "many", "other"))
        for (q in listOf("hr", "ro", "sr")) put(q, setOf("one", "few", "other"))
        for (q in listOf("cs", "pl", "ru", "sk", "uk")) put(q, setOf("one", "few", "many", "other"))
    }

    private val english = resourceTexts()
    private val englishByName = english.associateBy { it.name }

    private fun report(problems: List<String>) = assertTrue(problems.joinToString("\n", "${problems.size} problems\n"), problems.isEmpty())

    private fun everyTranslation(check: (qualifier: String, text: ResourceText, source: ResourceText) -> String?) = report(
        languages.keys.flatMap { q ->
            resourceTexts(q).mapNotNull { t -> englishByName[t.name]?.let { check(q, t, it) }?.let { "$q ${t.name}: $it" } }
        }
    )

    @Test
    fun everyNameIsUniqueInTheApp() = report(english.groupBy { it.name }.filter { it.value.size > 1 }.map { (name, all) -> "$name is in ${all.map { it.file.name }}" })

    @Test
    fun translationsBelongToAnEnglishText() = report(
        languages.keys.flatMap { q ->
            val texts = resourceTexts(q)
            texts.filter { englishByName[it.name]?.translatable != true }.map { "$q ${it.name} has no translatable English text" } +
                texts.filter { it.file.name != englishByName[it.name]?.file?.name }.map { "$q ${it.name} is in ${it.file.name}, the English text is not" } +
                texts.groupBy { it.name }.filter { it.value.size > 1 }.keys.map { "$q $it is there twice" }
        }
    )

    @Test
    fun placeholdersMatchTheEnglishText() = everyTranslation { q, text, source ->
        val expected = placeholders(source.raw.getValue(if (source.isPlural) "other" else ""))
        val wrong = text.raw.filter { (form, value) ->
            val found = placeholders(value)
            // The form for a single number may say it in words, unless the language also uses it for 21, 31 or 0.
            found != expected && !(text.isPlural && form == "one" && q !in oneIsNotOnlyOne && (expected - found.toSet()).size == 1 && expected.containsAll(found))
        }
        if (wrong.isEmpty()) null else "expected $expected in $wrong"
    }

    @Test
    fun pluralsHaveTheFormsOfTheLanguage() = everyTranslation { q, text, source ->
        when {
            text.isPlural != source.isPlural -> "plural and single text are mixed up"
            text.isPlural && text.raw.keys != languages.getValue(q) -> "has the forms ${text.raw.keys}, needs ${languages.getValue(q)}"
            else -> null
        }
    }

    @Test
    fun textsAreEscapedAndNotEmpty() = everyTranslation { _, text, source ->
        text.raw.values.firstNotNullOfOrNull { raw ->
            when {
                raw.isBlank() -> "is empty"
                Regex("(?<!\\\\)'").containsMatchIn(raw) && !raw.startsWith('"') -> "has an apostrophe without a backslash"
                Regex("^[@?]").containsMatchIn(raw) -> "starts with ${raw[0]} without a backslash"
                raw.count { it == '\n' } != source.raw.values.first().count { it == '\n' } -> "has other line breaks in the file"
                Regex("\\\\n").findAll(raw).count() != Regex("\\\\n").findAll(source.raw.getValue(if (source.isPlural) "other" else "")).count() -> "has another number of \\n"
                else -> null
            }
        }
    }

    @Test
    fun everyLanguageIsDeclaredEverywhere() {
        val tags = Regex("android:name=\"([^\"]+)\"").findAll(File(projectRoot, "app/src/main/res/xml/locales_config.xml").readText()).map { it.groupValues[1] }.toSet()
        val asTag = languages.keys.map { mapOf("in" to "id", "zh-rCN" to "zh-Hans", "zh-rTW" to "zh-Hant")[it] ?: it.replace("-r", "-") }.toSet()
        assertEquals(asTag + "en", tags)
        val gradle = File(projectRoot, "app/build.gradle.kts").readText().substringAfter("resourceConfigurations").substringBefore(")")
        assertEquals(languages.keys + "en", Regex("\"([^\"]+)\"").findAll(gradle).map { it.groupValues[1] }.toSet())
        assertEquals(languages.keys.filter { resourceTexts(it).isEmpty() }, emptyList<String>())
    }

    private companion object {
        val oneIsNotOnlyOne = setOf("fr", "hi", "hr", "pt-rBR", "ru", "sr", "uk")
        val placeholder = Regex("%\\d+\\$[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]|%%")

        /** Every placeholder in the app has a position. A percent sign left over in such a text crashes the app. */
        fun placeholders(text: String): List<String> {
            val found = placeholder.findAll(text).map { it.value }.sorted().toList()
            return if (found.isNotEmpty() && '%' in text.replace(placeholder, "")) found + "a single %" else found
        }
    }
}
