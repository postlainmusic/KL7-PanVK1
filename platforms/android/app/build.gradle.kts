import org.gradle.api.tasks.Copy
import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.coerceIn(1, 2000000000) ?: 1
val sourceRevision = System.getenv("GITHUB_SHA")?.takeIf { it.matches(Regex("[0-9a-f]{40}")) } ?: "local"
val previewKeyFile = System.getenv("POSTLAIN_SIGNING_FILE")?.takeIf { it.isNotBlank() }?.let(::File)
val previewKeyPassword = System.getenv("POSTLAIN_SIGNING_PASSWORD")
val previewKeyAlias = System.getenv("POSTLAIN_SIGNING_ALIAS")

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
        versionCode = buildNumber
        versionName = "0.2.0-preview.$buildNumber"
        buildConfigField("String", "POSTLAIN_SOURCE_SHA", "\"$sourceRevision\"")
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DBUILD_TESTING=OFF") }
        }
    }
    signingConfigs {
        if (previewKeyFile != null) {
            require(previewKeyFile.isFile && !previewKeyPassword.isNullOrBlank() &&
                !previewKeyAlias.isNullOrBlank()) {
                "Preview signing parameters incomplete; refusing to generate an invalid signature"
            }
            create("verifiedPreview") {
                storeFile = previewKeyFile
                storeType = "PKCS12"
                storePassword = previewKeyPassword
                keyAlias = previewKeyAlias
                keyPassword = previewKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (previewKeyFile != null) signingConfig = signingConfigs.getByName("verifiedPreview")
        }
    }
    buildFeatures { buildConfig = true }
    sourceSets.getByName("main").res.srcDir(layout.buildDirectory.dir("generated/res/postlain"))
    externalNativeBuild { cmake { path = file("../../../CMakeLists.txt") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

tasks.named("preBuild") { dependsOn(brandIcon) }
