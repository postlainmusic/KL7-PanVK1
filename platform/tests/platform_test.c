#include "platform/abi/postlain_platform.h"
#include "platform/adapters/android/postlain_android_adapter.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); abort(); } } while (0)
static plf_string_view sv(const char* c) { plf_string_view v = {c, strlen(c)}; return v; }
typedef struct fixture { int starts; int stops; } fixture;
static plf_status start(void* u, plf_context* c) { CHECK(c); ++((fixture*)u)->starts; return PLF_OK; }
static plf_status stop(void* u, plf_context* c) { CHECK(c); ++((fixture*)u)->stops; return PLF_OK; }
int main(void) {
    const plp_api_v1* api = plp_get_api(1, 0);
    CHECK(api && api->struct_size == sizeof(*api) && api->major == 1 && api->minor == 0);
    CHECK(!plp_get_api(2,0) && !plp_get_api(1,1));
    plp_android_state state = {0};
    plp_adapter_v1 adapter = {0}; adapter.struct_size = sizeof(adapter);
    CHECK(plp_android_state_initialize(&state) == PLF_OK);
    CHECK(plp_android_adapter_make(&state, &adapter) == PLF_OK);
    plp_host* host = NULL;
    CHECK(api->create(&adapter, &host) == PLF_OK && host);
    plp_runtime_snapshot shot = {0}; shot.struct_size = sizeof(shot);
    CHECK(api->snapshot(host, &shot) == PLF_OK);
    CHECK(shot.platform == PLP_PLATFORM_ANDROID && !shot.has_capability_observation &&
          shot.controller.registered_modules == 0 && shot.controller.live_foundation_workers == 0);
    plp_feature_result feature = {0}; feature.struct_size = sizeof(feature);
    CHECK(api->assess(host, 1, &feature) == PLF_OK && feature.state == PLP_FEATURE_UNKNOWN);
    CHECK(api->refresh_capabilities(host) == PLF_NOT_FOUND);
    plp_device_info device = {0}; device.struct_size = sizeof(device);
    CHECK(api->device_info(host, &device) == PLF_OK && device.platform == PLP_PLATFORM_ANDROID);
    plc_capability_snapshot caps = {0};
    caps.struct_size = sizeof(caps);
    caps.generation = 1; caps.known=7; caps.hardware=7; caps.os_supported=7;
    caps.permitted=3; caps.runtime_available=7;
    CHECK(plp_android_state_update(&state, &caps) == PLF_OK);
    CHECK(api->refresh_capabilities(host) == PLF_OK);
    plp_event event = {0}; event.struct_size=sizeof(event);
    event.type=PLP_EVENT_CAPABILITIES;
    event.payload=&caps; event.payload_size=sizeof(caps);
    CHECK(api->dispatch(host, &event, NULL) == PLF_OK);
    CHECK(api->assess(host, 1, &feature) == PLF_OK && feature.state == PLP_FEATURE_AVAILABLE);
    CHECK(api->assess(host, 4, &feature) == PLF_OK && feature.state == PLP_FEATURE_RESTRICTED);
    CHECK(api->assess(host, 8, &feature) == PLF_OK && feature.state == PLP_FEATURE_UNKNOWN);
    CHECK(api->snapshot(host, &shot) == PLF_OK && shot.effective_capabilities == 3);
    fixture cb = {0};
    plm_module_descriptor module = {0};
    module.struct_size=sizeof(module); module.contract_major=PLM_CONTRACT_MAJOR;
    module.contract_minor=PLM_CONTRACT_MINOR;
    module.module_id=sv("test"); module.module_version.major=1;
    module.required_capabilities=1; module.start=start; module.stop=stop; module.user=&cb;
    CHECK(api->register_module(host, &module) == PLF_OK);
    CHECK(api->activate_one(host, sv("test")) == PLF_OK && cb.starts == 1);
    caps.generation = 2; caps.permitted = 2;
    CHECK(plp_android_state_update(&state, &caps) == PLF_OK);
    CHECK(api->refresh_capabilities(host) == PLF_OK && cb.stops == 1);
    CHECK(api->assess(host, 1, &feature) == PLF_OK && feature.state == PLP_FEATURE_RESTRICTED);
    CHECK(api->snapshot(host, &shot) == PLF_OK && shot.controller.active_modules == 0);
    plp_resource_signal signal = {0}; signal.struct_size = sizeof(signal);
    signal.generation=1; signal.now_tick=100;
    signal.foreground=1; signal.latency_sensitive=1; signal.max_workers=4;
    signal.max_pending=16; signal.feedback_alpha=500;
    signal.enable_below=200; signal.disable_above=900;
    signal.policy.struct_size=sizeof(signal.policy);
    signal.policy.safety_allowed=1; signal.policy.default_enabled=1;
    plc_controller_adaptation decision = {0}; decision.struct_size=sizeof(decision);
    CHECK(api->reconcile(host, &signal, &decision) == PLF_OK && decision.budget.eligible);
    CHECK(api->reconcile(host, &signal, &decision) == PLF_OK && !decision.applied);
    signal.gpu_pressure=700;
    CHECK(api->reconcile(host, &signal, &decision) == PLF_INVALID_STATE);
    signal.gpu_pressure=0;
    signal.energy_pressure=700;
    CHECK(api->reconcile(host, &signal, &decision) == PLF_INVALID_STATE);
    signal.energy_pressure=0;
    signal.cpu_pressure=500;
    CHECK(api->reconcile(host, &signal, &decision) == PLF_INVALID_STATE);
    signal.cpu_pressure=0;
    plc_resource_budget_decision budget={0}; budget.struct_size=sizeof(budget);
    signal.gpu_pressure=900; signal.energy_pressure=900;
    CHECK(api->evaluate_extended(host, &signal, &budget) == PLF_OK);
    CHECK(api->apply_budget(host, &budget) == PLF_OK);
    event.type = PLP_EVENT_RESOURCE_PRESSURE;
    event.payload = &signal; event.payload_size = sizeof(signal);
    /* New event generation; an exact duplicate is idempotent. */
    signal.generation = 2; signal.now_tick = 200;
    CHECK(api->dispatch(host, &event, &decision) == PLF_OK);
    signal.generation = 1; signal.now_tick = 100;
    CHECK((budget.reason_flags & PLC_RESOURCE_REASON_GPU) &&
          (budget.reason_flags & PLC_RESOURCE_REASON_ENERGY) &&
          budget.worker_limit == 1);
    signal.io_pressure=1001;
    CHECK(api->evaluate_extended(host, &signal, &budget) == PLF_INVALID_ARGUMENT);
    signal.io_pressure=0;
    signal.generation=3; signal.now_tick=300; signal.required_capabilities=1;
    CHECK(api->reconcile(host, &signal, &decision) == PLF_OK && !decision.budget.eligible);
    CHECK(api->snapshot(host, &shot) == PLF_OK &&
          shot.resource_observations >= 3 && shot.rejected_events >= 1);
    caps.generation = 3; caps.permitted = 3;
    CHECK(plp_android_state_update(&state, &caps) == PLF_OK);
    CHECK(api->refresh_capabilities(host) == PLF_OK);
    CHECK(api->activate_one(host, sv("test")) == PLF_OK && cb.starts == 2);
    CHECK(api->stop_one_for(host, sv("test"), 1000) == PLF_OK && cb.stops == 2);
    CHECK(api->unregister_module(host, sv("test")) == PLF_OK);
    CHECK(api->destroy_checked(&host, 1000) == PLF_OK && host == NULL);
    puts("Platform Runtime C ABI, Android adapter, revocation and resource integration PASS");
    return 0;
}
