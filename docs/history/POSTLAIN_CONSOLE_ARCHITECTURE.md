# POSTLAIN modular APK

One branch, one APK workflow. :app is the only APK packager. The source is split into real Android Gradle library modules.

- `:modules:core`
- `:modules:boot`
- `:modules:background`
- `:modules:home`
- `:modules:cinema`
- `:modules:library`
- `:modules:system`
- `:modules:audio`
- `:modules:ui`
- `:modules:gpu`
- `:modules:data`

The portable domain foundation is `platform/kmp-core` plus `platform/core` and `platform/experience`. The Android contract facade is `:modules:core`. The presentation-only Java views and experience configuration are in `:modules:ui`; the concrete Android Activity `ConsoleHost`, lifecycle/diagnostic/foundation coordination and permissions are in `:modules:android-host`. `:app` is the composition root with `MainActivity` and its injected `AppFeaturePort`.

The current feature screens in home/library/system still use the `ConsoleHost` API, so their Gradle edges point to `:modules:android-host`. That residual compile-time host coupling is **not** a portable UI contract or complete inversion. It must be replaced by typed host-facing APIs before claiming full `Android -> Modules` independence. The existing Java package and JNI symbols remain stable. CINEMA stays excluded from Gradle/APK.

Cache: Gradle compiled AAR intermediates and task outputs are reused for unchanged modules, and exact-source native PanVK libraries are reused via their own cache. A fresh APK is still packaged and signed each build. Do not manually zip source modules into APKs.
