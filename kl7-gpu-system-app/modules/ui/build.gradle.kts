plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.postlain.kl7gpusystem.ui"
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
    api(project(":platform-core"))
    implementation(project(":platform-experience"))
    // PortableCorePolicy is referenced directly by PostlainExperienceConfig.
    if (prebuiltPortableJar != null) {
        // The standalone portable Core is shipped once through its verified FORGE Maven JAR.
        // Local file implementation/api dependencies are embedded in Android AARs.
        compileOnly(files(prebuiltPortableJar))
        implementation("org.jetbrains.kotlin:kotlin-stdlib:2.1.21")
    } else {
        implementation(project(":platform-kmp-core"))
    }
}
