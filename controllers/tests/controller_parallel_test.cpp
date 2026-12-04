#include "controllers/master/postlain_controller.h"
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <thread>

#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "parallel qualification failed line %d: %s\n",__LINE__,#x); std::abort(); } } while (0)
namespace {
struct Scenario {
    std::atomic<int> in_flight{0}, peak{0}, starts{0}, stops{0}, shutdowns{0};
    std::atomic<bool> prerequisite_ready{false};
};
struct Node {
    Scenario* scene;
    bool fail=false, requires_prerequisite=false, establishes_prerequisite=false;
    int shutdown_failures=0;
};
plf_string_view sv(const char* s) { return {s,std::strlen(s)}; }
plf_status start(void* v, plf_context* foundation) {
    CHECK(foundation);
    auto* n=static_cast<Node*>(v);
    auto* s=n->scene;
    const int active=s->in_flight.fetch_add(1,std::memory_order_acq_rel)+1;
    int observed=s->peak.load(std::memory_order_relaxed);
    while(observed<active && !s->peak.compare_exchange_weak(observed,active,
                                                              std::memory_order_relaxed)) {}
    std::this_thread::sleep_for(std::chrono::milliseconds(15));
    const bool ready=!n->requires_prerequisite ||
                     s->prerequisite_ready.load(std::memory_order_acquire);
    if(n->establishes_prerequisite)
        s->prerequisite_ready.store(true,std::memory_order_release);
    s->starts.fetch_add(1,std::memory_order_relaxed);
    s->in_flight.fetch_sub(1,std::memory_order_acq_rel);
    return n->fail || !ready ? static_cast<plf_status>(PLF_INTERNAL_ERROR)
                             : static_cast<plf_status>(PLF_OK);
}
plf_status stop(void* v, plf_context* foundation) {
    CHECK(foundation);
    static_cast<Node*>(v)->scene->stops.fetch_add(1,std::memory_order_relaxed);
    return PLF_OK;
}
plf_status shutdown(void* v, plf_context* foundation) {
    CHECK(foundation);
    auto* n=static_cast<Node*>(v);
    n->scene->shutdowns.fetch_add(1,std::memory_order_relaxed);
    if (n->shutdown_failures>0) {
        --n->shutdown_failures;
        return PLF_INTERNAL_ERROR;
    }
    return PLF_OK;
}
plm_module_descriptor descriptor(const char* id,Node* n,const plm_dependency* dependency=nullptr) {
    plm_module_descriptor d{};
    d.struct_size=sizeof(d);d.contract_major=PLM_CONTRACT_MAJOR;
    d.contract_minor=PLM_CONTRACT_MINOR;d.module_id=sv(id);d.module_version={1,0};
    d.user=n;d.start=start;d.stop=stop;d.shutdown=shutdown;
    d.dependencies=dependency;d.dependency_count=dependency?1U:0U;
    return d;
}
plm_module_state state(const plc_api_v1* api, plc_controller* c,const char* id) {
    plm_module_state result=99;
    CHECK(api->get_state(c,sv(id),&result)==PLF_OK);
    return result;
}
plc_resource_budget_decision four_worker_budget() {
    plc_resource_budget_decision budget{};
    budget.struct_size=sizeof(budget);budget.eligible=PLC_RESOURCE_ELIGIBLE;
    budget.worker_limit=4;budget.max_pending=32;
    return budget;
}
}
int main() {
    const auto* api=plc_get_api(1,5);
    CHECK(api && api->activate_all_parallel && plc_get_api(1,6) && !plc_get_api(1,7));
    {
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);
        Scenario scene{};
        Node nodes[5]{{&scene,false,false,true},{&scene},{&scene},{&scene},
                      {&scene,false,true,false}};
        const plm_dependency parent{sv("root0"),{1,0},0};
        auto a=descriptor("root0",&nodes[0]);
        auto b=descriptor("root1",&nodes[1]);
        auto d=descriptor("root2",&nodes[2]);
        auto e=descriptor("root3",&nodes[3]);
        auto child=descriptor("child",&nodes[4],&parent);
        CHECK(api->register_module(c,&child)==PLF_OK);
        CHECK(api->register_module(c,&a)==PLF_OK);
        CHECK(api->register_module(c,&b)==PLF_OK);
        CHECK(api->register_module(c,&d)==PLF_OK);
        CHECK(api->register_module(c,&e)==PLF_OK);
        auto budget=four_worker_budget();
        CHECK(api->apply_budget(c,&budget)==PLF_OK);
        CHECK(api->activate_all_parallel(c,0)==PLF_INVALID_ARGUMENT);
        CHECK(api->activate_all_parallel(c,17)==PLF_INVALID_ARGUMENT);
        CHECK(api->activate_all_parallel(c,4)==PLF_OK);
        CHECK(scene.starts.load()==5 && scene.peak.load()>=2);
        CHECK(state(api,c,"child")==PLM_ACTIVE && scene.prerequisite_ready.load());
        CHECK(api->activate_all_parallel(c,4)==PLF_OK && scene.starts.load()==5);
        CHECK(api->stop_all_for(c,5000)==PLF_OK);
        CHECK(scene.stops.load()==5 && scene.shutdowns.load()==5);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==nullptr);
    }
    {
        // Failed parallel activation must undo only newly started modules,
        // preserving modules which were already active at entry.
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);
        Scenario scene{};
        Node prior{&scene},good{&scene},failed{&scene,true};
        auto a=descriptor("prior",&prior);
        auto b=descriptor("good",&good);
        auto d=descriptor("failed",&failed);
        CHECK(api->register_module(c,&a)==PLF_OK);
        CHECK(api->register_module(c,&b)==PLF_OK);
        CHECK(api->register_module(c,&d)==PLF_OK);
        auto budget=four_worker_budget();
        CHECK(api->apply_budget(c,&budget)==PLF_OK);
        CHECK(api->activate_one(c,sv("prior"))==PLF_OK);
        CHECK(api->activate_all_parallel(c,4)==PLF_INTERNAL_ERROR);
        CHECK(state(api,c,"prior")==PLM_ACTIVE);
        CHECK(state(api,c,"good")==PLM_REGISTERED);
        CHECK(state(api,c,"failed")==PLM_FAILED);
        CHECK(scene.stops.load()==1 && scene.shutdowns.load()==2);
        CHECK(api->stop_all_for(c,5000)==PLF_OK);
        CHECK(scene.stops.load()==2 && scene.shutdowns.load()==3);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==nullptr);
    }
    {
        // Callback start fails and its first cleanup attempt ALSO fails.
        // Controller must retain both the failed userdata and already-started
        // siblings, then checked destruction must safely retry cleanup.
        plc_controller* c=nullptr;
        CHECK(api->create(0,&c)==PLF_OK);
        Scenario scene{};
        Node good{&scene}, bad{&scene,true,false,false,1};
        auto first=descriptor("good",&good);
        auto second=descriptor("bad",&bad);
        CHECK(api->register_module(c,&first)==PLF_OK);
        CHECK(api->register_module(c,&second)==PLF_OK);
        auto budget=four_worker_budget();
        CHECK(api->apply_budget(c,&budget)==PLF_OK);
        CHECK(api->activate_all_parallel(c,4)==PLF_INTERNAL_ERROR);
        CHECK(state(api,c,"bad")==PLM_FAILED);
        CHECK(state(api,c,"good")==PLM_ACTIVE);
        CHECK(scene.stops.load()==0 && scene.shutdowns.load()==1);
        CHECK(api->destroy_checked(&c,5000)==PLF_OK && c==nullptr);
        CHECK(scene.stops.load()==1 && scene.shutdowns.load()==3);
    }
    std::puts("parallel activation dependency ordering, overlap and rollback passed");
}
