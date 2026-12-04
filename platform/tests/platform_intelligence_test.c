#include "platform/adapters/android/postlain_android_intelligence.h"
#include "platform/adapters/android/postlain_android_adapter.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define CHECK(x) do {if(!(x)){fprintf(stderr,"FAIL %s:%d: %s\n",__FILE__,__LINE__,#x);abort();}}while(0)
int main(void) {
    plp_android_system_observation s = {0};
    s.struct_size = sizeof(s);
    s.generation = 1;
    CHECK(plp_android_validate_system_observation(&s) == PLF_OK);
    s.battery_permille = 550;
    CHECK(plp_android_validate_system_observation(&s) == PLF_INVALID_ARGUMENT);
    s.observed_mask |= PLP_ANDROID_OBS_BATTERY;
    CHECK(plp_android_validate_system_observation(&s) == PLF_OK);
    s.thermal_status = 3;
    s.observed_mask |= PLP_ANDROID_OBS_THERMAL;
    s.memory_available_bytes = 1000;
    s.memory_total_bytes = 4000;
    s.memory_threshold_bytes = 400;
    s.memory_low = 0;
    s.observed_mask |= PLP_ANDROID_OBS_MEMORY | PLP_ANDROID_OBS_MEMORY_STATE;
    s.display_width_pixels = 1080;
    s.display_height_pixels = 2400;
    s.refresh_millihz = 90000;
    s.observed_mask |= PLP_ANDROID_OBS_DISPLAY;
    s.observed_mask |= PLP_ANDROID_OBS_NOTIFICATION_PERMISSION |
                       PLP_ANDROID_OBS_OVERLAY_PERMISSION |
                       PLP_ANDROID_OBS_USAGE_PERMISSION;
    CHECK(plp_android_validate_system_observation(&s) == PLF_OK);
    plc_capability_snapshot caps = {0}; caps.struct_size=sizeof(caps);
    CHECK(plp_android_capability_snapshot(&s,0,&caps)==PLF_OK);
    CHECK(caps.known & PLP_ANDROID_CAP_THERMAL);
    CHECK((caps.known & PLP_ANDROID_CAP_VULKAN)==0);
    CHECK((caps.permitted & PLP_ANDROID_CAP_NOTIFY)==0);
    CHECK((caps.permitted & PLP_ANDROID_CAP_OVERLAY)==0);
    plp_android_state state={0};
    plp_adapter_v1 adapter={0}; adapter.struct_size=sizeof(adapter);
    CHECK(plp_android_state_initialize(&state)==PLF_OK);
    CHECK(plp_android_adapter_make(&state,&adapter)==PLF_OK);
    const plp_api_v1* api=plp_get_api(1,0);
    plp_host* host=NULL; CHECK(api->create(&adapter,&host)==PLF_OK);
    CHECK(plp_android_state_update(&state,&caps)==PLF_OK);
    CHECK(api->refresh_capabilities(host)==PLF_OK);
    plp_feature_result f={0}; f.struct_size=sizeof(f);
    CHECK(api->assess(host,PLP_ANDROID_CAP_NOTIFY,&f)==PLF_OK &&
          f.state==PLP_FEATURE_RESTRICTED);
    CHECK(api->assess(host,PLP_ANDROID_CAP_VULKAN,&f)==PLF_OK &&
          f.state==PLP_FEATURE_UNKNOWN);
    s.notification_permission=1; s.overlay_permission=1; s.usage_permission=1;
    s.generation++;
    CHECK(plp_android_capability_snapshot(&s,1,&caps)==PLF_OK);
    CHECK(plp_android_state_update(&state,&caps)==PLF_OK);
    CHECK(api->refresh_capabilities(host)==PLF_OK);
    CHECK(api->assess(host,PLP_ANDROID_CAP_NOTIFY | PLP_ANDROID_CAP_OVERLAY |
                        PLP_ANDROID_CAP_USAGE | PLP_ANDROID_CAP_VULKAN,&f)==PLF_OK &&
          f.state==PLP_FEATURE_AVAILABLE);
    plp_android_native_sample before={0},after={0};
    before.struct_size=sizeof(before); after.struct_size=sizeof(after);
    before.valid=after.valid=1;
    before.monotonic_ns=1000000000ULL;
    after.monotonic_ns=1100000000ULL;
    before.process_cpu_ns=1000000ULL;
    after.process_cpu_ns=51000000ULL;
    plp_resource_signal signal={0}; signal.struct_size=sizeof(signal);
    CHECK(plp_android_build_resource_signal(&s,&before,&after,1,4,4,16,&signal)==PLF_OK);
    CHECK(signal.cpu_pressure==125 && signal.memory_pressure==0);
    CHECK(signal.thermal_pressure==500 && signal.energy_pressure==0);
    CHECK(signal.gpu_pressure==0 && signal.io_pressure==0);
    CHECK(signal.policy.safety_allowed==1);
    plc_controller_adaptation decision={0};decision.struct_size=sizeof(decision);
    CHECK(api->reconcile(host,&signal,&decision)==PLF_OK);
    s.battery_permille=100; s.thermal_status=5;
    after.monotonic_ns+=100000000ULL;
    after.process_cpu_ns+=100000000ULL;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,2,4,4,16,&signal)==PLF_OK);
    CHECK(signal.thermal_pressure==900 && signal.energy_pressure==700 &&
          signal.policy.safety_allowed==0);
    CHECK(api->reconcile(host,&signal,&decision)==PLF_OK && !decision.budget.eligible);
    /* Battery/thermal and OS memory safety must remain authoritative, while
     * a busy short measurement is normalized by CPU count. */
    s.memory_low=1;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,3,4,4,16,&signal)==PLF_OK);
    CHECK(signal.memory_pressure==1000);
    s.memory_low=0;
    s.memory_available_bytes=500;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,4,4,4,16,&signal)==PLF_OK);
    CHECK(signal.memory_pressure==250);
    s.memory_available_bytes=200;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,5,4,4,16,&signal)==PLF_OK);
    CHECK(signal.memory_pressure==750);
    s.memory_available_bytes=1000;
    s.memory_threshold_bytes=0;
    CHECK(plp_android_validate_system_observation(&s)==PLF_INVALID_ARGUMENT);
    s.memory_threshold_bytes=400;
    s.observed_mask &= ~PLP_ANDROID_OBS_MEMORY_STATE;
    s.memory_low=0; s.memory_threshold_bytes=0;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,6,4,4,16,&signal)==PLF_NOT_FOUND);
    s.observed_mask |= PLP_ANDROID_OBS_MEMORY_STATE;
    s.memory_threshold_bytes=400;
    s.memory_low=2;
    CHECK(plp_android_validate_system_observation(&s)==PLF_INVALID_ARGUMENT);
    s.memory_low=0;
    /* Replay and missing data must not overwrite a successful last signal. */
    s.generation=3;
    s.observed_mask &= ~(PLP_ANDROID_OBS_MEMORY|PLP_ANDROID_OBS_MEMORY_STATE);
    s.memory_available_bytes=0; s.memory_total_bytes=0;
    s.memory_threshold_bytes=0;
    CHECK(plp_android_build_resource_signal(&s,&before,&after,3,4,4,16,&signal)==PLF_NOT_FOUND);
    CHECK(api->destroy_checked(&host,1000)==PLF_OK && !host);
    plp_android_native_sample n={0}; n.struct_size=sizeof(n);
    plp_android_graphics_info gpu={0}; gpu.struct_size=sizeof(gpu);
#if !defined(__ANDROID__)
    CHECK(plp_android_collect_native(&n)==PLF_NOT_FOUND);
    CHECK(plp_android_probe_graphics(&gpu)==PLF_NOT_FOUND);
#endif
    puts("Android Intelligence observation, permissions and feedback PASS");
    return 0;
}
