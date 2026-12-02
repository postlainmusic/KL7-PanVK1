plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.postlain.kl7gpusystem.system"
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
    // The verified Portable Core JAR is a single Maven runtime owner in FORGE.
    // Feature adapters only need its types at compile time.
    if (prebuiltPortableJar != null) compileOnly(files(prebuiltPortableJar))
    implementation(project(":modules:core"))
    implementation(project(":modules:ui"))
    implementation(project(":modules:storage"))
    implementation(project(":modules:updater"))
    implementation(project(":modules:gpu"))
}


kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
