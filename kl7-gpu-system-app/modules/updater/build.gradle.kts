plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.postlain.kl7gpusystem.updater"; compileSdk = 35; defaultConfig { minSdk = 29 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }

dependencies {
    implementation(project(":modules:core"))
    implementation(project(":platform-core"))
    implementation(project(":modules:ui"))
    implementation(project(":modules:storage"))
}
