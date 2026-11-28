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
