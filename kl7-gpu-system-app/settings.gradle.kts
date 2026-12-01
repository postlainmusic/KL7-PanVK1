pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "KL7-GPU-SYSTEM"
include(":app")

include(":modules:core")
include(":modules:boot")
include(":modules:background")
include(":modules:home")
// Cinema source is preserved but suspended, not part of this Gradle build.
include(":modules:library")
include(":modules:system")
include(":modules:audio")
include(":modules:ui")
include(":modules:gpu")
include(":modules:data")
include(":modules:storage")
include(":modules:updater")
include(":modules:artwork")

// Portable Kotlin commonMain foundation. The JVM artifact is consumed only by Android.
include(":platform-kmp-core")
project(":platform-kmp-core").projectDir = file("../platform/kmp-core")

// Shared JDK-only legacy platform contracts; not an Android SDK module.
include(":platform-core")
project(":platform-core").projectDir = file("../platform/core")

include(":platform-experience")
project(":platform-experience").projectDir = file("../platform/experience")
