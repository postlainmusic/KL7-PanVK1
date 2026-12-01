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
include(":modules:cinema")
include(":modules:library")
include(":modules:system")
include(":modules:audio")
include(":modules:ui")
include(":modules:gpu")
include(":modules:data")
include(":modules:storage")
include(":modules:updater")
include(":modules:artwork")

// Shared JDK-only platform contracts; not an Android SDK module.
include(":platform-core")
project(":platform-core").projectDir = file("../platform/core")

include(":platform-experience")
project(":platform-experience").projectDir = file("../platform/experience")
