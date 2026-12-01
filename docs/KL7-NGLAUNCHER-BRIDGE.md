# KL7 NGLauncher Vulkan Bridge: exact APK audit

## Verified on the user-provided NGLauncher APK

- APK SHA-256: 40e574286ea7123302807cc7989b66d980943df25861e5db28a780216daaab14
- Package: com.thegwchr.fuzzy.
- libgtav.so SHA-256: b3023da3bc3de05dc51d04ea2a077feb024d7f700ffda147dc7fb99044d33da8.
- Local symbol rage::CreateSwapchain begins at ELF address 0x2a51858.
- At 0x2a51b48 it sets w8 = 8, at 0x2a51b50 stores it as the caller's image capacity, then immediately calls vkGetSwapchainImagesKHR at 0x2a51b54.
- Device log: the Android loader creates ten VkNativeBufferANDROID images, format 37 at 1352x600. It returns VK_INCOMPLETE (5) because ten exceeds the engine's capacity eight.
- The eight image slots border other engine state. Patching the immediate from eight to ten without reallocating all dependent storage is unsafe.

## What was implemented

- tools/nglauncher/bridge_audit.py is a read-only ELF/APK auditor. It checks the exact call site with readelf and ARM64 llvm-objdump. It does not upload the user's APK, remove signatures, or mutate any native code.
- kl7_nglauncher_bridge.h is an opt-in adapter around the existing kl7_swapchain_compat.h in the POSTLAIN Android app. It owns dynamically sized VkImage storage and validates acquired indices.
- The source integrator must also resize image views, framebuffers, per-image synchronization and every game-side image-indexed field, including recreation after resizing.
- Unit tests check caller-capacity evidence, cases without proof, ten-image storage and acquire-index bounds.

## Runtime integration boundary

NGLauncher exports vkGetSwapchainImagesKHR from libfzvulkan.so as a trampoline; libhook_impl.so supports AdrenoTools custom driver loading. This does not mean that an imported PanVK ZIP can replace Android's system swapchain enumeration or the fixed-size image array inside libgtav.so. The current APK has no verified plug-in entry point for the bridge. The SDK will only affect a renderer which deliberately compiles/loads it. No modified GTA APK or proprietary library is committed.

A complete native-game fix requires a supported change to the game's image storage and all uses of vkAcquireNextImageKHR / vkQueuePresentKHR; never fake VK_SUCCESS on a truncated list.

## Repeatable commands

python3 tools/nglauncher/bridge_audit.py NGLauncher.apk --output nglauncher-kl7-report.json
python3 -m unittest discover -s tools/nglauncher -p test_bridge_audit.py
c++ -std=c++17 -O2 -Wall -Wextra -Werror -Iinclude -Ikl7-gpu-system-app/app/src/main/cpp -Itools/nglauncher tools/nglauncher/test_bridge_runtime.cpp -o /tmp/kl7bridge
/tmp/kl7bridge

Source for Android enumeration contract: AOSP frameworks/native/vulkan/libvulkan/swapchain.cpp, function GetSwapchainImagesKHR.
