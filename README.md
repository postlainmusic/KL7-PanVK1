# KL7 PanVK

> **POSTLAIN development agents and contributors: Read [POSTLAIN_RULES.md](POSTLAIN_RULES.md) before any task.** The repository uses one default development branch and requires cleanup of one-time workflows.

[![PC workflow](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-windows-poc.yml/badge.svg?branch=postlain-console-v4)](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-windows-poc.yml)
[![Android workflow](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-build.yml/badge.svg?branch=postlain-console-v4)](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-build.yml)
[![GPU workflow](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-gpu-driver.yml/badge.svg?branch=postlain-console-v4)](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-gpu-driver.yml)

Read [the repository rules](POSTLAIN_RULES.md) before building. In GitHub Actions,
open **(PC) POSTLAIN**, **(ANDROID) POSTLAIN**, or **(GPU) POSTLAIN** and select **Run workflow**.
[![Latest Release](https://img.shields.io/github/v/release/postlainmusic/KL7-PanVK1?include_prereleases&label=latest%20release)](https://github.com/postlainmusic/KL7-PanVK1/releases/latest)

Experimental Mesa PanVK JM build targeting **TECNO KL7 / MediaTek MT6789 / Mali-G57 MC2**.

> **Status:** Experimental PanVK build has passed real compute-shader execution and offscreen graphics rasterization on a physical TECNO KL7 (Mali-G57 MC2). This is not a Vulkan-conformant driver and is not a validated replacement for the stock vendor driver. Android native-window presentation and application compatibility remain unverified. The current runtime tests used the Termux Vulkan loader, so its missing `VK_KHR_swapchain` must not be interpreted as proof that the Android WSI path is absent. Android normally discovers hardware Vulkan drivers through its Vulkan HAL; `VK_DRIVER_FILES` is not a general rootless override for the system loader. A compatible app/launcher-level custom-driver loading path or system HAL integration is needed for a real Android presentation test.

## Download

**[Download the latest release](https://github.com/postlainmusic/KL7-PanVK1/releases/latest)**

On the release page, two packages will be provided:

- **`kl7-panvk-android-arm64.zip`** + checksum: diagnostic package with relocatable ICD manifest for Termux testing.
- **`kl7-panvk-launcher.zip`** + checksum: launcher-import package containing `meta.json`, `libvulkan_panfrost.so`, and its bundled `libdrm.so` dependency. Import only into a launcher that explicitly supports custom Mali PanVK drivers (for example, GameNative-Mali). Do not extract this package before importing.

- Target GPU: Mali-G57 MC2
- GPU ID: `0x90930010`
- SoC: MediaTek MT6789
- Android build target: API 34 / ARM64
- Backend: PanVK JM with KBase
- Package: `libvulkan_panfrost.so`, `libdrm.so`, and relocatable Vulkan ICD manifest

## Package checksum

SHA-256:

```text
26bf597ce3e8fa59345c2580d3c4a6fccb8e701311b7b84f7cc4bb031648ce14
```

## Test status

| Check | Result |
|---|---|
| Android ARM64 compilation | Passed |
| Package and ELF inspection | Passed |
| ICD manifest packaging | Passed |
| KL7 `/dev/mali0` access | Passed |
| Vulkan physical-device detection | Passed (Mali-G57 MC2, ID `0x90930010`) |
| Logical device and queue creation | Passed |
| Empty queue submission and fence wait | Passed |
| Real compute shader + storage-buffer readback | Passed; 10/10 repeated runs |
| Offscreen graphics pipeline + triangle rasterization | Passed; 10/10 repeated runs; 4,096/4,096 pixels verified |
| Sequential mixed compute + graphics workload | Passed; 10/10 rounds |
| Android native-buffer capability | Advertised (`VK_ANDROID_native_buffer`) |
| Launcher package format | Built into CI; launcher import not yet tested |
| Android swapchain / display presentation | Not yet tested with Android system Vulkan loader and a native window |
| Vulkan Conformance Test | Not run; driver reports non-conformant status |

## Safety

This is a **development/test package**, not a flashable ZIP or automatic installer. Do not overwrite Android system or vendor Vulkan libraries. Runtime results apply only to the tested KL7 device, software build, and workloads; they do not establish Vulkan conformance, swapchain support, thermal stability, or compatibility with arbitrary Android applications.

## Build

The Android ARM64 build is automated with [GitHub Actions](https://github.com/postlainmusic/KL7-PanVK1/actions).
