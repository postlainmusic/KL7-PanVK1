plugins { id("org.jetbrains.kotlin.multiplatform") }

kotlin {
    // Only JVM bytecode for the Android APK is built today. No desktop application target.
    jvm()
    jvmToolchain(17)
    sourceSets {
        commonMain.dependencies { }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
