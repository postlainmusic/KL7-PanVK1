# KL7 GPU SYSTEM: Rootless Integration Roadmap

**Target device:** TECNO KL7, Android 14 / API 34, MediaTek MT6789, Mali-G57 MC2 (GPU ID 0x90930010)  
**Current driver base:** Mesa PanVK ARM64 build on branch `kl7-panvk-cloud-build-20261128`

## Product objective

Build an installable Android application named **KL7 GPU SYSTEM** that integrates the tested PanVK driver as deeply as Android permits on a stock, non-rooted device. The APK is the control plane, not merely a benchmark screen. It should own a private native runtime, driver files, diagnostics, workload runner, compatibility checks, and a safe fallback to the stock Android graphics stack.

The project must never claim to replace Android's system Vulkan driver unless the device firmware actually loads the driver through its Vulkan HAL.

## Facts established on the physical KL7

The 2026-11-28 Termux report establishes:
- `/dev/mali0` can be opened from the test environment.
- PanVK loads and enumerates the Mali-G57 MC2.
- Vulkan device/queue creation and queue submission work.
- Compute readback: 4096 values, zero mismatches, 10/10 runs.
- Offscreen RGBA8 rendering: 4096/4096 pixels match, 10/10 runs.
- Sequential compute + graphics: 10/10 runs.

It does **not** establish Android system-loader integration, Android surface/swapchain presentation, compatibility with arbitrary games, Vulkan CTS conformance, or thermal stability. The current test used Termux's loader and `LD_PRELOAD=/system/lib64/libbinder_ndk.so`.

## Android boundary: what rootless can and cannot do

Android's Vulkan loader discovers the system hardware driver through the Vulkan HAL, normally from vendor driver locations. The stock loader is part of the OS. An ordinary APK cannot write the vendor HAL, replace `/system/lib64/libvulkan.so`, change linker configuration, or make all unrelated applications load a private ICD.

Android does permit an application to ship Vulkan layers in its own APK. Those layers are loaded in that application's linker namespace. On production non-rooted devices, Android prohibits injecting external code into unrelated non-debuggable processes. A layer is an interception/diagnostic mechanism, not a replacement for the GPU driver.

Android linker namespaces also constrain which shared libraries a process can load. The runtime therefore must be built and tested as a coherent Android ARM64 package, rather than assuming Termux's library paths and environment variables carry over to an APK.

## Chosen architecture

### A. KL7 GPU SYSTEM APK (control plane)
- Native Android app with a clean device/driver dashboard.
- Detect Android version, ABI, SoC/GPU identity, kernel driver node access, Vulkan system capabilities, and available memory.
- Install/update its own driver payload in app-private storage; verify SHA-256 before loading.
- Run native diagnostics and benchmarks in an isolated process.
- Show driver state, test history, logs, compatibility status, and safe stock-driver fallback.
- No root requirement; no writes to system/vendor partitions.

### B. Private PanVK runtime (execution plane)
- Package PanVK, the exact required Mesa runtime dependencies, ICD metadata, and a compatible Vulkan loader/runtime in the APK.
- Load the private runtime only inside KL7 GPU SYSTEM's own process or a dedicated child process.
- First reproduce existing compute and offscreen graphics tests from an APK process.
- Then implement Android `ANativeWindow` presentation and validate surface/swapchain support.
- Keep system Vulkan and stock applications untouched.

### C. Compatibility bridge (optional, capability-gated)
- Support only explicitly compatible launchers/apps that provide a documented custom-driver loading path.
- Detect and report when a launcher can load a custom driver package; do not assume every launcher can.
- Investigate app-owned Vulkan layers for diagnostics/interception within KL7 GPU SYSTEM and any app that bundles the layer itself.
- Do not promise injection into arbitrary third-party apps or games on a stock non-rooted production device.

### D. Firmware integration (not available under current constraints)
True system-wide driver selection requires OEM/vendor integration into the Vulkan HAL and compatible vendor/system libraries, or privileged system-level modifications. This is outside the current no-root/no-unlock constraint and is not a prerequisite for the rootless product.

## Delivery gates

1. **APK-native load gate:** A debug/release APK launches on the KL7, detects the Mali GPU, loads the packaged PanVK runtime in its own process, and records the exact loader/driver/dependency result.
2. **Compute gate:** Re-run the physical-device 4096-value compute test from the APK process with zero mismatches and repeatability evidence.
3. **Graphics gate:** Re-run offscreen graphics from the APK process, then render to an Android `ANativeWindow` with verified presentation.
4. **Stability gate:** Repeated mixed workloads, process lifecycle, suspend/resume, memory pressure, and thermal monitoring; no system driver modification.
5. **Integration gate:** Validate only named launchers with documented custom-driver support. Publish per-app compatibility rather than a blanket promise.
6. **Release gate:** Signed APK, reproducible CI build, checksums, install/uninstall instructions, crash-safe fallback, and a clear experimental warning.

## Non-negotiable safety rules

- Never overwrite or delete stock Vulkan libraries.
- Never write to `/system`, `/vendor`, `/product`, `/odm`, or boot images.
- Never require root for the rootless build.
- Never report a test as passed unless it ran on the physical KL7 in the APK/runtime path being claimed.
- Preserve the existing working Termux diagnostic package as a known-good baseline.
