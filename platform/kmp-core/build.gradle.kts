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

// Java ABI regression suites execute standalone JDK tests, so stage JVM runtime jars
// instead of falsely treating a Kotlin-compiled jar as self-contained.
tasks.register<Sync>("stagePortableJvmRuntime") {
    from(configurations.named("jvmRuntimeClasspath"))
    into(layout.buildDirectory.dir("portable-jvm-runtime"))
}
