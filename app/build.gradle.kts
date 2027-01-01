import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.luffy016.roottoreal"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.luffy016.roottoreal"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.10.1"
        buildConfigField("int", "PREVIEW_DAYS", "0")
    }
    // Release key lives outside the repo; its path and passwords come from local.properties (git-ignored).
    val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
    signingConfigs {
        local.getProperty("rtr.keystore")?.let { path ->
            create("release") {
                storeFile = file(path); storePassword = local.getProperty("rtr.storePassword")
                keyAlias = local.getProperty("rtr.keyAlias"); keyPassword = local.getProperty("rtr.keyPassword")
            }
        }
    }
    buildTypes {
        // Side-by-side install whose clock runs ahead and auto-plays the past days: shows the app after weeks of use.
        create("preview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            buildConfigField("int", "PREVIEW_DAYS", "61")
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            // No R8: reflection-based serialization would only fail at import time on device; size is not a concern for a sideloaded app.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release app under its own ID: installs next to a real one and starts empty, as a new user sees it.
        create("fresh") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("release")
            applicationIdSuffix = ".fresh"
            versionNameSuffix = "-fresh"
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.serialization.json)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.kotlin.test)
}
