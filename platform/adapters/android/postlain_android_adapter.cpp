#include "platform/adapters/android/postlain_android_adapter.h"
#include <cstdlib>
#ifdef __ANDROID__
#include <sys/system_properties.h>
#include <unistd.h>
#endif

namespace {
plf_status read_device(void*, plp_device_info* out) {
    if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
    plp_device_info info{};
    info.struct_size = sizeof(info);
    info.platform = PLP_PLATFORM_ANDROID;
#ifdef __ANDROID__
    char value[PROP_VALUE_MAX] = {};
    if (__system_property_get("ro.build.version.sdk", value) > 0) {
        const long parsed = std::strtol(value, nullptr, 10);
        if (parsed > 0 && parsed <= 10000) info.os_api_level = static_cast<uint32_t>(parsed);
    }
    const long cores = sysconf(_SC_NPROCESSORS_ONLN);
    if (cores > 0 && static_cast<unsigned long>(cores) <= UINT32_MAX)
        info.cpu_logical_count = static_cast<uint32_t>(cores);
    const long pages = sysconf(_SC_PHYS_PAGES);
    const long page_size = sysconf(_SC_PAGESIZE);
    if (pages > 0 && page_size > 0)
        info.physical_memory_bytes = static_cast<uint64_t>(pages) *
                                     static_cast<uint64_t>(page_size);
#endif
    /* GPU driver/features and permissions are intentionally unknown until a
     * host application supplies verified data through state_update. */
    *out = info;
    return PLF_OK;
}
plf_status read_capabilities(void* user, plc_capability_snapshot* out) {
    const auto* state = static_cast<const plp_android_state*>(user);
    if (!state || !out || out->struct_size != sizeof(*out) ||
        state->struct_size != sizeof(*state)) return PLF_INVALID_ARGUMENT;
    if (!state->has_observation) return PLF_NOT_FOUND;
    *out = state->observed;
    return PLF_OK;
}
}
extern "C" plf_status plp_android_state_initialize(plp_android_state* state) {
    if (!state) return PLF_INVALID_ARGUMENT;
    *state = {};
    state->struct_size = sizeof(*state);
    state->observed.struct_size = sizeof(state->observed);
    return PLF_OK;
}
extern "C" plf_status plp_android_state_update(
    plp_android_state* state, const plc_capability_snapshot* observed) {
    if (!state || state->struct_size != sizeof(*state) || !observed ||
        observed->struct_size != sizeof(*observed) || observed->reserved)
        return PLF_INVALID_ARGUMENT;
    if (state->has_observation) {
        const auto& old = state->observed;
        if (observed->generation < old.generation) return PLF_INVALID_STATE;
        if (observed->generation == old.generation &&
            (observed->known != old.known || observed->hardware != old.hardware ||
             observed->os_supported != old.os_supported ||
             observed->permitted != old.permitted ||
             observed->runtime_available != old.runtime_available))
            return PLF_INVALID_STATE;
    }
    state->observed = *observed;
    state->has_observation = 1;
    return PLF_OK;
}
extern "C" plf_status plp_android_adapter_make(plp_android_state* state,
                                                plp_adapter_v1* adapter) {
    if (!state || state->struct_size != sizeof(*state) ||
        !adapter || adapter->struct_size != sizeof(*adapter))
        return PLF_INVALID_ARGUMENT;
    plp_adapter_v1 next{};
    next.struct_size = sizeof(next);
    next.major = PLP_ADAPTER_MAJOR;
    next.minor = PLP_ADAPTER_MINOR;
    next.platform = PLP_PLATFORM_ANDROID;
    next.user = state;
    next.device_info = read_device;
    next.capabilities = read_capabilities;
    *adapter = next;
    return PLF_OK;
}
