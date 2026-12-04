# KL7 Android WSI Port

## English

The KL7 PanVK branch now includes a native Android WSI implementation for its Mali-G57 JM/KBase path.

- Exposes `VK_KHR_surface` and `VK_KHR_android_surface` for Android builds.
- Registers an Android `wsi_interface` in PanVK.
- Creates AHardwareBuffer-backed swapchain images.
- Supports RGBA8 UNORM and FIFO presentation in this first correctness-focused implementation.
- Acquires Android surface images, renders a GPU clear pass, and presents through the swapchain.
- Uses the existing Mesa Android AHardwareBuffer property and import path.
- Keeps the stock Android Vulkan driver untouched.

**Important limitation:** present currently waits for GPU completion, locks the AHardwareBuffer, copies pixels into the ANativeWindow buffer, and posts it. This validates Vulkan surface/swapchain behavior but is not zero-copy or a performance implementation.

The reference WSI design was adapted from the open-source `zenithblue-oss/panvk-kbase-android` project and reworked for this repository's JM/KBase source. That reference's G615 CSF validation is not evidence of KL7 runtime compatibility.

## Tiếng Việt

Nhánh KL7 PanVK hiện đã có triển khai Android WSI native cho đường Mali-G57 JM/KBase.

- Mở extension `VK_KHR_surface` và `VK_KHR_android_surface` trong bản Android.
- Đăng ký Android `wsi_interface` vào PanVK.
- Tạo swapchain image dựa trên AHardwareBuffer.
- Bản đầu ưu tiên tính đúng: chỉ hỗ trợ RGBA8 UNORM và FIFO presentation.
- Acquire ảnh từ Android Surface, chạy GPU clear pass rồi present qua swapchain.
- Dùng lại đường xử lý thuộc tính và import AHardwareBuffer sẵn có của Mesa.
- Không đụng tới Vulkan driver gốc của Android.

**Giới hạn quan trọng:** present hiện chờ GPU hoàn tất, lock AHardwareBuffer, copy pixel sang buffer ANativeWindow rồi post. Đây là bước xác minh Vulkan surface/swapchain, chưa phải zero-copy hay tối ưu hiệu năng.

Thiết kế tham khảo được port từ dự án mã nguồn mở `zenithblue-oss/panvk-kbase-android`, sau đó chỉnh cho source JM/KBase của repo này. Việc dự án tham khảo chạy trên G615 CSF không chứng minh tương thích runtime trên KL7.

## Android Vulkan loader compatibility (2026-12-01)

The TECNO KL7 GTA V native port reaches Android's Vulkan loader and successfully
creates ten `VkNativeBufferANDROID` images at 1352x600. Android's
`vkGetSwapchainImagesKHR` then returns `VK_INCOMPLETE` (5) when the caller's
image array is smaller than the real swapchain image count. This result follows
Vulkan's enumeration contract; it is not a GPU driver initialization error.

The opt-in `kl7_swapchain_compat.h` application helper performs a count query,
dynamically sizes storage, retries boundedly if the count changes, and preserves
the real status and indices. The POSTLAIN Android Vulkan surface probe now uses
it. A host regression test simulates ten images and buffer growth between calls.

**Integration boundary:** A standalone AdrenoTools driver ZIP cannot replace
`vkGetSwapchainImagesKHR` in Android's system `libvulkan.so`. The GTA V port
(`com.thegwchr.fuzzy`) and its Vulkan renderer are not in this repository.
The helper only fixes applications that compile/use it; it does **not** fix GTA
through a driver ZIP, patch the system loader, or alter real swapchain image
indices. For that specific GTA crash, the game/launcher renderer must use
dynamic-sized enumeration or its own explicitly supported in-process layer.
Never return fake success for a truncated list or map unowned image indices.

References: Android AOSP `vulkan/libvulkan/swapchain.cpp` and Vulkan
`vkGetSwapchainImagesKHR` specification.

## Android loader ownership and caller capacity

On the tested TECNO KL7, the imported PanVK library is loaded as the Android Vulkan HAL. Native-buffer image creation executes in PanVK, but `vkCreateSwapchainKHR`, `vkGetSwapchainImagesKHR` and image indexing are handled by Android's system Vulkan loader in the NGLauncher game path. The observed ten native images followed by `VK_INCOMPLETE (5)` is consistent with a game-provided image-array capacity below ten. A driver ZIP cannot safely resize the external game's storage, intercept the system loader API, or manufacture a successful enumeration without preserving acquire/present indices. No changes to the third-party NGLauncher application are required or made by this repository update.

The local Mesa WSI path is still used for direct driver WSI consumers. For its count-only image enumeration calls, Android diagnostics now avoid reading the input capacity when the image pointer is null. This is a correctness fix, not a claim that GTA V runs with the driver ZIP.
