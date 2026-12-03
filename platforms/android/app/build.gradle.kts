import org.gradle.api.tasks.Copy

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val brandIcon by tasks.registering(Copy::class) {
    from(rootProject.file("../../assets/branding/appicon.png"))
    into(layout.buildDirectory.dir("generated/res/postlain/drawable-nodpi"))
    rename { "postlain_icon.png" }
}

android {
    namespace = "com.postlain.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.postlain.launcher.dev"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0-dev"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DBUILD_TESTING=OFF") }
        }
    }
    sourceSets.getByName("main").res.srcDir(layout.buildDirectory.dir("generated/res/postlain"))
    externalNativeBuild { cmake { path = file("../../../CMakeLists.txt") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

tasks.named("preBuild") { dependsOn(brandIcon) }
