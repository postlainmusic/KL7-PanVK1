# POSTLAIN Android Product Host
- `build.gradle`, `settings.gradle`, `CMakeLists.txt`: independent arm64 API26+ Product Developer Preview.
- `src/main/AndroidManifest.xml`, `src/main/res/values/styles.xml`: user-consented HOME capability.
- `src/main/java/com/postlain/launcher/PostlainActivity.java`: owner-thread lifecycle, sizing, native frame clock, input, local font atlas and error diagnostics.
- `src/main/cpp/product_android.cpp`: JNI bootstrap stage codes, retained ANativeWindow lease and CPU Composition presentation.
- `ANDROID_PRODUCT_RULES.md`: Surface and safety invariants.
This preview uses CPU RGBA8 Composition into ANativeWindow, not a Vulkan-present acceptance claim.
