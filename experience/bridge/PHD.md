# Adaptive Technology Bridge

- abi/: C99 technology bridge ABI 1.3. Android NativeActivity owns the app input queue, window and playback policy.
- src/: portable bridge runtime plus Android-only Vulkan WSI with persistent RGBA8 upload and SPIR-V module cache, instanced graphics and Vulkan timestamp query, AAudio PCM16, and AInputEvent translation.
- shaders/: Vulkan 1.0 instanced rectangle vertex/fragment GLSL.
- tools/: host-side deterministic GLSL SPIR-V embedding script.
- tests/: native portable ABI/ownership/error tests. Android API behavior is compiled against NDK; device GPU/audio/presentation execution must be tested separately.
- Technologies: actual Vulkan 1.0+ and VK_KHR_android_surface + swapchain, actual AAudio API 26+, Android NDK input events. Missing hardware/extensions are explicit failures, never fake success.
- ../CMakeLists.txt: independently compiled postlain_technology_bridge linked against public Experience ABI, with Android Vulkan/AAudio objects only on Android.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `abi/`
- `shaders/`
- `src/`
- `tests/`
- `tools/`
<!-- POSTLAIN-INVENTORY:END -->
