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
#include "panvk_compute.h"
#include "panvk_surface.h"
#include "panvk_3d.h"

struct ScopedNativeWindow {
    ANativeWindow *window;
    ~ScopedNativeWindow() { if (window) ANativeWindow_release(window); }
};

using PFN_IcdGetInstanceProcAddr = PFN_vkVoidFunction (VKAPI_PTR *)(VkInstance, const char *);
using PFN_IcdNegotiateVersion = VkResult (VKAPI_PTR *)(uint32_t *);

template <typename T>
static T loadProc(PFN_IcdGetInstanceProcAddr gipa, VkInstance instance, const char *name) {
    return reinterpret_cast<T>(gipa(instance, name));
}

static bool hasExtension(const std::vector<VkExtensionProperties> &extensions, const char *name) {
    for (const auto &extension : extensions) {
        if (std::strcmp(extension.extensionName, name) == 0) return true;
    }
    return false;
}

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

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7gpusystem_ConsoleHost_nativeStockSurfaceReport(
        JNIEnv *env, jobject, jstring jVertexShaderPath, jstring jFragmentShaderPath, jobject jSurface) {
    std::ostringstream out;
    const char *vchars = env->GetStringUTFChars(jVertexShaderPath, nullptr);
    const char *fchars = env->GetStringUTFChars(jFragmentShaderPath, nullptr);
    std::string vertexShaderPath = vchars ? vchars : "";
    std::string fragmentShaderPath = fchars ? fchars : "";
    if (vchars) env->ReleaseStringUTFChars(jVertexShaderPath, vchars);
    if (fchars) env->ReleaseStringUTFChars(jFragmentShaderPath, fchars);
    ScopedNativeWindow nativeWindow{jSurface ? ANativeWindow_fromSurface(env, jSurface) : nullptr};
    out << "ANDROID SURFACE: " << (nativeWindow.window ? "ATTACHED" : "UNAVAILABLE") << "\n";
    if (!nativeWindow.window) return env->NewStringUTF(out.str().c_str());

    const char *instanceExts[] = {
        VK_KHR_SURFACE_EXTENSION_NAME,
        VK_KHR_ANDROID_SURFACE_EXTENSION_NAME
    };
    VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    app.pApplicationName = "KL7 stock Android Vulkan Surface probe";
    app.apiVersion = VK_API_VERSION_1_1;
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = &app;
    ci.enabledExtensionCount = 2;
    ci.ppEnabledExtensionNames = instanceExts;

    VkInstance instance = VK_NULL_HANDLE;
    VkResult r = vkCreateInstance(&ci, nullptr, &instance);
    out << "Stock vkCreateInstance (+ Android WSI): " << r << "\n";
    if (r != VK_SUCCESS) return env->NewStringUTF(out.str().c_str());

    VkSurfaceKHR surface = VK_NULL_HANDLE;
    auto createSurface = reinterpret_cast<PFN_vkCreateAndroidSurfaceKHR>(
        vkGetInstanceProcAddr(instance, "vkCreateAndroidSurfaceKHR"));
    auto destroySurface = reinterpret_cast<PFN_vkDestroySurfaceKHR>(
        vkGetInstanceProcAddr(instance, "vkDestroySurfaceKHR"));
    auto destroyInstance = reinterpret_cast<PFN_vkDestroyInstance>(
        vkGetInstanceProcAddr(instance, "vkDestroyInstance"));
    auto enumerate = reinterpret_cast<PFN_vkEnumeratePhysicalDevices>(
        vkGetInstanceProcAddr(instance, "vkEnumeratePhysicalDevices"));
    auto getProps = reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(
        vkGetInstanceProcAddr(instance, "vkGetPhysicalDeviceProperties"));
    auto getQueues = reinterpret_cast<PFN_vkGetPhysicalDeviceQueueFamilyProperties>(
        vkGetInstanceProcAddr(instance, "vkGetPhysicalDeviceQueueFamilyProperties"));
    auto getSupport = reinterpret_cast<PFN_vkGetPhysicalDeviceSurfaceSupportKHR>(
        vkGetInstanceProcAddr(instance, "vkGetPhysicalDeviceSurfaceSupportKHR"));
    auto enumDevExt = reinterpret_cast<PFN_vkEnumerateDeviceExtensionProperties>(
        vkGetInstanceProcAddr(instance, "vkEnumerateDeviceExtensionProperties"));
    auto createDevice = reinterpret_cast<PFN_vkCreateDevice>(
        vkGetInstanceProcAddr(instance, "vkCreateDevice"));
    auto gdpa = reinterpret_cast<PFN_vkGetDeviceProcAddr>(
        vkGetInstanceProcAddr(instance, "vkGetDeviceProcAddr"));

    if (!createSurface || !destroySurface || !enumerate || !getQueues ||
        !getSupport || !enumDevExt || !createDevice || !gdpa) {
        out << "Required Android WSI entrypoints: MISSING\n";
        if (destroyInstance) destroyInstance(instance, nullptr);
        return env->NewStringUTF(out.str().c_str());
    }

    VkAndroidSurfaceCreateInfoKHR si{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
    si.window = nativeWindow.window;
    r = createSurface(instance, &si, nullptr, &surface);
    out << "vkCreateAndroidSurfaceKHR: " << r << "\n";
    if (r != VK_SUCCESS || !surface) {
        destroyInstance(instance, nullptr);
        return env->NewStringUTF(out.str().c_str());
    }

    uint32_t count = 0;
    r = enumerate(instance, &count, nullptr);
    out << "Physical devices: " << count << " (VkResult " << r << ")\n";
    if (r == VK_SUCCESS && count) {
        std::vector<VkPhysicalDevice> devices(count);
        r = enumerate(instance, &count, devices.data());
        for (uint32_t i = 0; r == VK_SUCCESS && i < count; ++i) {
            VkPhysicalDeviceProperties props{};
            if (getProps) getProps(devices[i], &props);
            out << "GPU: " << props.deviceName << "\n";
            uint32_t ec = 0;
            VkResult er = enumDevExt(devices[i], nullptr, &ec, nullptr);
            std::vector<VkExtensionProperties> exts(er == VK_SUCCESS ? ec : 0);
            if (er == VK_SUCCESS && ec) er = enumDevExt(devices[i], nullptr, &ec, exts.data());
            const bool swapchain = er == VK_SUCCESS &&
                hasExtension(exts, VK_KHR_SWAPCHAIN_EXTENSION_NAME);
            out << "VK_KHR_swapchain: " << (swapchain ? "YES" : "NO") << "\n";
            uint32_t qc = 0;
            getQueues(devices[i], &qc, nullptr);
            std::vector<VkQueueFamilyProperties> queues(qc);
            if (qc) getQueues(devices[i], &qc, queues.data());
            uint32_t family = UINT32_MAX;
            for (uint32_t q = 0; q < qc; ++q) {
                if (!queues[q].queueCount ||
                    !(queues[q].queueFlags & VK_QUEUE_GRAPHICS_BIT)) continue;
                VkBool32 supported = VK_FALSE;
                VkResult sr = getSupport(devices[i], q, surface, &supported);
                if (sr == VK_SUCCESS && supported) { family = q; break; }
            }
            out << "Graphics + present queue: " << (family != UINT32_MAX ? "FOUND" : "NOT FOUND") << "\n";
            if (family == UINT32_MAX || !swapchain) continue;

            float priority = 1.0f;
            VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
            qi.queueFamilyIndex = family; qi.queueCount = 1; qi.pQueuePriorities = &priority;
            VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
            di.queueCreateInfoCount = 1; di.pQueueCreateInfos = &qi;
            di.enabledExtensionCount = 1;
            const char *deviceExt = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
            di.ppEnabledExtensionNames = &deviceExt;
            VkDevice device = VK_NULL_HANDLE;
            VkResult dr = createDevice(devices[i], &di, nullptr, &device);
            out << "vkCreateDevice: " << dr << "\n";
            if (dr != VK_SUCCESS || !device) continue;
            auto getQueue = reinterpret_cast<PFN_vkGetDeviceQueue>(gdpa(device, "vkGetDeviceQueue"));
            auto destroyDevice = reinterpret_cast<PFN_vkDestroyDevice>(gdpa(device, "vkDestroyDevice"));
            auto queueWaitIdle = reinterpret_cast<PFN_vkDeviceWaitIdle>(gdpa(device, "vkDeviceWaitIdle"));
            VkQueue queue = VK_NULL_HANDLE;
            if (getQueue) getQueue(device, family, 0, &queue);
            out << "Graphics queue handle: " << (queue ? "PASS" : "FAIL") << "\n";
            if (queue) {
                auto instanceGipa = reinterpret_cast<PFN_vkGetInstanceProcAddr>(vkGetInstanceProcAddr);
                out << runPanvk3DBenchmark(instanceGipa, instance, devices[i], device, queue,
                                           family, surface, nativeWindow.window,
                                           vertexShaderPath, fragmentShaderPath);
            }
            if (queueWaitIdle) queueWaitIdle(device);
            if (destroyDevice) destroyDevice(device, nullptr);
        }
    }
    destroySurface(instance, surface, nullptr);
    if (destroyInstance) destroyInstance(instance, nullptr);
    out << "\nSTOCK ANDROID DRIVER ONLY. Private PanVK was not loaded by this test.";
    return env->NewStringUTF(out.str().c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7gpusystem_ConsoleHost_nativePanvkReport(
        JNIEnv *env, jobject, jstring jNativeLibraryDir, jstring jShaderPath,
        jstring jVertexShaderPath, jstring jFragmentShaderPath, jobject jSurface) {
    std::ostringstream out;
    const char *dir = env->GetStringUTFChars(jNativeLibraryDir, nullptr);
    std::string path = std::string(dir ? dir : "") + "/libvulkan_panfrost.so";
    if (dir) env->ReleaseStringUTFChars(jNativeLibraryDir, dir);
    const char *shaderChars = env->GetStringUTFChars(jShaderPath, nullptr);
    std::string shaderPath = shaderChars ? shaderChars : "";
    if (shaderChars) env->ReleaseStringUTFChars(jShaderPath, shaderChars);
    const char *vchars = env->GetStringUTFChars(jVertexShaderPath, nullptr);
    const char *fchars = env->GetStringUTFChars(jFragmentShaderPath, nullptr);
    std::string vertexShaderPath = vchars ? vchars : "";
    std::string fragmentShaderPath = fchars ? fchars : "";
    if (vchars) env->ReleaseStringUTFChars(jVertexShaderPath, vchars);
    if (fchars) env->ReleaseStringUTFChars(jFragmentShaderPath, fchars);
    ScopedNativeWindow nativeWindow{jSurface ? ANativeWindow_fromSurface(env, jSurface) : nullptr};
    out << "ANDROID SURFACE: " << (nativeWindow.window ? "ATTACHED" : "UNAVAILABLE") << "\n";

    void *binderHandle = dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_GLOBAL);
    out << "Binder NDK preload: " << (binderHandle ? "PASS" : "unavailable") << "\n";
    out << "DRIVER FILE\n" << path << "\n";
    out << "Driver file present: " << (access(path.c_str(), R_OK) == 0 ? "YES" : "NO") << "\n";

    void *handle = dlopen(path.c_str(), RTLD_NOW | RTLD_LOCAL);
    std::string standardLoadError;
    if (!handle) {
        const char *err = dlerror();
        standardLoadError = err ? err : "unknown dynamic linker error";
        out << "Standard app namespace: BLOCKED\n" << standardLoadError << "\n";
        // libhardware is VNDK-SP, not a public app library. Try a dedicated
        // child namespace sharing Android's exported VNDK namespace. This
        // does not alter the system linker configuration or vendor driver.
        using Namespace = struct android_namespace_t;
        using GetExportedNamespace = Namespace *(*)(const char *);
        using CreateNamespace = Namespace *(*)(const char *, const char *,
                                                const char *, uint64_t,
                                                const char *, Namespace *);
        auto getExportedNamespace = reinterpret_cast<GetExportedNamespace>(
            dlsym(RTLD_DEFAULT, "android_get_exported_namespace"));
        auto createNamespace = reinterpret_cast<CreateNamespace>(
            dlsym(RTLD_DEFAULT, "android_create_namespace"));
        out << "Android namespace API: "
            << ((getExportedNamespace && createNamespace) ? "AVAILABLE" : "UNAVAILABLE") << "\n";
        Namespace *parentNamespace = getExportedNamespace
            ? getExportedNamespace("vndk") : nullptr;
        const char *parentName = "vndk";
        if (!parentNamespace && getExportedNamespace) {
            parentNamespace = getExportedNamespace("sphal");
            parentName = "sphal";
        }
        out << "Exported VNDK/SP-HAL namespace: "
            << (parentNamespace ? parentName : "NOT EXPORTED") << "\n";
        if (parentNamespace && createNamespace) {
            Namespace *driverNamespace = createNamespace(
                "kl7-panvk-runtime", dir, nullptr,
                static_cast<uint64_t>(2),
                nullptr, parentNamespace);
            out << "Private driver namespace: "
                << (driverNamespace ? "CREATED" : "DENIED") << "\n";
            if (driverNamespace) {
                android_dlextinfo extInfo{};
                extInfo.flags = ANDROID_DLEXT_USE_NAMESPACE;
                extInfo.library_namespace = driverNamespace;
                handle = android_dlopen_ext(path.c_str(), RTLD_NOW | RTLD_LOCAL, &extInfo);
                if (handle) out << "Namespace driver load: PASS\n";
                else {
                    const char *namespaceError = dlerror();
                    out << "Namespace driver load: FAILED\n"
                        << (namespaceError ? namespaceError : "unknown linker error") << "\n";
                }
            }
        }
    }
    if (!handle) {
        out << "PANVK LOAD FAILED\n"
            << "APK contains the driver, but Android did not expose the required platform dependencies.\n"
            << "Standard namespace error: " << standardLoadError << "\n"
            << "No system libraries or vendor driver files were modified.";
        return env->NewStringUTF(out.str().c_str());
    }
    out << "PanVK dlopen: PASS\n";

    auto negotiate = reinterpret_cast<PFN_IcdNegotiateVersion>(
        dlsym(handle, "vk_icdNegotiateLoaderICDInterfaceVersion"));
    if (negotiate) {
        uint32_t iface = 7;
        VkResult nr = negotiate(&iface);
        out << "ICD interface negotiation: " << nr << " / version " << iface << "\n";
    } else {
        out << "ICD interface negotiation symbol: unavailable\n";
    }

    auto gipa = reinterpret_cast<PFN_IcdGetInstanceProcAddr>(
        dlsym(handle, "vk_icdGetInstanceProcAddr"));
    if (!gipa) {
        const char *err = dlerror();
        out << "ICD entry point missing: vk_icdGetInstanceProcAddr\n"
            << (err ? err : "") << "\n";
        dlclose(handle);
        return env->NewStringUTF(out.str().c_str());
    }

    auto enumerateInstanceExtensions =
        loadProc<PFN_vkEnumerateInstanceExtensionProperties>(gipa, VK_NULL_HANDLE,
                                                             "vkEnumerateInstanceExtensionProperties");
    std::vector<VkExtensionProperties> instanceExtensions;
    if (enumerateInstanceExtensions) {
        uint32_t extensionCount = 0;
        VkResult extensionResult = enumerateInstanceExtensions(nullptr, &extensionCount, nullptr);
        if (extensionResult == VK_SUCCESS && extensionCount) {
            instanceExtensions.resize(extensionCount);
            extensionResult = enumerateInstanceExtensions(nullptr, &extensionCount, instanceExtensions.data());
            if (extensionResult == VK_SUCCESS) instanceExtensions.resize(extensionCount);
            else instanceExtensions.clear();
        }
    }
    out << "ANDROID WSI INSTANCE EXTENSIONS\n";
    out << "VK_KHR_surface: " << (hasExtension(instanceExtensions, "VK_KHR_surface") ? "YES" : "NO") << "\n";
    out << "VK_KHR_android_surface: " << (hasExtension(instanceExtensions, "VK_KHR_android_surface") ? "YES" : "NO") << "\n";

    auto createInstance = loadProc<PFN_vkCreateInstance>(gipa, VK_NULL_HANDLE, "vkCreateInstance");
    if (!createInstance) {
        out << "ICD does not expose vkCreateInstance\n";
        dlclose(handle);
        return env->NewStringUTF(out.str().c_str());
    }

    VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
    app.pApplicationName = "KL7 GPU SYSTEM private PanVK runtime";
    app.apiVersion = VK_API_VERSION_1_1;
    const bool androidSurfaceExtensions =
        nativeWindow.window &&
        hasExtension(instanceExtensions, VK_KHR_SURFACE_EXTENSION_NAME) &&
        hasExtension(instanceExtensions, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME);
    const char *instanceExts[] = {
        VK_KHR_SURFACE_EXTENSION_NAME,
        VK_KHR_ANDROID_SURFACE_EXTENSION_NAME,
    };
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = &app;
    if (androidSurfaceExtensions) {
        ci.enabledExtensionCount = 2;
        ci.ppEnabledExtensionNames = instanceExts;
    }
    VkInstance instance = VK_NULL_HANDLE;
    VkResult vr = createInstance(&ci, nullptr, &instance);
    out << "PanVK vkCreateInstance: " << vr << "\n";
    if (vr != VK_SUCCESS || !instance) {
        dlclose(handle);
        out << "Private PanVK instance creation failed. Stock Android Vulkan remains untouched.";
        return env->NewStringUTF(out.str().c_str());
    }

    VkSurfaceKHR androidSurface = VK_NULL_HANDLE;
    auto destroySurface = loadProc<PFN_vkDestroySurfaceKHR>(gipa, instance, "vkDestroySurfaceKHR");
    auto getSurfaceSupport = loadProc<PFN_vkGetPhysicalDeviceSurfaceSupportKHR>(
        gipa, instance, "vkGetPhysicalDeviceSurfaceSupportKHR");
    if (androidSurfaceExtensions) {
        auto createAndroidSurface = loadProc<PFN_vkCreateAndroidSurfaceKHR>(
            gipa, instance, "vkCreateAndroidSurfaceKHR");
        if (createAndroidSurface) {
            VkAndroidSurfaceCreateInfoKHR surfaceInfo{
                VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
            surfaceInfo.window = nativeWindow.window;
            VkResult surfaceResult =
                createAndroidSurface(instance, &surfaceInfo, nullptr, &androidSurface);
            out << "vkCreateAndroidSurfaceKHR: " << surfaceResult << "\n";
        } else {
            out << "vkCreateAndroidSurfaceKHR: entrypoint unavailable\n";
        }
    } else {
        out << "Android Surface instance extensions: unavailable\n";
    }

    auto destroyInstance = loadProc<PFN_vkDestroyInstance>(gipa, instance, "vkDestroyInstance");
    auto enumerate = loadProc<PFN_vkEnumeratePhysicalDevices>(gipa, instance, "vkEnumeratePhysicalDevices");
    auto getProps = loadProc<PFN_vkGetPhysicalDeviceProperties>(gipa, instance, "vkGetPhysicalDeviceProperties");
    auto getQueues = loadProc<PFN_vkGetPhysicalDeviceQueueFamilyProperties>(gipa, instance, "vkGetPhysicalDeviceQueueFamilyProperties");
    auto createDevice = loadProc<PFN_vkCreateDevice>(gipa, instance, "vkCreateDevice");
    auto gdpa = loadProc<PFN_vkGetDeviceProcAddr>(gipa, instance, "vkGetDeviceProcAddr");
    auto enumerateDeviceExtensions =
        loadProc<PFN_vkEnumerateDeviceExtensionProperties>(gipa, instance,
                                                           "vkEnumerateDeviceExtensionProperties");

    uint32_t count = 0;
    vr = enumerate ? enumerate(instance, &count, nullptr) : VK_ERROR_INITIALIZATION_FAILED;
    out << "PanVK physical-device enumeration: " << vr << " / count " << count << "\n";
    if (vr == VK_SUCCESS && count && getProps && getQueues && createDevice && gdpa) {
        VkPhysicalDevice physical[8]{};
        uint32_t n = count < 8 ? count : 8;
        enumerate(instance, &n, physical);
        for (uint32_t i = 0; i < n; ++i) {
            VkPhysicalDeviceProperties props{};
            getProps(physical[i], &props);
            out << "GPU: " << props.deviceName << "\nVendor: 0x" << std::hex
                << props.vendorID << "  Device: 0x" << props.deviceID << std::dec << "\n";

            std::vector<VkExtensionProperties> deviceExtensions;
            if (enumerateDeviceExtensions) {
                uint32_t extensionCount = 0;
                VkResult extensionResult = enumerateDeviceExtensions(physical[i], nullptr, &extensionCount, nullptr);
                if (extensionResult == VK_SUCCESS && extensionCount) {
                    deviceExtensions.resize(extensionCount);
                    extensionResult = enumerateDeviceExtensions(physical[i], nullptr, &extensionCount,
                                                                 deviceExtensions.data());
                    if (extensionResult == VK_SUCCESS) deviceExtensions.resize(extensionCount);
                    else deviceExtensions.clear();
                }
            }
            out << "ANDROID WSI DEVICE EXTENSIONS\n";
            out << "VK_KHR_swapchain: " << (hasExtension(deviceExtensions, "VK_KHR_swapchain") ? "YES" : "NO") << "\n";
            out << "VK_ANDROID_external_memory_android_hardware_buffer: "
                << (hasExtension(deviceExtensions, "VK_ANDROID_external_memory_android_hardware_buffer") ? "YES" : "NO") << "\n";
            out << "VK_ANDROID_native_buffer: "
                << (hasExtension(deviceExtensions, "VK_ANDROID_native_buffer") ? "YES" : "NO") << "\n";

            uint32_t qcount = 0;
            getQueues(physical[i], &qcount, nullptr);
            VkQueueFamilyProperties qprops[16]{};
            uint32_t qn = qcount < 16 ? qcount : 16;
            getQueues(physical[i], &qn, qprops);
            uint32_t family = UINT32_MAX;
            for (uint32_t q = 0; q < qn; ++q) {
                if (!qprops[q].queueCount ||
                    !(qprops[q].queueFlags & VK_QUEUE_COMPUTE_BIT))
                    continue;
                if (androidSurface) {
                    if (!(qprops[q].queueFlags & VK_QUEUE_GRAPHICS_BIT) || !getSurfaceSupport)
                        continue;
                    VkBool32 presentSupport = VK_FALSE;
                    VkResult supportResult =
                        getSurfaceSupport(physical[i], q, androidSurface, &presentSupport);
                    if (supportResult != VK_SUCCESS || !presentSupport)
                        continue;
                }
                family = q;
                break;
            }
            if (family == UINT32_MAX) {
                out << "No compatible compute/present queue family found\n";
                continue;
            }

            float priority = 1.0f;
            VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
            qi.queueFamilyIndex = family;
            qi.queueCount = 1;
            qi.pQueuePriorities = &priority;
            const bool androidSwapchainExtensions =
                androidSurface &&
                hasExtension(deviceExtensions, VK_KHR_SWAPCHAIN_EXTENSION_NAME) &&
                hasExtension(deviceExtensions, VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME);
            const char *deviceExts[] = {
                VK_KHR_SWAPCHAIN_EXTENSION_NAME,
                VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME,
            };
            out << "Android swapchain extensions enabled: "
                << (androidSwapchainExtensions ? "YES" : "NO") << "\n";
            VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
            di.queueCreateInfoCount = 1;
            di.pQueueCreateInfos = &qi;
            if (androidSwapchainExtensions) {
                di.enabledExtensionCount = 2;
                di.ppEnabledExtensionNames = deviceExts;
            }
            VkDevice device = VK_NULL_HANDLE;
            VkResult dr = createDevice(physical[i], &di, nullptr, &device);
            out << "vkCreateDevice: " << dr << "\n";
            if (dr == VK_SUCCESS && device) {
                auto getQueue = reinterpret_cast<PFN_vkGetDeviceQueue>(gdpa(device, "vkGetDeviceQueue"));
                auto waitIdle = reinterpret_cast<PFN_vkDeviceWaitIdle>(gdpa(device, "vkDeviceWaitIdle"));
                auto destroyDevice = reinterpret_cast<PFN_vkDestroyDevice>(gdpa(device, "vkDestroyDevice"));
                VkQueue queue = VK_NULL_HANDLE;
                if (getQueue) getQueue(device, family, 0, &queue);
                out << "Graphics/compute queue: " << (queue ? "PASS" : "FAIL") << "\n";
                if (queue) {
                    out << runPanvkComputeProbe(gipa, instance, physical[i], device, queue, family, shaderPath, nativeWindow.window);
                    if (androidSwapchainExtensions && androidSurface && nativeWindow.window) {
                        out << runPanvk3DBenchmark(gipa, instance, physical[i], device, queue,
                                                   family, androidSurface, nativeWindow.window,
                                                   vertexShaderPath, fragmentShaderPath);
                    } else {
                        out << "3D benchmark skipped: native Android Surface/swapchain unavailable\n";
                    }
                }
                if (waitIdle) out << "Device wait idle: " << waitIdle(device) << "\n";
                if (destroyDevice) destroyDevice(device, nullptr);
            }
        }
    }
    if (androidSurface && destroySurface)
        destroySurface(instance, androidSurface, nullptr);
    if (destroyInstance) destroyInstance(instance, nullptr);
    dlclose(handle);
    out << "\nPrivate driver test complete. No system Vulkan files were changed.";
    return env->NewStringUTF(out.str().c_str());
}
