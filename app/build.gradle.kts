import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Present only on the release machine. Without it the release APK stays unsigned, which is what F-Droid builds.
val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

android {
    namespace = "com.mahjongpur.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.schmidt1024.mahjongpur"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.1.3"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "Mahjong Debug"
        }
        // Optimised like a release but installable over the debug app: debuggable code runs
        // the puzzle generator many times slower, which would spoil any judgement of feel.
        create("playtest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-playtest"
            manifestPlaceholders["appLabel"] = "Mahjong Test"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources {
        // The twelve most spoken languages; "in" is Android's name for Indonesian.
        localeFilters += listOf("en", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ru", "in", "ur", "de", "de-rCH")
        // Lists them in the system's per-app language settings.
        generateLocaleConfig = true
    }

    // No opaque dependency blob in the APK: everything shipped stays inspectable.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // Transitive versions, pinned so the whole AndroidX set stays aligned.
    constraints {
        implementation(libs.androidx.savedstate)
        implementation(libs.androidx.profileinstaller)
        implementation(libs.kotlinx.coroutines.android)
        implementation(libs.kotlinx.serialization.core)
    }
    testImplementation(libs.junit)
}
