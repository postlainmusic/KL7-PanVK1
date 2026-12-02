# KL7 GPU device research, preserved before launcher rebuild

These notes consolidate earlier on-device measurements and analysis. They are historical observations, NOT a new hardware probe. For source detail, refer to the preserved original docs and diagnostics reports.

## Device identification
- Device: TECNO KL7; Android 14, API level 34; SoC MediaTek MT6789 / Helio G99; 8 GB RAM.
- GPU: Mali-G57 MC2, Valhall v9 Job Manager (JM); previously recorded GPU ID 0x90930010.
- Kernel: 5.10.237-android12-9-00014 (recorded 2025-09-17).
- Vendor Vulkan: API 1.1.177; driver 32.1.0; vendor Vulkan HAL: /vendor/lib64/hw/vulkan.mali.so.
- Kbase JM interface: r54p1; UAPI 11.46; previously inspected 33 ioctls.
- No-root device; existing banking-app compatibility is an important constraint.

## Previously recorded experiments
- Vulkan WSI surface and swapchain creation: PASS; R8G8B8A8_UNORM, 1024x540; 10 swapchain images reported.
- 1000-frame swapchain stress test: PASS; 8.445 ms average, 118.41 FPS, FIFO.
- Real-time 3D test: LOW setting 244.356 FPS observed on a specific internal benchmark scene (not representative of all games).
- PanVK shared library dlopen: PASS; this did NOT establish that PanVK was selected as the system swapchain driver.
- GTA V mobile experiment: vendor Vulkan 1.1 versus game requirement for Vulkan 1.3 dynamic rendering; logs also reported vkGetSwapchainImagesKHR result 5 and SIGTRAP. Do not interpret as proven fix.

## Retained original evidence
- docs/KL7-ANDROID-WSI-PORT.md
- docs/KL7-RUNTIME-TEST-2026-11-28.md
- docs/KL7-VULKAN-LOADER-PHASE2.md
- docs/KL7-GPU-SYSTEM-ROOTLESS-ROADMAP.md
- docs/panvk-kbase.md; docs/kbase-*.md
- docs/ota/real-device-acceptance-2026-11-30.md
- docs/engineering/reports/
- diagnostics/reports/ (historical device diagnostic files)
- feedback/ (historical screenshots and recording)

## Rebuild boundary
Driver source, Mesa source, Vulkan shader binaries, compiled libraries, build tooling, tests, and CI workflows from the old implementation were intentionally omitted from the new branch trees. The old commits remain in Git history. Device-generated files never committed to this repository cannot be recovered by this cleanup.
