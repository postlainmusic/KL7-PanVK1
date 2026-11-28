# KL7 PanVK Physical-Device Runtime Test Report

**Test date:** 2026-11-28  
**Device:** TECNO KL7  
**GPU:** ARM Mali-G57 MC2  
**GPU vendor/device IDs:** `0x13b5 / 0x90930010`  
**Android:** 14 / API 34  
**Driver package:** `kl7-panvk-android-arm64.zip`  
**ICD:** `panfrost_icd.armv8.json`  
**Execution environment:** Termux, loading the test ICD and preloading Android `libbinder_ndk.so`

## Results

| Test | Result | Evidence |
|---|---|---|
| Open `/dev/mali0` | PASS | Device node opened from Termux |
| PanVK ICD loading | PASS | ICD entry points loaded |
| Physical-device enumeration | PASS | Mali-G57 MC2 identified |
| Logical device and queue creation | PASS | Vulkan device created, compute/graphics queue obtained |
| Empty command submission | PASS | Queue submission and fence wait completed |
| Compute shader | PASS | 4,096 storage-buffer values transformed and read back; 0 mismatches |
| Compute repeatability | PASS | 10/10 independent executions |
| Offscreen graphics | PASS | Full-screen triangle rendered to 64x64 RGBA8 image |
| Graphics pixel verification | PASS | 4,096/4,096 pixels matched RGBA `64,128,191,255` |
| Graphics repeatability | PASS | 10/10 independent executions |
| Mixed compute + graphics | PASS | 10/10 sequential rounds; each round ran both tests |

## Runtime invocation notes

The test environment used the extracted package-local libraries and ICD manifest:

- `LD_LIBRARY_PATH` included the package `lib64` directory and Termux libraries.
- `VK_DRIVER_FILES` and `VK_ICD_FILENAMES` pointed to the package ICD manifest.
- `LD_PRELOAD=/system/lib64/libbinder_ndk.so` was required for Android native-window dependency resolution in this Termux setup.

## Limitations and warnings

- PanVK prints that it is **not a conformant Vulkan implementation**. No Vulkan Conformance Test Suite (CTS) was run.
- The tests ran through the Termux Vulkan loader, not Android's system Vulkan loader. `VK_KHR_swapchain` was not exposed in that Termux test configuration. This does **not** establish that the Android WSI path is missing.
- The build was configured with `-Dplatforms=android`, and the driver advertises `VK_ANDROID_native_buffer`. Android's platform Vulkan loader implements the Android surface/swapchain WSI extensions and coordinates `ANativeWindow`.
- Android normally discovers hardware Vulkan drivers through the Vulkan HAL (`hw_get_module` with the `vulkan` module ID). The standard Android loader does not provide a general rootless `VK_DRIVER_FILES` override for arbitrary custom ICDs. A compatible app/launcher-level custom-driver loading mechanism or system HAL integration is required before a real Android presentation test can use this build.
- Display presentation, Android surface integration, and real application window rendering are therefore **not yet validated**.
- Mesa reported that Gralloc does not support `lock_ycbcr` and that it was using a fallback Gralloc implementation. Video-buffer interoperability is not validated.
- These tests establish successful execution for the listed workloads on this specific device and build. They do not prove long-duration thermal stability, broad application compatibility, or production readiness.

## Safety

This report concerns an isolated Termux test setup. It does not authorize replacing the system/vendor Vulkan driver, changing vendor partitions, or flashing the package.
