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
    // CI always assembles against the verified, owner-frozen Cinema AAR.
    // Local source fallback is only for explicit development outside FORGE.
    val frozenCinemaAar = providers.gradleProperty("POSTLAIN_FROZEN_CINEMA_AAR").orNull
        ?.let { file(it).also { aar -> require(aar.isFile) { "Missing frozen Cinema artifact: $aar" } } }
    if (frozenCinemaAar != null) {
        implementation(files(frozenCinemaAar))
        // AAR files do not carry transitive dependency metadata; retain Cinema's runtime deps.
        implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
        implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
        implementation("org.videolan.android:libvlc-all:3.6.5")
    } else {
        implementation(project(":modules:cinema"))
    }
    implementation(project(":modules:library"))
    implementation(project(":modules:system"))
    implementation(project(":modules:data"))
    // Media3 1.5.1 supports compileSdk 35 and stays compatible with AGP 8.7.3.
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
}
