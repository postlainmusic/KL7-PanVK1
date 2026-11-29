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

The dependency graph is directional: each screen module -> core -> background/boot/audio/ui. System also uses gpu; data owns Room. Core provides the shared ConsoleHost while :app binds features via its MainActivity subclass. MAIN keeps the same shared background instance across all tabs. The Java package stays stable to preserve JNI, while each Gradle module has its own namespace.

Cache: Gradle compiled AAR intermediates and task outputs are reused for unchanged modules, and exact-source native PanVK libraries are reused via their own cache. A fresh APK is still packaged and signed each build. Do not manually zip source modules into APKs.
