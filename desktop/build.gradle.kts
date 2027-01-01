import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// ROOT//TO//REAL for Windows, macOS and Linux: the shared app in a desktop window.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { optIn.add("kotlin.time.ExperimentalTime") }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "io.github.luffy016.roottoreal.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "ROOT2REAL"
            packageVersion = "0.10.0"
            description = "Your roadmap as a daily dungeon run. Offline; your data stays on this computer."
            vendor = "ROOT//TO//REAL contributors"
            windows { menuGroup = "ROOT2REAL"; upgradeUuid = "2f6c0d3e-7d0b-4a3e-9d55-6a1c9b1e0f42" }
            // shortcut: jpackage on macOS refuses a major version of 0, so Mac builds say 1.0.0 until the app reaches 1.0.
            macOS { bundleID = "io.github.luffy016.roottoreal"; packageVersion = "1.0.0" }
        }
    }
}
