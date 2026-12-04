#include "platform/adapters/android/postlain_android_intelligence.h"
#include <cstdint>
#include <cstring>
#ifdef __ANDROID__
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>
#include <vulkan/vulkan.h>
#endif

namespace {
bool is_blank(const plp_android_system_observation& s, uint32_t bit,
              uint64_t a, uint64_t b = 0, uint64_t c = 0) {
    return (s.observed_mask & bit) != 0 || (a == 0 && b == 0 && c == 0);
}
}

extern "C" plf_status plp_android_validate_system_observation(
    const plp_android_system_observation* s) {
    if (!s || s->struct_size != sizeof(*s) ||
        s->observed_mask & ~(PLP_ANDROID_OBS_BATTERY|PLP_ANDROID_OBS_THERMAL|
                             PLP_ANDROID_OBS_MEMORY|PLP_ANDROID_OBS_DISPLAY|
                             PLP_ANDROID_OBS_NOTIFICATION_PERMISSION|PLP_ANDROID_OBS_OVERLAY_PERMISSION|
                             PLP_ANDROID_OBS_USAGE_PERMISSION|PLP_ANDROID_OBS_MEMORY_STATE))
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_BATTERY) && s->battery_permille > 1000)
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_THERMAL) && s->thermal_status > 6)
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_MEMORY) &&
        (!s->memory_total_bytes || s->memory_available_bytes > s->memory_total_bytes))
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_DISPLAY) &&
        (!s->display_width_pixels || !s->display_height_pixels ||
         !s->refresh_millihz))
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_NOTIFICATION_PERMISSION) &&
        s->notification_permission > 1)
        return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_OVERLAY_PERMISSION) &&
        s->overlay_permission > 1) return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_USAGE_PERMISSION) &&
        s->usage_permission > 1) return PLF_INVALID_ARGUMENT;
    if ((s->observed_mask & PLP_ANDROID_OBS_MEMORY_STATE) &&
        (s->memory_low > 1 || s->memory_threshold_bytes == 0 ||
         !(s->observed_mask & PLP_ANDROID_OBS_MEMORY) ||
         s->memory_threshold_bytes > s->memory_total_bytes))
        return PLF_INVALID_ARGUMENT;
    if (!is_blank(*s, PLP_ANDROID_OBS_MEMORY_STATE, s->memory_low,
                  s->memory_threshold_bytes) ||
        !is_blank(*s, PLP_ANDROID_OBS_BATTERY, s->battery_permille) ||
        !is_blank(*s, PLP_ANDROID_OBS_THERMAL, s->thermal_status) ||
        !is_blank(*s, PLP_ANDROID_OBS_MEMORY, s->memory_total_bytes, s->memory_available_bytes) ||
        !is_blank(*s, PLP_ANDROID_OBS_DISPLAY, s->display_width_pixels,
                  s->display_height_pixels, s->refresh_millihz) ||
        !is_blank(*s, PLP_ANDROID_OBS_NOTIFICATION_PERMISSION, s->notification_permission) ||
        !is_blank(*s, PLP_ANDROID_OBS_OVERLAY_PERMISSION, s->overlay_permission) ||
        !is_blank(*s, PLP_ANDROID_OBS_USAGE_PERMISSION, s->usage_permission))
        return PLF_INVALID_ARGUMENT;
    return PLF_OK;
}

