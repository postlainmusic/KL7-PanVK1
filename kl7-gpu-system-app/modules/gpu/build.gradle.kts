plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.postlain.kl7gpusystem.gpu"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
