# ADR 0013 | Adaptive Technology Bridge

Status: IMPLEMENTED and engineering CI qualification PASS (2026-12-05); physical Android DEVICE NOT TESTED.
Owner-approved scope: GPU backend, native surface, swapchain, presentation, audio output and native input. No complete scene renderer or app APK.

## Dependency graph and ABI
A separate static library, postlain_technology_bridge, with C99 ABI 1.0.
Consumer -> Bridge -> Experience ABI 1.1 -> Platform ABI 1.0 -> Controllers -> Foundation.
Bridge does not change existing ABI. Public API plt_get_api(1,0) uses opaque handles, explicit struct_size, reserved zero fields and Foundation status codes. On non-Android host the control plane compiles and returns PLF_NOT_FOUND for actual hardware functions, rather than a simulated success.

## Android GPU, Surface, Swapchain, Presentation
Android NativeActivity/app owns original ANativeWindow; bridge acquires one explicit reference while attached. Vulkan backend creates real VkInstance, VK_KHR_android_surface, selects VkPhysicalDevice with graphics + presentation support and VK_KHR_swapchain, creates VkDevice and queue, queries VkSurfaceCapabilitiesKHR and chooses supported format, image usage, extent, image count and composite alpha. It refuses surfaces without transfer-destination support.

Each present acquires a real swapchain image; records command-buffer pipeline barriers, clears its color through vkCmdClearColorImage, submits with acquire and render-finished semaphores, and presents using vkQueuePresentKHR. Render-finished semaphores are per-image, frames are double-buffered by slot fences. OUT_OF_DATE/SUBOPTIMAL triggers controlled rebuild and device-idle synchronization before destroying old images and resources. Low-latency policy prefers MAILBOX only when supported, otherwise FIFO; balanced/power-saving use FIFO. The API can render a real clear frame, not yet a full arbitrary scene graph. Present timing goes through the Experience frame lifecycle and a real Android CLOCK_MONOTONIC completion timestamp. Vulkan device/queue failures are returned to caller; no synthetic GPU data.

The bridge requires explicit detach to destroy the Vulkan context and release its retained ANativeWindow reference safely. It does not free the app's window or override graphics device controls.

## Audio Output
Real AAudio API 26+ PCM16 output to default Android playback device. The app chooses 8–192 kHz, mono/stereo and bounded ring 256–65536 frames. Actual opened stream rate/channel count must match requested settings or creation fails; runtime does not silently resample. AAudio's OS-managed callback consumes a bounded SPSC ring, uses no mutex, heap or JNI callback, outputs silence on underrun, and counts underruns. Owner thread supplies interleaved signed PCM samples and receives QUEUE_FULL rather than blocking or overwriting samples. On teardown, stream is stopped and closed before freeing ring.

## Native Input
The app's NativeActivity/input event owner calls input_dispatch synchronously with a borrowed AInputEvent; the bridge translates keyboard key/action, touch coordinates and gamepad/joystick axes to the existing Experience event router. No hidden input capture, raw event persistence, accessibility permission or injection. The app still owns finishEvent. For pointer events, x/y are packed as signed 32-bit fixed 1/1000 coordinates; joystick axes as signed Q15 packed components. Only first pointer coordinates are represented by this ABI. Input from other threads must marshal to Experience owner thread, as already required by EE 1.1.

## Limitations and qualification
The Android Vulkan + AAudio functions are real backend code but need actual Android NDK cross-compile and a physical Android device to prove driver and audio behavior. Linux host CI cannot provide Android Vulkan WSI, nor prove real speaker output. No fake GPU benchmark or guaranteed 30/60 FPS is asserted. This milestone introduces clear-present, not general engine scene rendering, audio mixing/resampling or low-latency audio hardware timing guarantees.

Android NDK qualification additionally links an actual Android arm64 executable against the full bridge static library. This is a link check only, and never substitutes for a physical device test.

## Verified qualification evidence (2026-12-05, Vietnam)

- GCC Release full native CTest: **45/45 PASS**, including two new C99/C++ bridge contract consumers.
- Clang ASan/UBSan: **5/5 affected bridge/Experience Kernel tests PASS**.
- Engineering governance: **19/19 tests PASS**; dependency and documentation/source facts gates confirmed zero issues.
- Real Android NDK 27, arm64-v8a targeting Android API 26: **native C++ target built and Android executable link PASS**. ELF archive exported Android Vulkan GPU present, AAudio start and native input translation symbols; checked using Android NDK llvm-nm.
- Run: https://github.com/postlainmusic/postlain_launcher/actions/runs/47403032735
- Vulkan instance/device creation, real swapchain present and actual audio output on TECNO KL7: **DEVICE NOT TESTED**; Android cross-compile does not prove runtime driver acceptance.
- This is a clear-present graphics bridge, not a scene renderer, animation engine, compositor or final EE APK.
