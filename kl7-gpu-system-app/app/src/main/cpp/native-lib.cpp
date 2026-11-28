#include <jni.h>
#include <vulkan/vulkan.h>
#include <fcntl.h>
#include <unistd.h>
#include <cerrno>
#include <cstring>
#include <sstream>
#include <string>
#include <sys/utsname.h>

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7gpusystem_MainActivity_nativeSystemReport(JNIEnv *env, jobject) {
    std::ostringstream out;
    struct utsname u{};
    if (uname(&u) == 0) {
        out << "ANDROID KERNEL\n" << u.sysname << " " << u.release
            << " / " << u.machine << "\n\n";
    }

    out << "MALI KERNEL DEVICE\n";
    int fd = open("/dev/mali0", O_RDWR | O_CLOEXEC);
    if (fd >= 0) {
        out << "PASS  /dev/mali0 opened by app process\n";
        close(fd);
    } else {
        out << "BLOCKED  /dev/mali0: " << std::strerror(errno)
            << " (errno " << errno << ")\n";
    }

    out << "\nANDROID SYSTEM VULKAN\n";
    uint32_t version = VK_API_VERSION_1_0;
    auto enumerateVersion = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
        vkGetInstanceProcAddr(VK_NULL_HANDLE, "vkEnumerateInstanceVersion"));
    if (enumerateVersion) {
        VkResult vr = enumerateVersion(&version);
        out << "Loader API: " << VK_VERSION_MAJOR(version) << "."
            << VK_VERSION_MINOR(version) << "." << VK_VERSION_PATCH(version)
            << " (VkResult " << vr << ")\n";
    } else {
        out << "Loader API: Vulkan 1.0 entry-point set\n";
    }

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
        out << "Physical-device enumeration: " << result
            << " / count " << count << "\n";
        if (result == VK_SUCCESS && count > 0) {
            VkPhysicalDevice devices[8]{};
            uint32_t n = count < 8 ? count : 8;
            result = vkEnumeratePhysicalDevices(instance, &n, devices);
            for (uint32_t i = 0; i < n; ++i) {
                VkPhysicalDeviceProperties p{};
                vkGetPhysicalDeviceProperties(devices[i], &p);
                out << "\nGPU " << (i + 1) << ": " << p.deviceName
                    << "\nVendor ID: 0x" << std::hex << p.vendorID
                    << "  Device ID: 0x" << p.deviceID << std::dec
                    << "\nDriver version: " << p.driverVersion
                    << "\nAPI: " << VK_VERSION_MAJOR(p.apiVersion) << "."
                    << VK_VERSION_MINOR(p.apiVersion) << "."
                    << VK_VERSION_PATCH(p.apiVersion) << "\n";
            }
        }
        vkDestroyInstance(instance, nullptr);
    } else {
        out << "System Vulkan instance unavailable in this app process.\n";
    }

    out << "\nNOTE\nThis is the stock Android Vulkan path. A successful result does not mean PanVK is active.";
    const std::string text = out.str();
    return env->NewStringUTF(text.c_str());
}
