plugins { id("com.android.library") }
android {
    namespace = "com.postlain.kl7gpusystem.androidhost"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    // Publicly expose the stable contract and UI types referenced by ConsoleHost.
    api(project(":modules:core"))
    api(project(":modules:ui"))
    // Storage owns Android-only PostlainLogger; keep the dependency one-way.
    implementation(project(":modules:storage"))
    api("androidx.documentfile:documentfile:1.1.0")
}
