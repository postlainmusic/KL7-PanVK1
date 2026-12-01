plugins { id("com.android.library") }
android {
    namespace = "com.postlain.kl7gpusystem.core"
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
    if (prebuiltPortableJar != null) {
        api(files(prebuiltPortableJar))
        api("org.jetbrains.kotlin:kotlin-stdlib:2.1.21")
    } else {
        api(project(":platform-kmp-core"))
    }
    api(project(":platform-core"))
    api(project(":platform-experience"))
    // ConsoleHost still uses feature implementations. Keep the compile edges
    // until the host is extracted, but do not export them as Core public API.
    implementation(project(":modules:boot"))
    implementation(project(":modules:background"))
    implementation(project(":modules:audio"))
    implementation(project(":modules:ui"))
    implementation(project(":modules:storage"))
    implementation(project(":modules:updater"))
    implementation("androidx.documentfile:documentfile:1.1.0")
}
