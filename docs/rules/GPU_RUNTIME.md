# POSTLAIN KL7 GPU, Game Runtime and Data Analyzer Rules

**Separate future research/driver work from launcher APK build.** Device observations live in `research/gpu/` and `research/devices/`. Treat those as historical measurements, not real-time probes or guaranteed support.

## Target and driver
- Priority: TECNO KL7, Android 14 / SDK 34, ARM64, no root, Helio G99 MT6789, Mali-G57 MC2 Valhall JM, previously observed GPU ID `0x90930010`, kbase r54p1 UAPI 11.46, vendor Vulkan 1.1. Detect actual hardware/kernel/API at runtime.
- Keep driver-native sources, shader binaries and independent GPU build pipelines out of launcher APK. Signed device-specific native packages require exact ABI/API/driver eligibility. Never break stock Vulkan, Android launch, or banking app compatibility.
- Qualification states: DETECTED → COMPATIBLE → INSTALLED → LOADED → VERIFIED → ACTIVE, with FAILED/FALLBACK. LOADED (`dlopen`) does not mean Vulkan graphics, correct driver selection or gameplay.
- Verify actual Vulkan devices and WSI swapchain, shader/rendered frames, long-session stability, thermals, P95/P99 frametimes and driver provenance. Stock Vulkan tests are not PanVK performance evidence. No invented compatibility/FPS numbers.

## Runtime
- POSTLAIN-owned GAME RUNTIME, eventually integrated with Library. NGLauncher is reference only; do not claim launching another app via Intent is the engine, or copy proprietary/unlicensed components.
- Initial target GTA V based on user-owned game files. Runtime needs actual executable path and working graphics/input/audio/filesystem bridges, adaptive KL7 presets with manual adjustment and transparent failure reasons. A Play button or successful scan is not game execution.
- Separate emulator support into a later project. Detect required Vulkan 1.3/dynamic rendering honestly; never claim bypass from vendor Vulkan 1.1 without verified implementation.

## Analyzer
- Index user-approved very large game directories incrementally without uploading or fully decompressing files into RAM. Read metadata, supported signatures/tables/manifests, real thumbnails and textures only when parser support exists.
- Bound archives, prevent traversal/decompression bombs, support resumable scans, corruption reports and encrypted/unsupported-format limitations. Preserve input files and saves byte-for-byte. Store cache/index separate from Games.
- Privacy-protected two-way diagnostics may run authenticated allowlisted tests with user-visible controls; never arbitrary remote commands or exfiltration.
