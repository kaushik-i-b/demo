plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Nothing Glyph Matrix SDK: licensed by Nothing, not redistributable, so it is NOT committed.
// CI downloads it from Nothing's official repository (pinned + checksum) into app/libs/.
// Without it the app still builds; Glyph features are reported as unavailable.
val glyphAar = file("libs/glyph-matrix-sdk-2.0.aar")
val hasGlyphSdk = glyphAar.exists()

android {
    namespace = "com.crimson.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.crimson.launcher"
        minSdk = 29
        targetSdk = 35
        versionCode = 21
        versionName = "2.1.0"
        buildConfigField("boolean", "GLYPH_SDK", hasGlyphSdk.toString())
        resValue("string", "app_name", "Crimson AI")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "Crimson v2.1 Debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // CI signs with its cached CI keystore. No keys are committed.
            signingConfig = signingConfigs.getByName("debug")
        }
        // Optimised, separately installable development build (Crimson-AI-v2.1-dev.apk).
        // Different applicationId, so the existing Crimson install stays as a fallback.
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            matchingFallbacks += listOf("release")
            resValue("string", "app_name", "Crimson v2.1 Dev")
        }
    }

    sourceSets {
        getByName("main").java.srcDir(if (hasGlyphSdk) "src/glyph/java" else "src/noglyph/java")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
        htmlReport = true
        xmlReport = true
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    if (hasGlyphSdk) implementation(files(glyphAar))

    testImplementation("junit:junit:4.13.2")
}
