plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.postlain.kl7gpusystem.androidhost"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
val prebuiltPortableJar = providers.gradleProperty("POSTLAIN_PREBUILT_CORE_JAR").orNull
    ?.let { file(it).also { jar -> require(jar.isFile) { "Missing prebuilt portable Core: $jar" } } }
dependencies {
    // Java host references Kotlin portable policies. Supply prebuilt types only
    // to javac: FORGE Maven publishes the verified Core JAR exactly once.
    if (prebuiltPortableJar != null) {
        compileOnly(files(prebuiltPortableJar))
    }
    // Publicly expose the stable contract and UI types referenced by ConsoleHost.
    api(project(":modules:core"))
    api(project(":modules:ui"))
    // Storage owns Android-only PostlainLogger; keep the dependency one-way.
    implementation(project(":modules:storage"))
    api("androidx.documentfile:documentfile:1.1.0")
}
