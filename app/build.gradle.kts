import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.mikepenz.aboutlibraries.plugin")
}

android {
    namespace = "com.cir0cuit.devtoys"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cir0cuit.devtoys"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.0.6"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The languages of res/xml/locales_config.xml. Libraries bring texts in many more, and with those in the APK
        // Android would pick a language the app itself is not translated into.
        resourceConfigurations += listOf(
            "en", "bg", "ca", "cs", "da", "de", "el", "es", "fi", "fr", "hi", "hr", "hu", "in", "it", "ja",
            "ko", "nb", "nl", "pl", "pt-rBR", "pt-rPT", "ro", "ru", "sk", "sr", "sv", "tr", "uk", "vi", "zh-rCN", "zh-rTW"
        )
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val keystoreProperties = Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }
    fun signingValue(key: String, env: String): String? =
        keystoreProperties.getProperty(key) ?: System.getenv(env)

    val releaseStoreFile = signingValue("storeFile", "DEVTOYS_KEYSTORE_FILE")

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "DEVTOYS_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "DEVTOYS_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "DEVTOYS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    dependenciesInfo {
        // Google-encrypted dependency metadata; F-Droid rejects APKs that carry it
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

aboutLibraries {
    configPath = "config"
    // build timestamp; leaving it out keeps release builds reproducible
    excludeFields = arrayOf("generated")
}

dependencies {
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    implementation(project(":core:ui"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":tools:base"))
    implementation(project(":tools:encoders"))
    implementation(project(":tools:text"))
    implementation(project(":tools:data"))
    implementation(project(":tools:generators"))
    implementation(project(":tools:crypto"))
    implementation(project(":tools:developer"))
    implementation(project(":tools:reference"))

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.mikepenz:aboutlibraries-compose-m3:11.1.4")
    
    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-compiler:2.51.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation(project(":core:testing"))
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.02.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
