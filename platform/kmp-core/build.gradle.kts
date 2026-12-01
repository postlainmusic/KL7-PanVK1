plugins { id("org.jetbrains.kotlin.multiplatform") }

kotlin {
    // JVM is consumed by Android; linuxX64 compiles/tests Core independently of Android.
    jvm()
    linuxX64()
    jvmToolchain(17)
    sourceSets {
        commonMain.dependencies { }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}

// Keep Java ABI regression classpaths intact.
tasks.register<Sync>("stagePortableJvmRuntime") {
    from(configurations.named("jvmRuntimeClasspath"))
    into(layout.buildDirectory.dir("portable-jvm-runtime"))
}
