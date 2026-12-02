plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.postlain.kl7gpusystem.storage"; compileSdk = 35; defaultConfig { minSdk = 29 }; compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 } }
dependencies { implementation("androidx.documentfile:documentfile:1.1.0") }

// Android logging is owned by Storage; portable Core has no Android logger.
dependencies { implementation(project(":modules:core")) }


kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
