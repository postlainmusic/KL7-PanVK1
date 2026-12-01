plugins { id("com.android.library") }
android {
    namespace = "com.postlain.kl7gpusystem.background"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { api(project(":modules:artwork")); implementation(project(":platform-experience")) }
