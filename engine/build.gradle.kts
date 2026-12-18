// The roadmap engine: pure Kotlin, no UI, shared by Android, iOS and desktop (03-architecture §3.3).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    jvm()          // desktop, tests, and the Android app
    iosArm64()     // iPhone
    iosSimulatorArm64()
    iosX64()

    compilerOptions { optIn.add("kotlin.time.ExperimentalTime"); freeCompilerArgs.add("-Xexpect-actual-classes") }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.serialization.json)
            api(libs.datetime)
            implementation(libs.okio)
        }
        jvmTest.dependencies { implementation(libs.kotlin.test) }
    }
}
