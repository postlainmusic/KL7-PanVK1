plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.postlain.kl7gpusystem.core"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
val prebuiltPortableJar = providers.gradleProperty("POSTLAIN_PREBUILT_CORE_JAR").orNull
    ?.let { file(it).also { jar -> require(jar.isFile) { "Missing prebuilt portable Core: $jar" } } }
dependencies {
    if (prebuiltPortableJar != null) {
        // The standalone portable Core is shipped once through its verified FORGE Maven JAR.
        // Local file implementation/api dependencies are embedded in Android AARs.
        compileOnly(files(prebuiltPortableJar))
        api("org.jetbrains.kotlin:kotlin-stdlib:2.1.21")
    } else {
        api(project(":platform-kmp-core"))
    }
    api(project(":platform-core"))
    api(project(":platform-experience"))
    // Compatibility AAR only. No Android implementation or feature code resides
    // here: platform KMP/JVM owns portable logic, Android Host owns adapters,
    // and Storage owns the Android-specific logger.
}


kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
