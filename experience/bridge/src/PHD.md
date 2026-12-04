# Technology Bridge implementations

- technology_bridge.cpp: owner-thread ABI admission, Experience frame and surface contract integration, explicit resource lifetime.
- android_internal.hpp: private Android-only native adapter interfaces.
- android_gpu.cpp: real Vulkan instance/device/surface/swapchain/queue synchronization and transfer-clear presentation.
- android_audio.cpp: AAudio playback with single-producer single-consumer ring, no callback allocations.
- android_input.cpp: NativeActivity AInputEvent key, touch and gamepad decoding to Experience router.
