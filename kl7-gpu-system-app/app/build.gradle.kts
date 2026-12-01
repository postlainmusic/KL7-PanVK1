plugins { id("com.android.application") }

android {
    namespace = "com.postlain.kl7gpusystem"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.postlain.kl7gpusystem"
        minSdk = 29
        targetSdk = 35
        versionCode = providers.gradleProperty("APP_VERSION_CODE").orElse("8").get().toInt()
        versionName = providers.gradleProperty("APP_VERSION_NAME").orElse("1.0.0-console-alpha").get()
        externalNativeBuild {
            cmake { cppFlags += listOf("-std=c++17", "-Wall", "-Wextra") }
        }
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        create("ciDebug") {
            storeFile = file("ci-debug.keystore")
            storePassword = "kl7kl7dev"
            keyAlias = "kl7-ci"
            keyPassword = "kl7kl7dev"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("ciDebug")
        }
    }

    externalNativeBuild {
        cmake { path = file("src/main/cpp/CMakeLists.txt") }
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation(project(":modules:core"))
    implementation(project(":modules:home"))
    implementation(project(":modules:library"))
    implementation(project(":modules:system"))
    implementation(project(":modules:data"))
}