extern "C" plf_status plp_android_capability_snapshot(
    const plp_android_system_observation* s, uint32_t vulkan,
    plc_capability_snapshot* out) {
    if (!out || out->struct_size != sizeof(*out) || vulkan > 1)
        return PLF_INVALID_ARGUMENT;
    const auto status = plp_android_validate_system_observation(s);
    if (status != PLF_OK) return status;
    plc_capability_snapshot c{};
    c.struct_size = sizeof(c);
    c.generation = s->generation;
    const uint64_t common = static_cast<uint64_t>(s->observed_mask &
        (PLP_ANDROID_OBS_BATTERY|PLP_ANDROID_OBS_THERMAL|PLP_ANDROID_OBS_MEMORY|
         PLP_ANDROID_OBS_DISPLAY));
    c.known = common | (s->observed_mask & (PLP_ANDROID_OBS_NOTIFICATION_PERMISSION|
                                     PLP_ANDROID_OBS_OVERLAY_PERMISSION|
                                     PLP_ANDROID_OBS_USAGE_PERMISSION)) |
              (vulkan ? PLP_ANDROID_CAP_VULKAN : 0);
    c.hardware = common | (s->observed_mask & (PLP_ANDROID_OBS_NOTIFICATION_PERMISSION|
                                     PLP_ANDROID_OBS_OVERLAY_PERMISSION|
                                     PLP_ANDROID_OBS_USAGE_PERMISSION)) |
                 (vulkan ? PLP_ANDROID_CAP_VULKAN : 0);
    c.os_supported = c.hardware;
    c.runtime_available = c.hardware;
    c.permitted = common | (vulkan ? PLP_ANDROID_CAP_VULKAN : 0);
    if (s->observed_mask & PLP_ANDROID_OBS_NOTIFICATION_PERMISSION) {
        if (s->notification_permission) c.permitted |= PLP_ANDROID_CAP_NOTIFY;
    }
    if ((s->observed_mask & PLP_ANDROID_OBS_OVERLAY_PERMISSION) && s->overlay_permission)
        c.permitted |= PLP_ANDROID_CAP_OVERLAY;
    if ((s->observed_mask & PLP_ANDROID_OBS_USAGE_PERMISSION) && s->usage_permission)
        c.permitted |= PLP_ANDROID_CAP_USAGE;
    *out = c;
    return PLF_OK;
}

extern "C" plf_status plp_android_build_resource_signal(
    const plp_android_system_observation* observation,
    const plp_android_native_sample* before,
    const plp_android_native_sample* after,
    uint64_t generation, uint32_t logical_cpu_count,
    uint32_t max_workers, uint32_t max_pending,
    plp_resource_signal* out) {
    if (!out || out->struct_size != sizeof(*out) || !before || !after ||
        before->struct_size != sizeof(*before) || after->struct_size != sizeof(*after) ||
        logical_cpu_count == 0 || logical_cpu_count > 256 ||
        max_workers == 0 || max_workers > PLF_MAX_WORKERS ||
        max_pending == 0 || max_pending > PLF_MAX_PENDING_TASKS)
        return PLF_INVALID_ARGUMENT;
    const auto validated = plp_android_validate_system_observation(observation);
    if (validated != PLF_OK) return validated;
    if (!(observation->observed_mask & PLP_ANDROID_OBS_MEMORY) ||
        !(observation->observed_mask & PLP_ANDROID_OBS_MEMORY_STATE) ||
        !(observation->observed_mask & PLP_ANDROID_OBS_THERMAL) ||
        before->valid != 1 || after->valid != 1 ||
        after->monotonic_ns <= before->monotonic_ns ||
        after->process_cpu_ns < before->process_cpu_ns)
        return PLF_NOT_FOUND;
    const uint64_t elapsed = after->monotonic_ns - before->monotonic_ns;
    const uint64_t consumed = after->process_cpu_ns - before->process_cpu_ns;
    /* Use division before scaling to avoid uint64 overflow for long windows. */
    /* Divide with integer arithmetic without multiplying enormous clock deltas.
     * 1000*cpu_time/(elapsed*logical cores) is a PROCESS share, not load. */
    const uint64_t per_device = elapsed > UINT64_MAX / logical_cpu_count ?
        UINT64_MAX : elapsed * logical_cpu_count;
    const uint64_t cpu_denominator = per_device / 1000ULL +
                                     (per_device % 1000ULL ? 1ULL : 0ULL);
    const uint32_t cpu = consumed >= per_device ? 1000U :
        static_cast<uint32_t>(consumed / cpu_denominator);
    /* Android supplies the low-memory threshold, so raw RAM occupancy is not
     * itself a reason to disable Controller-owned work. */
    const uint64_t threshold = observation->memory_threshold_bytes;
    const uint64_t available = observation->memory_available_bytes;
    const uint32_t memory = observation->memory_low ? 1000U :
        (threshold <= UINT64_MAX / 2ULL && available >= threshold * 2ULL) ? 0U :
        available >= threshold ? 250U : 750U;
    static constexpr uint32_t thermal[7] = {0, 100, 250, 500, 750, 900, 1000};
    plp_resource_signal s{};
    s.struct_size = sizeof(s);
    s.generation = generation;
    s.now_tick = after->monotonic_ns / 1000000ULL;
    s.foreground = 1;
    s.latency_sensitive = 1;
    s.cpu_pressure = cpu;
    s.memory_pressure = memory;
    s.thermal_pressure = thermal[observation->thermal_status];
    s.energy_pressure = observation->observed_mask & PLP_ANDROID_OBS_BATTERY ?
        (observation->battery_permille <= 150 ? 700 :
         observation->battery_permille <= 300 ? 350 : 0) : 0;
    s.max_workers = max_workers;
    s.max_pending = max_pending;
    s.feedback_alpha = 250;
    s.enable_below = 250;
    s.disable_above = 750;
    s.cooldown_ticks = 1000;
    s.policy.struct_size = sizeof(s.policy);
    s.policy.safety_allowed = observation->thermal_status < 5 ? 1U : 0U;
    s.policy.default_enabled = 1;
    *out = s;
    return PLF_OK;
}

