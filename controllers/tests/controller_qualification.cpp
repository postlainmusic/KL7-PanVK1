#include "controllers/capability/postlain_capability.h"
#include "controllers/lifecycle/postlain_recovery.h"
#include "controllers/policy/postlain_policy.h"
#include "controllers/resource/postlain_resource.h"
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"qualification failure line %d\n",__LINE__); std::abort(); } } while (0)
static uint64_t seed = 0x9e3779b97f4a7c15ULL;
static uint64_t random64() {
    seed ^= seed >> 12; seed ^= seed << 25; seed ^= seed >> 27;
    return seed * 2685821657736338717ULL;
}
int main() {
    for (int i = 0; i < 100000; ++i) {
        const uint64_t available = random64(), required = random64();
        plc_capability_result cap{sizeof(plc_capability_result),0,0,0,0};
        CHECK(plc_capability_evaluate(available,required,&cap)==PLF_OK);
        CHECK(cap.available==available && cap.required==required);
        CHECK(cap.missing==(required & ~available));
        CHECK((cap.supported!=0)==((required & ~available)==0));
        plc_capability_snapshot snap{};
        snap.struct_size=sizeof(snap);
        snap.known=random64(); snap.hardware=available;
        snap.os_supported=random64(); snap.permitted=random64();
        snap.runtime_available=random64(); snap.generation=static_cast<uint64_t>(i);
        plc_capability_assessment assessed{};
        assessed.struct_size=sizeof(assessed);
        CHECK(plc_capability_assess(&snap,required,&assessed)==PLF_OK);
        CHECK((assessed.missing & assessed.unknown)==0);
        CHECK((assessed.available & ~snap.known)==0);
        CHECK((assessed.supported!=0)==((assessed.missing | assessed.unknown)==0));
        plc_feedback_request f{sizeof(plc_feedback_request),
                               static_cast<uint32_t>(random64()%1001),
                               static_cast<uint32_t>(random64()%1001),
                               static_cast<uint32_t>(random64()%1001)};
        plc_feedback_decision d{};
        d.struct_size=sizeof(d);
        CHECK(plc_policy_feedback(&f,&d)==PLF_OK);
        CHECK(d.smoothed<=1000 && d.predicted<=1000);
        plc_adaptive_request ar{};
        ar.struct_size=sizeof(ar);
        ar.safety_allowed=1; ar.current_enabled=static_cast<uint32_t>(random64()%2);
        ar.pressure_per_mille=static_cast<uint32_t>(random64()%1001);
        ar.enable_below=200; ar.disable_above=800;
        ar.last_transition_tick=10; ar.now_tick=20; ar.cooldown_ticks=7;
        plc_adaptive_decision ad{};
        ad.struct_size=sizeof(ad);
        CHECK(plc_policy_adapt(&ar,&ad)==PLF_OK && ad.enabled<=1);
        if (ar.pressure_per_mille>200 && ar.pressure_per_mille<800)
            CHECK(ad.enabled==ar.current_enabled);
        plc_recovery_request rr{};
        rr.struct_size=sizeof(rr); rr.attempt=static_cast<uint32_t>(random64()%10);
        rr.max_attempts=10; rr.safety_allowed=1; rr.dependencies_ready=1;
        rr.base_backoff_ticks=10; rr.max_backoff_ticks=1000;
        rr.now_tick=1000; rr.last_failure_tick=999;
        plc_recovery_decision rd{};
        rd.struct_size=sizeof(rd);
        CHECK(plc_lifecycle_recovery(&rr,&rd)==PLF_OK);
        CHECK(rd.action==PLC_RECOVERY_DEFER || rd.action==PLC_RECOVERY_RETRY ||
              rd.action==PLC_RECOVERY_STOP);
    }
    std::puts("controller deterministic property smoke: 100000 iterations passed");
}
