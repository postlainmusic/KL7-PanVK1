plugins { `java-library` }
java { toolchain { languageVersion.set(JavaLanguageVersion.of(17)) } }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8"; options.release.set(17) }

// Preserve the old Java ABI while moving shared policies to Kotlin commonMain.
dependencies { implementation(project(":platform-kmp-core")) }
