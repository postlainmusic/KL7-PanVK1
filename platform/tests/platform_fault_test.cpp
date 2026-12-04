#include "platform/abi/postlain_platform.h"
#include "platform/sdk/postlain_platform.hpp"
#if defined(NDEBUG)
#undef NDEBUG
#endif
#include <cassert>
#include <cstdio>
#include <stdexcept>

struct Faults {
    const plp_api_v1* api = nullptr;
    plp_host* host = nullptr;
    unsigned nested_blocked = 0;
};
static plf_status reentrant(void* user, plc_capability_snapshot* out) {
    auto* f = static_cast<Faults*>(user);
    plp_runtime_snapshot shot{};
    shot.struct_size = sizeof(shot);
    if (f->api->snapshot(f->host, &shot) == PLF_INVALID_STATE) ++f->nested_blocked;
    out->struct_size = sizeof(*out);
    out->generation = 1;
    out->known = 1; out->hardware = 1;
    out->os_supported = 1; out->permitted = 1; out->runtime_available = 1;
    return PLF_OK;
}
static plf_status malicious(void*, plc_capability_snapshot* out) {
    out->struct_size = 1;
    return PLF_OK;
}
static plf_status throw_device(void*, plp_device_info*) {
    throw std::runtime_error("broken adapter");
}
int main() {
    const auto* api = plp_get_api(1, 0);
    assert(api != nullptr);
    plp_host* h = nullptr;
    assert(api->create(nullptr, &h) == PLF_INVALID_ARGUMENT && h == nullptr);
    Faults faults{api, nullptr, 0};
    plp_adapter_v1 adapter{};
    adapter.struct_size = sizeof(adapter);
    adapter.major = PLP_ADAPTER_MAJOR;
    adapter.minor = PLP_ADAPTER_MINOR;
    adapter.platform = PLP_PLATFORM_ANDROID;
    adapter.user = &faults;
    adapter.capabilities = reentrant;
    adapter.device_info = throw_device;
    assert(api->create(&adapter, &h) == PLF_OK);
    faults.host = h;
    postlain::platform::HostView view(h);
    assert(view.available());
    plp_runtime_snapshot sdk_shot{};
    assert(view.snapshot(sdk_shot) == PLF_OK);
    assert(api->refresh_capabilities(h) == PLF_OK && faults.nested_blocked == 1);
    plp_device_info dev{};
    dev.struct_size = sizeof(dev);
    assert(api->device_info(h, &dev) == PLF_INTERNAL_ERROR);
    plc_capability_snapshot conflict{};
    conflict.struct_size = sizeof(conflict);
    conflict.generation = 1; conflict.known = 1;
    conflict.hardware = 1; conflict.os_supported = 1; conflict.permitted = 0;
    conflict.runtime_available = 1;
    assert(api->ingest_capabilities(h, &conflict) == PLF_INVALID_STATE);
    plp_runtime_snapshot shot{};
    shot.struct_size = sizeof(shot);
    assert(api->snapshot(h, &shot) == PLF_OK);
    assert(shot.effective_capabilities == 1 && shot.adapter_errors == 1 &&
           shot.rejected_events == 1);
    /* A malformed adapter cannot poison an authoritative prior observation. */
    adapter.capabilities = malicious;
    /* API copies its adapter at creation: changing a caller-side descriptor
       must not change the host's callback. */
    assert(api->refresh_capabilities(h) == PLF_OK);
    assert(api->destroy_checked(&h, 1000) == PLF_OK && h == nullptr);
    adapter.capabilities = malicious;
    assert(api->create(&adapter, &h) == PLF_OK);
    assert(api->refresh_capabilities(h) == PLF_INCOMPATIBLE_SCHEMA);
    shot = {}; shot.struct_size = sizeof(shot);
    assert(api->snapshot(h, &shot) == PLF_OK && !shot.has_capability_observation &&
           shot.adapter_errors == 1);
    assert(api->destroy_checked(&h, 1000) == PLF_OK && !h);
    std::puts("Platform Runtime adapter fault isolation PASS");
}
