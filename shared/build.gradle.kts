// Everything the app shows and stores, written once for Android, iOS and desktop.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    jvmToolchain(21)
    android {
        namespace = "io.github.luffy016.roottoreal.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        androidResources { enable = true }
    }
    jvm("desktop")
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework { baseName = "Shared"; isStatic = true }
    }

    compilerOptions {
        optIn.add("kotlin.time.ExperimentalTime")
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":engine"))
            api(project(":admissions"))
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.animation)
            api(libs.cmp.material3)
            api(libs.cmp.resources)
            implementation(libs.cmp.backhandler)
            implementation(libs.cmp.icons)
            api(libs.jb.lifecycle.viewmodel) // AppViewModel is a ViewModel; apps that create it need the type
            implementation(libs.jb.lifecycle.runtime)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.serialization.json)
            implementation(libs.coroutines.core)
            implementation(libs.okio)
            implementation(libs.filekit.dialogs)
        }
        val desktopMain by getting { dependencies { implementation(libs.coroutines.swing) } }
        val desktopTest by getting { dependencies { implementation(libs.kotlin.test) } }
    }
}

dependencies {
    listOf("kspAndroid", "kspDesktop", "kspIosArm64", "kspIosSimulatorArm64").forEach { add(it, libs.room.compiler) }
}

room { schemaDirectory("$projectDir/schemas") }

compose.resources {
    publicResClass = true
    packageOfResClass = "io.github.luffy016.roottoreal.res"
}
