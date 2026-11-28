# KL7 PanVK

[![Android ARM64 Build](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/kl7-android-arm64.yml/badge.svg?branch=kl7-panvk-cloud-build-20261128)](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/kl7-android-arm64.yml)
[![Latest Release](https://img.shields.io/github/v/release/postlainmusic/KL7-PanVK1?include_prereleases&label=latest%20release)](https://github.com/postlainmusic/KL7-PanVK1/releases/latest)

Experimental Mesa PanVK JM build targeting **TECNO KL7 / MediaTek MT6789 / Mali-G57 MC2**.

> **Status:** CI build and package completed. Physical-device Vulkan runtime validation is still pending. This is not yet a confirmed working replacement for the stock vendor driver.

## Download

**[Download the latest release](https://github.com/postlainmusic/KL7-PanVK1/releases/latest)**

On the release page, download **`kl7-panvk-android-arm64.zip`** and **`kl7-panvk-android-arm64.zip.sha256`**. Extract the ZIP on the device for testing.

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
| KL7 KBase device access | Not yet tested |
| Vulkan device creation on KL7 | Not yet tested |
| GPU job submission on KL7 | Not yet tested |

## Safety

This is a **development/test package**, not a flashable ZIP or automatic installer. Do not overwrite Android system or vendor Vulkan libraries. Device-side KBase ABI compatibility, permissions, Vulkan device creation, and actual GPU job submission must be validated on the target phone first.

## Build

The Android ARM64 build is automated with [GitHub Actions](https://github.com/postlainmusic/KL7-PanVK1/actions).
