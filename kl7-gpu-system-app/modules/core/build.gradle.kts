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
    api(project(":modules:boot"))
    api(project(":modules:background"))
    api(project(":modules:audio"))
    api(project(":modules:ui"))
    api(project(":modules:storage"))
    api(project(":modules:updater"))
    implementation("androidx.documentfile:documentfile:1.1.0")
}
