cmake_minimum_required(VERSION 3.22.1)
project(kl7probe LANGUAGES C CXX)

# PanVK's Android build references hw_get_module() only for the legacy
# gralloc-module path. Ordinary applications cannot link VNDK-SP libhardware.
# Package a narrow app-private compatibility shim: it deliberately reports
# that legacy HAL lookup is unavailable. Android HardwareBuffer/NativeWindow
# APIs remain provided by the public NDK libraries.
add_library(hardware_compat SHARED android_hardware_stub.c)
set_target_properties(hardware_compat PROPERTIES OUTPUT_NAME hardware)

add_library(kl7probe SHARED native-lib.cpp panvk_compute.cpp panvk_surface.cpp panvk_3d.cpp)
target_compile_definitions(kl7probe PRIVATE VK_USE_PLATFORM_ANDROID_KHR)
find_library(log-lib log)
find_library(vulkan-lib vulkan)
find_library(dl-lib dl)
find_library(android-lib android)
target_link_libraries(kl7probe ${log-lib} ${vulkan-lib} ${dl-lib} ${android-lib} hardware_compat)

# Personal imported engine only: Android NativeActivity data-root path bridge.
add_library(postlain_runtime_path SHARED postlain_runtime_path.cpp)
target_link_libraries(postlain_runtime_path ${log-lib})
