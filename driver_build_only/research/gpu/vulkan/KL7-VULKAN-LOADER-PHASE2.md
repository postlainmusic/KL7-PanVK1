# KL7 Phase 2 — Vulkan loader research

Status: ownership established; driver-only remedy not established. No build requested.

## Device evidence
TECNO KL7 Android 14 production user build, ro.debuggable=0, external launcher not debuggable. Imported PanVK HAL opens; ten successful ANB image creations (1352x600, format 37), then VK_INCOMPLETE. Setting both refresh preferences to 60 Hz did not change this count. Actual in-game refresh was not measured. SurfaceFlinger has six framebuffer buffers, but that queue is not evidence of the game's minimum undequeued count. Prior caller audit reports capacity eight.

## Upstream source review
- https://github.com/bylaws/libadrenotools/blob/master/src/driver.cpp : unique load of system libvulkan, custom HAL parameters; not a replacement loader API.
- https://android.googlesource.com/platform/frameworks/native/+/b9e96bf461e442aaf4233c956273397e4b6d3810/vulkan/libvulkan/swapchain.cpp : legacy count calculation uses requested images and native-window minimum undequeued buffers before driver gralloc usage callbacks.
- https://android.googlesource.com/platform/frameworks/native/+/20dd0bf9318a30489fda8c92e440077649bc7b6e/vulkan/libvulkan/swapchain.cpp : alternative newer count policy separates buffer allocation from exposed image count. Neither source revision is verified as TECNO firmware.
- https://docs.vulkan.org/refpages/latest/refpages/source/vkGetSwapchainImagesKHR.html : insufficient capacity correctly returns VK_INCOMPLETE.

## Decision
Do not patch Mesa WSI enumeration, truncate images, fake success, or change third-party APKs. Standard HAL callbacks do not offer a supported override for the loader's image count. Extra ZIP libraries alone do not replace the loader. Ordinary debug-layer route is blocked by production configuration unless an explicit application opt-in exists; manifest opt-in remains unverified.

## Phase 3 gate
First verify exact vendor loader behavior and supported caller configuration. Consider existing game presentation settings if exposed. For our own applications, dynamic enumeration remains the supported solution. For external apps, require an explicit supported loader/layer integration or evidence of a legitimate surface configuration that yields at most eight images. If none exists, mark external compatibility blocked rather than publishing another ineffective driver. Test count, acquire/present indices, synchronization, recreation, and real rendering before release.

No root, system replacement, third-party runtime patch, or APK modification. No claim of GTA V compatibility.
