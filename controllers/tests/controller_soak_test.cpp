#include "controllers/master/postlain_controller.h"

#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <cstddef>

#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); std::abort(); } } while (0)

namespace {
struct Counters {
    uint32_t initialized = 0, started = 0, suspended = 0;
    uint32_t resumed = 0, stopped = 0, shutdown = 0;
};
plf_string_view sv(const char* id) { return {id, std::strlen(id)}; }
plf_status initialize(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->initialized; return PLF_OK;
}
plf_status start(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->started; return PLF_OK;
}
plf_status suspend(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->suspended; return PLF_OK;
}
plf_status resume(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->resumed; return PLF_OK;
}
plf_status stop(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->stopped; return PLF_OK;
}
plf_status shutdown(void* user, plf_context* foundation) {
    CHECK(foundation); ++static_cast<Counters*>(user)->shutdown; return PLF_OK;
}
plm_module_descriptor make(const char* name, Counters* user, const plm_dependency* dep) {
    plm_module_descriptor d{};
    d.struct_size = sizeof(d); d.contract_major = 1; d.contract_minor = 1;
    d.module_id = sv(name); d.module_version = {1,0};
    d.dependencies = dep; d.dependency_count = dep ? 1U : 0U;
    d.initialize = initialize; d.start = start; d.suspend = suspend;
    d.resume = resume; d.stop = stop; d.shutdown = shutdown; d.user = user;
    return d;
}
} // namespace

int main() {
    static_assert(offsetof(plc_api_v1, suspend_one) > offsetof(plc_api_v1, reconcile));
    const auto* api = plc_get_api(1,2);
    CHECK(api && api->struct_size == sizeof(*api));
    plc_controller* c = nullptr;
    CHECK(api->create(0, &c) == PLF_OK && c);
    Counters counters[4]{};
    const plm_dependency deps[] = {
        {sv("base"),{1,0},0}, {sv("middle"),{1,0},0},
        {sv("upper"),{1,0},0}
    };
    const auto a = make("base", &counters[0], nullptr);
    const auto b = make("middle", &counters[1], &deps[0]);
    const auto d = make("upper", &counters[2], &deps[1]);
    const auto e = make("leaf", &counters[3], &deps[2]);
    CHECK(api->register_module(c,&e)==PLF_OK);
    CHECK(api->register_module(c,&d)==PLF_OK);
    CHECK(api->register_module(c,&b)==PLF_OK);
    CHECK(api->register_module(c,&a)==PLF_OK);
    constexpr uint32_t cycles=10000;
    plc_controller_snapshot snapshot{};
    snapshot.struct_size=sizeof(snapshot);
    for (uint32_t i=0; i<cycles; ++i) {
        CHECK(api->activate_one(c,sv("leaf"))==PLF_OK);
        CHECK(api->suspend_one(c,sv("base"))==PLF_OK);
        if (i%1000==0) {
            CHECK(api->snapshot(c,&snapshot)==PLF_OK);
            CHECK(snapshot.active_modules==0 && snapshot.live_foundation_workers==0);
        }
        CHECK(api->resume_one(c,sv("leaf"))==PLF_OK);
        CHECK(api->stop_one(c,sv("base"))==PLF_OK);
    }
    for (const auto& count:counters) {
        CHECK(count.initialized==cycles && count.started==cycles);
        CHECK(count.suspended==cycles && count.resumed==cycles);
        CHECK(count.stopped==cycles && count.shutdown==cycles);
    }
    CHECK(api->snapshot(c,&snapshot)==PLF_OK);
    CHECK(snapshot.active_modules==0 && snapshot.live_foundation_workers==0);
    plc_controller_observation o{};
    o.struct_size=sizeof(o); o.foreground=1;
    o.max_workers=16; o.max_pending=128; o.feedback_alpha=500;
    o.enable_below=250; o.disable_above=850; o.cooldown_ticks=5;
    o.policy.struct_size=sizeof(o.policy);
    o.policy.safety_allowed=1; o.policy.default_enabled=1;
    plc_controller_adaptation decision{};
    decision.struct_size=sizeof(decision);
    for(uint32_t i=1;i<=100000;++i) {
        o.generation=i; o.now_tick=i;
        o.cpu_pressure=(i%1000<500) ? 100U : 900U;
        CHECK(api->reconcile(c,&o,&decision)==PLF_OK);
        CHECK(decision.smoothed_pressure<=1000 && decision.predicted_pressure<=1000);
        CHECK(decision.budget.worker_limit>=1);
    }
    CHECK(api->stop_all_for(c,2000)==PLF_OK);
    CHECK(api->destroy_checked(&c,2000)==PLF_OK && !c);
    std::puts("10,000 lifecycle cycles and 100,000 event reconciliations passed");
}
