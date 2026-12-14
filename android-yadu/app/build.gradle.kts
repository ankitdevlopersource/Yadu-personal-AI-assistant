plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ankityadav.yadu"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ankityadav.yadu"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        val spotifyClientId = (project.findProperty("YADU_SPOTIFY_CLIENT_ID") as? String)
            ?: System.getenv("YADU_SPOTIFY_CLIENT_ID")
            ?: ""
        val escapedSpotifyClientId = spotifyClientId.trim()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$escapedSpotifyClientId\"")
        manifestPlaceholders["redirectSchemeName"] = "yadu"
        manifestPlaceholders["redirectHostName"] = "spotify-callback"
    }

    val resolvedKeystore = System.getenv("YADU_KEYSTORE_PATH")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { path ->
            file(path).takeIf { it.exists() } ?: rootProject.file(path).takeIf { it.exists() }
        }
    val keystorePassword = System.getenv("YADU_KEYSTORE_PASSWORD") ?: ""
    val keyAliasValue = System.getenv("YADU_KEY_ALIAS") ?: ""
    val keyPasswordValue = System.getenv("YADU_KEY_PASSWORD") ?: ""
    val hasValidReleaseSigning = resolvedKeystore != null &&
        keystorePassword.isNotEmpty() &&
        keyAliasValue.isNotEmpty() &&
        keyPasswordValue.isNotEmpty()

    signingConfigs {
        create("release") {
            if (hasValidReleaseSigning) {
                storeFile = resolvedKeystore
                storePassword = keystorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasValidReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        buildConfig = true
    }
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))
    implementation(project(":core"))
    implementation(project(":voice"))
    implementation(project(":wakeword"))
    implementation(project(":speech"))
    implementation(project(":intelligence"))
    implementation(project(":memory"))
    implementation(project(":automation"))
    implementation(project(":devicecontrol"))
    implementation(project(":whatsapp"))
    implementation(project(":calling"))
    implementation(project(":online"))
    implementation(project(":customization"))
    implementation(project(":ui"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.spotify.android:auth:2.1.1")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
