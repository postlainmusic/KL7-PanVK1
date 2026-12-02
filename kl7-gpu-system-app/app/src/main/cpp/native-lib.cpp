#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/dlext.h>
#include <vulkan/vulkan.h>
#include <fcntl.h>
#include <unistd.h>
#include <dlfcn.h>
#include <cerrno>
#include <cstring>
#include <sstream>
#include <string>
#include <vector>
#include <sys/utsname.h>

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7gpusystem_ConsoleHost_nativeSystemReport(JNIEnv *env, jobject) {
    std::ostringstream out;
    struct utsname u{};
    if (uname(&u) == 0)
        out << "KERNEL\n" << u.sysname << " " << u.release << " / " << u.machine << "\n\n";

    out << "MALI DEVICE NODE\n";
    int fd = open("/dev/mali0", O_RDWR | O_CLOEXEC);
    if (fd >= 0) {
        out << "PASS  /dev/mali0 opened by app process\n";
        close(fd);
    } else {
        out << "BLOCKED  /dev/mali0: " << std::strerror(errno)
            << " (errno " << errno << ")\n";
    }

    out << "\nSTOCK ANDROID VULKAN\n";
    uint32_t version = VK_API_VERSION_1_0;
    auto enumerateVersion = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
        vkGetInstanceProcAddr(VK_NULL_HANDLE, "vkEnumerateInstanceVersion"));
    if (enumerateVersion) enumerateVersion(&version);
    out << "Loader API: " << VK_VERSION_MAJOR(version) << "." << VK_VERSION_MINOR(version)
        << "." << VK_VERSION_PATCH(version) << "\n";

    VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    app.pApplicationName = "KL7 GPU SYSTEM";
    app.apiVersion = version;
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = &app;
    VkInstance instance = VK_NULL_HANDLE;
    VkResult result = vkCreateInstance(&ci, nullptr, &instance);
    out << "vkCreateInstance: " << result << "\n";
    if (result == VK_SUCCESS) {
        uint32_t count = 0;
        result = vkEnumeratePhysicalDevices(instance, &count, nullptr);
        out << "Physical devices: " << count << " (VkResult " << result << ")\n";
        if (result == VK_SUCCESS && count) {
            VkPhysicalDevice devices[8]{};
            uint32_t n = count < 8 ? count : 8;
            vkEnumeratePhysicalDevices(instance, &n, devices);
            for (uint32_t i = 0; i < n; ++i) {
                VkPhysicalDeviceProperties p{};
                vkGetPhysicalDeviceProperties(devices[i], &p);
                out << "GPU: " << p.deviceName << "\nVendor: 0x" << std::hex
                    << p.vendorID << "  Device: 0x" << p.deviceID << std::dec << "\n";
                VkPhysicalDeviceFeatures features{};
                vkGetPhysicalDeviceFeatures(devices[i], &features);
                out << "GPU API: " << VK_VERSION_MAJOR(p.apiVersion) << "."
                    << VK_VERSION_MINOR(p.apiVersion) << "." << VK_VERSION_PATCH(p.apiVersion)
                    << " | driver version raw: " << p.driverVersion << "\n";
                out << "Texture compression features: BC=" << (features.textureCompressionBC ? "YES" : "NO")
                    << " ASTC_LDR=" << (features.textureCompressionASTC_LDR ? "YES" : "NO")
                    << " ETC2=" << (features.textureCompressionETC2 ? "YES" : "NO") << "\n";
                struct FormatCheck { VkFormat format; const char *name; };
                const FormatCheck formats[] = {
                    {VK_FORMAT_BC1_RGBA_UNORM_BLOCK,"BC1_RGBA"},
                    {VK_FORMAT_BC3_UNORM_BLOCK,"BC3"},
                    {VK_FORMAT_BC5_UNORM_BLOCK,"BC5"},
                    {VK_FORMAT_BC7_UNORM_BLOCK,"BC7"},
                    {VK_FORMAT_ETC2_R8G8B8A8_UNORM_BLOCK,"ETC2_RGBA"},
                    {VK_FORMAT_ASTC_4x4_UNORM_BLOCK,"ASTC_4x4"}
                };
                out << "Sampled texture format support (advertised, not rendered):\n";
                for (const auto &format : formats) {
                    VkFormatProperties properties{};
                    vkGetPhysicalDeviceFormatProperties(devices[i],format.format,&properties);
                    const bool sampled=(properties.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) != 0;
                    out << format.name << ": " << (sampled ? "YES" : "NO") << "\n";
                }

            }
        }
        vkDestroyInstance(instance, nullptr);
    }
    return env->NewStringUTF(out.str().c_str());
}


extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7gpusystem_PostlainRuntimeService_nativeGpuReport(
        JNIEnv *env, jclass) {
    return Java_com_postlain_kl7gpusystem_ConsoleHost_nativeSystemReport(env,nullptr);
}

