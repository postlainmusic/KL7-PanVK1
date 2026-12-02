# DRIVER BUILD ONLY | KL7 GPU research and future builds

**Scope:** self-contained TECNO KL7 GPU/driver work and recorded experiments. This directory is not part of Android launcher APK compilation, release numbering or dependencies. Creating this folder does **not** create a working driver build or standalone CI workflow.

## Ownership
- Record and preserve prior real-device measurements in [research/](research/), including original kbase/Vulkan/WSI notes, logs summarized in documents and historical test failures. Never substitute simulated tests for device evidence.
- Future driver-specific source, tools, shaders, native dependencies and CI belong in this scope only when separately approved. Do not add links from the launcher Android app build into this folder; GPU changes must not trigger APK rebuilds.
- Separate GPU standalone versioning and artifacts from launcher releases. A driver change does not imply an APK change. Device-specific standalone build workflows may be created later only with explicit authorization.

## Hardware, safety, verification
- First target TECNO KL7 Android 14, non-root, MT6789/Helio G99, Mali-G57 MC2 Valhall JM. Recorded kbase r54p1 UAPI 11.46 and Vulkan 1.1.177 are **historical**, not guaranteed current device state.
- Verify hardware/kernel/vendor driver and ABI dynamically; keep safe stock Vulkan fallback. Do not root, alter unrelated system apps or damage banking app operation.
- Driver qualification: DETECTED → COMPATIBLE → INSTALLED → LOADED → VERIFIED → ACTIVE, with FAILED/FALLBACK and recorded reasons. `dlopen`, import, stock Vulkan rendering or simulated bench alone do not prove active PanVK.
- Demonstrate actual Vulkan device selection, WSI, rendered scene, stability, P95/P99 frametimes, memory/thermal impact and game behavior before claiming qualified performance. No invented FPS or Vulkan 1.3 compatibility.

## Game Runtime and analyzer (research, not present implementation)
- POSTLAIN-owned game runtime is a future independent project; NGLauncher remains reference only and its proprietary source must not be copied.
- GTA V observations reveal missing Vulkan 1.3 dynamic rendering on the vendor 1.1 driver and prior swapchain/SIGTRAP failures; no proven fix. A game scan or Play button is not gameplay.
- Analyze large, user-permitted game datasets incrementally with bounded memory and archive safety; never modify originals or upload private files. Ensure authenticated, allowlisted diagnostics and proper licenses.
- Respect [general security requirements](../docs/rules/SECURITY_AND_ACCEPTANCE.md) and [root engineering rules](../docs/rules/POSTLAIN_RULES.md).
