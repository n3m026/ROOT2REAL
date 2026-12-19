// The admissions tracker's logic: read and write the Excel workbook, validate it, and work out readiness,
// calendar events and reminders. Pure Kotlin, shared by Android, iOS and desktop; no network code.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    jvm()
    iosArm64()
    iosSimulatorArm64()

    compilerOptions { optIn.add("kotlin.time.ExperimentalTime"); freeCompilerArgs.add("-Xexpect-actual-classes") }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.serialization.json)
            api(libs.datetime)
        }
        jvmTest.dependencies { implementation(libs.kotlin.test) }
    }
}
