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
dependencies {
    api(project(":platform-kmp-core"))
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