extern "C" plf_status plp_android_collect_native(plp_android_native_sample* out) {
    if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    plp_android_native_sample s{};
    s.struct_size = sizeof(s);
    timespec elapsed{}, cpu{};
    if (clock_gettime(CLOCK_MONOTONIC, &elapsed) != 0 ||
        clock_gettime(CLOCK_PROCESS_CPUTIME_ID, &cpu) != 0) return PLF_INTERNAL_ERROR;
    s.monotonic_ns = static_cast<uint64_t>(elapsed.tv_sec)*1000000000ULL +
                     static_cast<uint64_t>(elapsed.tv_nsec);
    s.process_cpu_ns = static_cast<uint64_t>(cpu.tv_sec)*1000000000ULL +
                       static_cast<uint64_t>(cpu.tv_nsec);
    rusage ru{};
    if (getrusage(RUSAGE_SELF, &ru) == 0 && ru.ru_maxrss > 0)
        s.process_peak_rss_bytes = static_cast<uint64_t>(ru.ru_maxrss)*1024ULL;
    const long pages = sysconf(_SC_PHYS_PAGES);
    const long available = sysconf(_SC_AVPHYS_PAGES);
    const long page_size = sysconf(_SC_PAGESIZE);
    if (pages > 0 && page_size > 0) {
        s.system_total_memory_bytes = static_cast<uint64_t>(pages) *
                                      static_cast<uint64_t>(page_size);
        if (available >= 0 && available <= pages)
            s.system_available_memory_bytes = static_cast<uint64_t>(available) *
                                              static_cast<uint64_t>(page_size);
    }
    s.valid = 1;
    *out = s;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
}

extern "C" plf_status plp_android_probe_graphics(plp_android_graphics_info* out) {
    if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    plp_android_graphics_info info{};
    info.struct_size = sizeof(info);
    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName = "POSTLAIN KL7 diagnostic";
    app.apiVersion = VK_API_VERSION_1_0;
    VkInstanceCreateInfo create{};
    create.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    create.pApplicationInfo = &app;
    VkInstance instance = VK_NULL_HANDLE;
    const auto status = vkCreateInstance(&create, nullptr, &instance);
    if (status != VK_SUCCESS) return PLF_NOT_FOUND;
    uint32_t n = 0;
    VkResult result = vkEnumeratePhysicalDevices(instance, &n, nullptr);
    if (result != VK_SUCCESS || n == 0) {
        vkDestroyInstance(instance, nullptr);
        return PLF_NOT_FOUND;
    }
    if (n > 16) {
        vkDestroyInstance(instance, nullptr);
        return PLF_BUFFER_TOO_SMALL;
    }
    VkPhysicalDevice devices[16]{};
    result = vkEnumeratePhysicalDevices(instance, &n, devices);
    if (result == VK_SUCCESS && n != 0) {
        VkPhysicalDeviceProperties p{};
        vkGetPhysicalDeviceProperties(devices[0], &p);
        info.available = 1;
        info.device_count = n;
        info.api_major = VK_VERSION_MAJOR(p.apiVersion);
        info.api_minor = VK_VERSION_MINOR(p.apiVersion);
        info.api_patch = VK_VERSION_PATCH(p.apiVersion);
        info.driver_version_raw = p.driverVersion;
        info.vendor_id = p.vendorID;
        info.device_id = p.deviceID;
        std::memcpy(info.device_name, p.deviceName, sizeof(info.device_name));
        info.device_name[sizeof(info.device_name)-1] = '\0';
    }
    vkDestroyInstance(instance, nullptr);
    if (!info.available) return PLF_NOT_FOUND;
    *out = info;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
}
