package com.cir0cuit.devtoys.ui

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

    val PRIVACY_POLICY = """
        DEVTOYS PRIVACY POLICY

        Last Updated: December 2026

        DevToys is an open-source application maintained by Bartłomiej Aleksander Smolnik (Cir0cuit) ("I", "me", or "my"). This page informs you of my policies regarding the collection, use, and disclosure of personal data when you use the application (the "Application").

        1. STRICT "ZERO-DATA" STANCE
        The Application is built upon a fundamental commitment to privacy and data minimization. I do not collect, process, log, or transmit any personal data, usage analytics, telemetry data, or crash reports.

        2. LOCAL PROCESSING ONLY
        All operations and utilities provided by the Application process data strictly and exclusively on your local device. Your input data, configurations, and generated outputs never leave your device and are never routed through my servers or any third-party infrastructure. The Application is excluded from Android cloud backup. If you move to a new device with Android's direct transfer, your settings, favorites and an imported vendor list are copied to it.

        3. NO DATA COLLECTION OR SHARING
        Because the Application does not collect any data, there is absolutely no data sharing, selling, or distribution to any third parties, advertisers, or analytics providers. I do not track your behavior, nor do I build profiles based on your use of the Application.

        4. DEVICE PERMISSIONS
        The Application does not request any device permissions and has no network access. Taking a photo, picking an image and opening or saving a file go through Android's own screens, and the Application receives only the item you choose. The Application reads the clipboard only when you tap a Paste button, and writes to it only when you copy a result. If you import a MAC vendor list, it is stored only in the app's private storage and never leaves your device.

        5. CONTENT SHARED FROM OTHER APPS
        You can send text, images or files to the Application through the Android share menu, or open files with it from a file manager. Shared or opened content is only passed to the tool you choose (or the one tool that handles that file type), processed on your device and kept no longer than that tool keeps its input. Long texts may remain in the Application's private cache for about a day. It is never stored elsewhere or transmitted. The Application receives only what you explicitly share or open.

        6. CHILDREN'S PRIVACY
        My strict zero-data policy applies universally. I do not collect any personally identifiable information from anyone, including children under the age of 13.

        7. CHANGES TO THIS PRIVACY POLICY
        Changes to this Privacy Policy are published in the Application and in the public source repository. Changes are effective when they are published.

        8. CONTACT
        If you have any questions about this Privacy Policy, please open an issue at:
        $ISSUES_URL
    """.trimIndent()
}
