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
    val active = listOf(
        "artwork", "audio", "background", "boot", "core", "data",
        "gpu", "home", "library", "storage", "system", "ui", "updater"
    )
    val binaryCoordinates = providers.gradleProperty("POSTLAIN_FORGE_COORDINATES").orNull
    if (binaryCoordinates != null) {
        // Binary-only APK. All 13 first-party Android libraries come from the
        // verified, source-keyed Maven repository; no module Gradle source tasks.
        val coordinateFile = file(binaryCoordinates)
        require(coordinateFile.isFile) { "Missing FORGE coordinates: $coordinateFile" }
        val props = java.util.Properties().also { properties ->
            coordinateFile.inputStream().use { properties.load(it) }
        }
        active.forEach { module ->
            val coordinate = requireNotNull(props.getProperty("module.$module")) {
                "Missing binary coordinate for $module"
            }
            implementation(coordinate)
        }
    } else {
        // Local IDE builds retain Gradle's original project-source dependency mode.
        // Feature modules are explicit application dependencies. Core no longer
        // exports their types as API, even in local source mode.
        active.forEach { module ->
            implementation(project(":modules:$module"))
        }
    }
}
