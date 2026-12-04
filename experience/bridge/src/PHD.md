# Technology Bridge implementations

- technology_bridge.cpp: owner-thread ABI admission, Experience frame and surface contract integration, persistent real audio underrun lifetime counts observed after callback shutdown and explicit resource lifetime.
- android_internal.hpp: private Android-only native adapter interfaces.
- android_gpu.cpp: real Vulkan instance/device/surface/swapchain/queue synchronization and transfer-clear and staging-buffer RGBA8 image presentation, shader module cache, VkPipelineCache, persistent storage buffers, real instanced Vulkan graphics pipeline and GPU timestamp queries.
- android_audio.cpp: AAudio playback with bounded two-segment PCM16 SPSC copies, half-ring startup priming, no callback allocations/locks and final counters after AAudio close.
- android_input.cpp: NativeActivity AInputEvent key, touch and gamepad decoding to Experience router.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `android_audio.cpp`
- `android_gpu.cpp`
- `android_input.cpp`
- `android_internal.hpp`
- `technology_bridge.cpp`
<!-- POSTLAIN-INVENTORY:END -->
