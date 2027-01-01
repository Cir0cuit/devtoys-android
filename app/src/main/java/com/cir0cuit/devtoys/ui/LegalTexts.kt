package com.cir0cuit.devtoys.ui

import com.cir0cuit.devtoys.R
import com.cir0cuit.devtoys.core.ui.Strings

object LegalTexts {
    const val REPO_URL = "https://github.com/Cir0cuit/devtoys-android"
    const val ISSUES_URL = "$REPO_URL/issues"

    val LICENSE = """
        Copyright 2026 Bartłomiej Aleksander Smolnik (Cir0cuit)

        Licensed under the Apache License, Version 2.0 (the "License");
        you may not use this file except in compliance with the License.
        You may obtain a copy of the License at

            http://www.apache.org/licenses/LICENSE-2.0

        Unless required by applicable law or agreed to in writing, software
        distributed under the License is distributed on an "AS IS" BASIS,
        WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
        See the License for the specific language governing permissions and
        limitations under the License.

        DevToys for Android is an independent Android adaptation of DevToys (https://github.com/DevToys-app/DevToys), the MIT-licensed developer toolbox for Windows, macOS and Linux. It is not affiliated with or endorsed by the DevToys project and shares no code with it.

        Source code: $REPO_URL
    """.trimIndent()

    private val PRIVACY_SECTIONS = listOf(
        R.string.privacy_zero_data_title to R.string.privacy_zero_data,
        R.string.privacy_local_title to R.string.privacy_local,
        R.string.privacy_no_sharing_title to R.string.privacy_no_sharing,
        R.string.privacy_permissions_title to R.string.privacy_permissions,
        R.string.privacy_shared_content_title to R.string.privacy_shared_content,
        R.string.privacy_children_title to R.string.privacy_children,
        R.string.privacy_changes_title to R.string.privacy_changes,
        R.string.privacy_contact_title to R.string.privacy_contact
    )

    /** The privacy policy in the language of [strings]; a translation ends with a note that [english] decides. */
    fun privacyPolicy(strings: Strings, english: Strings): String {
        fun policy(s: Strings) = buildList {
            add(s.get(R.string.privacy_title))
            add(s.get(R.string.privacy_updated))
            add(s.get(R.string.privacy_intro))
            for ((title, text) in PRIVACY_SECTIONS) add(s.get(title) + "\n" + s.get(text, ISSUES_URL))
        }.joinToString("\n\n")

        val policy = policy(strings)
        return if (policy == policy(english)) policy else policy + "\n\n" + strings.get(R.string.privacy_translation_note)
    }
}
