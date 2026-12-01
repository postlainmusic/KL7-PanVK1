plugins { `java-library` }
java { toolchain { languageVersion.set(JavaLanguageVersion.of(17)) } }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8"; options.release.set(17) }

// Preserve the old Java ABI while moving shared policies to Kotlin commonMain.
val prebuiltPortableJar = providers.gradleProperty("POSTLAIN_PREBUILT_CORE_JAR").orNull
    ?.let { file(it).also { jar -> require(jar.isFile) { "Missing prebuilt portable Core: $jar" } } }
dependencies {
    if (prebuiltPortableJar != null) {
        implementation(files(prebuiltPortableJar))
        implementation("org.jetbrains.kotlin:kotlin-stdlib:2.1.21")
    } else {
        implementation(project(":platform-kmp-core"))
    }
}
