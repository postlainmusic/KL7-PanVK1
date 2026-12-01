plugins { id("com.android.library") }
android {
    namespace = "com.postlain.kl7gpusystem.ui"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":platform-core"))
    implementation(project(":platform-experience"))
}
