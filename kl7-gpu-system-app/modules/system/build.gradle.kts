plugins { id("com.android.library") }
android {
    namespace = "com.postlain.kl7gpusystem.system"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":modules:android-host"))
    implementation(project(":modules:core"))
    implementation(project(":modules:storage"))
    implementation(project(":modules:updater"))
    implementation(project(":modules:gpu"))
}
