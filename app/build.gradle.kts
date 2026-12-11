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
        applicationId = "com.crimson.ai"
        minSdk = 29
        targetSdk = 35
        versionCode = 22
        versionName = "2.1.1"
        buildConfigField("boolean", "GLYPH_SDK", hasGlyphSdk.toString())
        resValue("string", "app_name", "Crimson AI")
    }

    // Persistent signing. CI provides a stable release keystore through environment variables
    // (from a repository secret when configured, otherwise from the branch's CI cache).
    // Nothing is committed; without the variables, local builds fall back to the debug key.
    signingConfigs {
        create("crimson") {
            val ks = System.getenv("CRIMSON_KS_PATH")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("CRIMSON_KS_PASS")
                keyAlias = System.getenv("CRIMSON_KEY_ALIAS")
                keyPassword = System.getenv("CRIMSON_KEY_PASS")
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    // Lite: sideload-friendly. No notification listener and none of the sensitive runtime permissions
    // (contacts, calendar, microphone, media, usage stats); those features are hidden, not broken.
    // Full: everything, including optional notification access, with in-app privacy disclosures.
    flavorDimensions += "edition"
    productFlavors {
        create("lite") {
            dimension = "edition"
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "LITE", "true")
            resValue("string", "app_name", "Crimson AI Lite")
        }
        create("full") {
            dimension = "edition"
            buildConfigField("boolean", "LITE", "false")
            resValue("string", "app_name", "Crimson AI")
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("crimson")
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
