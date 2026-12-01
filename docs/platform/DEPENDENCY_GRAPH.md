# Android module dependency graph (source-level, 2026-12-02)

This diagram describes Gradle **compile-time** dependencies, not runtime calls. It is a design inventory, **not tested evidence**.

```text
platform/kmp-core      platform/core      platform/experience
       \                   |                   /
        +-------- modules/core (Android contracts/bridges)
                             |
       +---------------------+--------------------+
       |                                          |
   modules/ui                               modules/android-host
 (views + config)                     (ConsoleHost + lifecycle)
       |                                          |
       +--------------------> android-host <-------+
                                                 ^
                      home / library / system ----+
                                                 |
                       app (composition root) ---+
```

- `:modules:core` depends on `platform-kmp-core`, `platform-core`, and `platform-experience`; it does not compile against feature modules or Android-host.
- `:modules:ui` depends on `platform-core` and `platform-experience`, never on the Activity host.
- `:modules:android-host` depends on `:modules:core` and `:modules:ui`.
- Home, Library and System retain explicit `:modules:android-host` and `:modules:core` dependencies because their Java interfaces currently accept `ConsoleHost`. This reverse host dependency is **known migration debt**, not full layer isolation.
- Background depends on Artwork; Home depends on UI, Background and Artwork. Library depends on Updater and Storage. System depends on Storage, Updater and GPU. Updater depends on Core, UI and Storage; Storage depends on Core. Other feature modules are independent unless declared by Gradle.
- `:app` composes the fourteen active Android AARs. CINEMA source remains preserved but is `SUSPENDED` and not included in Gradle/APK.
- POSTLAIN FORGE builds source-keyed module AARs and binary-only APK assembly; it must include the `android-host` AAR and preserve dependency POM edges.

## Target separation

The intended target is portable Core contracts, independently reusable UI contracts, Android adapters and feature modules that **do not reference** `ConsoleHost` at compile time. Achieving that last step requires extracting the screen-facing host API; file relocation alone does not prove full inversion.

See [CORE / UI / ANDROID / MODULES](../architecture/CORE_UI_ANDROID_MODULES.md).
