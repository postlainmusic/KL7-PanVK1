#include "platform/ultimate/postlain_unified_coordinator.h"
#include <cstdio>
#include <cstdlib>
#include <cstdint>
#define CHECK(x) do {if(!(x)){std::fprintf(stderr,"COORD FAIL %d %s\n",__LINE__,#x);std::abort();}}while(0)

struct Counter {
    plu_coordinator* coordinator=nullptr;
    uint32_t callbacks=0;
    uint64_t units=0;
    bool fail=false;
    bool raises=false;
};
static plf_status execute(void* ctx,uint32_t units,void* scratch,uint64_t bytes) {
    auto& c=*static_cast<Counter*>(ctx);
    ++c.callbacks;c.units+=units;
    if(bytes) {
        CHECK(scratch!=nullptr);
        for(uint64_t i=0;i<bytes;++i)
            static_cast<unsigned char*>(scratch)[i]=static_cast<unsigned char>(i);
    } else CHECK(scratch==nullptr);
    if(c.coordinator) {
        plu_coord_snapshot snap{};snap.struct_size=sizeof(snap);
        CHECK(plu_coord_snapshot_state(c.coordinator,&snap)==PLF_INVALID_STATE);
    }
    if(c.raises)throw 19;
    return c.fail?PLF_INTERNAL_ERROR:PLF_OK;
}
static plu_coord_config config() {
    plu_coord_config c{};
    c.struct_size=sizeof(c);
    c.core.struct_size=sizeof(c.core);
    c.core.observation_max_age_ns=500000000ULL;
    c.core.recovery_cooldown_ns=3;
    c.core.maximum_memory_bytes=512;
    c.core.limit_units_per_epoch=300;
    c.cpu_budget_ns=100000000;
    c.gpu_budget_ns=100000000;
    c.io_budget_ns=100000000;
    c.estimated_energy_budget_uj=5000;
    c.minimum_available_memory_bytes=1000;
    c.battery_power_advisory_uw=4000000;
    c.breaker_cooldown_ns=50;
    c.breaker_failure_threshold=2;
    c.maximum_jobs_per_tick=3;
    c.battery_conserve_below_permille=300;
    return c;
}
static plu_coord_signal signal_at(uint64_t now,uint32_t thermal=0,uint64_t ram=10000,
                                  uint32_t battery=800,uint64_t watts=1000000) {
    plu_coord_signal s{};s.struct_size=sizeof(s);
    s.known_mask=PLU_COORD_BATTERY_LEVEL|
                 PLU_COORD_BATTERY_TERMINAL_POWER|PLU_COORD_AVAILABLE_MEMORY;
    s.now_ns=now;
    s.os.struct_size=sizeof(s.os);
    s.os.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|PLP_ACTIVE_ENV_POWER;
    s.os.monotonic_ns=now;
    s.os.thermal_status=thermal;
    s.available_memory_bytes=ram;
    s.battery_level_permille=battery;
    s.battery_terminal_power_uw=watts;
    return s;
}
static plu_coord_job job(uint32_t id,uint32_t kind,uint32_t priority,Counter* counter,
                         uint32_t units=20,uint64_t estimate=1000,uint64_t energy=200,
                         uint64_t scratch=64) {
    plu_coord_job j{};
    j.struct_size=sizeof(j);
    j.id=id;j.kind=kind;j.importance=priority;j.units=units;
    j.estimated_wall_ns=estimate;j.estimated_energy_uj=energy;
    j.scratch_bytes=scratch;j.callback=execute;j.user=counter;
    return j;
}
static plu_coord_result output() {
    plu_coord_result r{};r.struct_size=sizeof(r);return r;
}
static void integrated_policy() {
    auto cfg=config();
    plu_coordinator* coordinator=nullptr;
    CHECK(plu_coord_create(&cfg,&coordinator)==PLF_OK && coordinator);
    Counter cpu{coordinator},gpu{coordinator},io{coordinator};
    plu_coord_job jobs[3]={
        job(11,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,&cpu),
        job(22,PLU_WORK_GPU,PLP_ACTIVE_WORK_OPTIONAL,&gpu),
        job(33,PLU_WORK_IO,PLP_ACTIVE_WORK_OPTIONAL,&io)
    };
    plu_coord_result out[3]={output(),output(),output()};
    auto sig=signal_at(100);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    for(const auto& r:out)
        CHECK(r.status==static_cast<uint32_t>(PLF_OK) &&
              r.authorized_units>0 && r.measurement_mask&PLU_COORD_METRIC_WALL);
    CHECK(cpu.callbacks==1 && gpu.callbacks==1 && io.callbacks==1);
    plu_coord_snapshot stats{};stats.struct_size=sizeof(stats);
    CHECK(plu_coord_snapshot_state(coordinator,&stats)==PLF_OK);
    CHECK(stats.ticks==1 && stats.succeeded_jobs==3);
    CHECK(stats.owner_live_memory_bytes==0 && stats.owner_peak_memory_bytes==64);
    CHECK(stats.estimated_energy_charged_uj==600);

    sig=signal_at(101,3);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    CHECK(out[1].disposition==PLU_DISPATCH_DEFER &&
          (out[1].reason_flags&PLU_COORD_REASON_THERMAL));
    CHECK(out[2].disposition==PLU_DISPATCH_DEFER);
    sig=signal_at(102,0,10000,200);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    /* A cooling observation must not bypass the prior thermal hysteresis. */
    CHECK(out[1].disposition==PLU_DISPATCH_DEFER &&
          (out[1].reason_flags&PLU_COORD_REASON_THERMAL));
    sig=signal_at(105,0,10000,200);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    CHECK(out[1].disposition==PLU_DISPATCH_REDUCE &&
          out[1].authorized_units==10 &&
          (out[1].reason_flags&PLU_COORD_REASON_BATTERY));
    sig=signal_at(106,0,500);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    CHECK(out[1].disposition==PLU_DISPATCH_DEFER &&
          (out[1].reason_flags&PLU_COORD_REASON_MEMORY_HEADROOM));
    CHECK(out[0].disposition==PLU_DISPATCH_DEFER &&
          (out[0].reason_flags&PLU_COORD_REASON_MEMORY_HEADROOM));
    sig=signal_at(107,0,10000,800,4500000);
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    CHECK(out[1].disposition==PLU_DISPATCH_REDUCE &&
          (out[1].reason_flags&PLU_COORD_REASON_BATTERY));
    sig=signal_at(108);
    sig.known_mask&=~PLU_COORD_AVAILABLE_MEMORY;
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_OK);
    CHECK(out[1].disposition==PLU_DISPATCH_DEFER &&
          (out[1].reason_flags&PLU_COORD_REASON_INSUFFICIENT_DATA));
    sig=signal_at(109);
    sig.battery_level_permille=1001;
    out[0].id=444;
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_INVALID_ARGUMENT);
    CHECK(out[0].id==444); // no output clobber on invalid input
    sig=signal_at(109);
    jobs[1].id=jobs[0].id;
    CHECK(plu_coord_tick(coordinator,&sig,jobs,3,out,3)==PLF_INVALID_ARGUMENT);
    jobs[1].id=22;
    CHECK(plu_coord_snapshot_state(coordinator,&stats)==PLF_OK &&
          stats.ticks==7);
    CHECK(plu_coord_destroy(&coordinator)==PLF_OK && !coordinator);
}
static void breaker_and_recovery() {
    auto cfg=config();
    cfg.maximum_jobs_per_tick=1;
    cfg.minimum_available_memory_bytes=0;
    cfg.estimated_energy_budget_uj=0;
    plu_coordinator* c=nullptr;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter counter{c};counter.fail=true;
    plu_coord_job w=job(77,PLU_WORK_CPU,PLP_ACTIVE_WORK_OPTIONAL,&counter);
    plu_coord_result r=output();
    auto sig=signal_at(200);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.status==static_cast<uint32_t>(PLF_INTERNAL_ERROR) &&
          r.consecutive_faults==1);
    sig=signal_at(201);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.consecutive_faults==2 && r.circuit_open_until_ns==251);
    sig=signal_at(202);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.disposition==PLU_DISPATCH_DEFER &&
          (r.reason_flags&PLU_COORD_REASON_BREAKER));
    CHECK(counter.callbacks==2);
    counter.fail=false;
    sig=signal_at(251);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.status==static_cast<uint32_t>(PLF_OK) &&
          r.consecutive_faults==0 && counter.callbacks==3);
    counter.raises=true;
    sig=signal_at(252);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.status==static_cast<uint32_t>(PLF_INTERNAL_ERROR));
    counter.raises=false;
    plu_coord_snapshot stats{};stats.struct_size=sizeof(stats);
    CHECK(plu_coord_snapshot_state(c,&stats)==PLF_OK);
    CHECK(stats.owner_live_memory_bytes==0 && stats.failed_jobs==3);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
}
static void budgets_and_fairness() {
    auto cfg=config();
    cfg.maximum_jobs_per_tick=1;
    cfg.minimum_available_memory_bytes=0;
    cfg.cpu_budget_ns=4000;
    cfg.estimated_energy_budget_uj=10000;
    plu_coordinator* c=nullptr;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter counter{c};
    auto w=job(1,PLU_WORK_CPU,PLP_ACTIVE_WORK_OPTIONAL,&counter,20,10000,0);
    plu_coord_result r=output();
    auto sig=signal_at(300);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.disposition==PLU_DISPATCH_DEFER &&
          (r.reason_flags&PLU_COORD_REASON_INSUFFICIENT_DATA));
    w.estimated_energy_uj=100;
    sig=signal_at(301);
    CHECK(plu_coord_tick(c,&sig,&w,1,&r,1)==PLF_OK);
    CHECK(r.disposition==PLU_DISPATCH_REDUCE &&
          r.authorized_units==8 &&
          (r.reason_flags&PLU_COORD_REASON_LANE));
    CHECK(plu_coord_destroy(&c)==PLF_OK);
    cfg.cpu_budget_ns=0;cfg.estimated_energy_budget_uj=0;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter critical{c},optional{c};
    plu_coord_job jobs[2]={
        job(4,PLU_WORK_CPU,PLP_ACTIVE_WORK_CRITICAL,&critical),
        job(5,PLU_WORK_CPU,PLP_ACTIVE_WORK_OPTIONAL,&optional)
    };
    plu_coord_result results[2]={output(),output()};
    for(uint64_t tick=400;tick<440;++tick) {
        sig=signal_at(tick);
        CHECK(plu_coord_tick(c,&sig,jobs,2,results,2)==PLF_OK);
    }
    CHECK(optional.callbacks>0 && critical.callbacks>0);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
    /* A GPU job deferred by a shared lane budget must age until it wins
     * first dispatch; visiting a blocked job cannot reset its fairness age. */
    cfg.maximum_jobs_per_tick=2;
    cfg.gpu_budget_ns=10000000ULL;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter fast{c},waiting{c};
    plu_coord_job gpu[2]={
        job(41,PLU_WORK_GPU,PLP_ACTIVE_WORK_OPTIONAL,
            &fast,1,1000000,0,0),
        job(42,PLU_WORK_GPU,PLP_ACTIVE_WORK_OPTIONAL,
            &waiting,1,10000000,0,0)
    };
    plu_coord_result queue[2]={output(),output()};
    for(uint64_t tick=800;tick<810;++tick) {
        sig=signal_at(tick);
        CHECK(plu_coord_tick(c,&sig,gpu,2,queue,2)==PLF_OK);
    }
    CHECK(fast.callbacks>0 && waiting.callbacks>0);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
}
static void bounded_soak() {
    auto cfg=config();
    cfg.maximum_jobs_per_tick=2;
    cfg.minimum_available_memory_bytes=0;
    cfg.estimated_energy_budget_uj=0;
    cfg.cpu_budget_ns=0;cfg.gpu_budget_ns=0;
    plu_coordinator* c=nullptr;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter a{c},b{c};
    plu_coord_job jobs[2]={
        job(1,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,&a,10,1000,0,1),
        job(2,PLU_WORK_GPU,PLP_ACTIVE_WORK_OPTIONAL,&b,10,1000,0,256)
    };
    plu_coord_result out[2]={output(),output()};
    for(uint64_t tick=1000;tick<21000;++tick) {
        auto sig=signal_at(tick);
        if(tick%97==0)sig.os.thermal_status=3;
        if(tick%211==0)a.fail=true;else a.fail=false;
        CHECK(plu_coord_tick(c,&sig,jobs,2,out,2)==PLF_OK);
    }
    plu_coord_snapshot snap{};snap.struct_size=sizeof(snap);
    CHECK(plu_coord_snapshot_state(c,&snap)==PLF_OK);
    CHECK(snap.ticks==20000 && snap.owner_live_memory_bytes==0);
    CHECK(snap.owner_peak_memory_bytes==256 &&
          snap.succeeded_jobs>20000 && snap.failed_jobs>0);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
}
static void bounded_identity_reuse() {
    auto cfg=config();
    cfg.maximum_jobs_per_tick=1;
    cfg.minimum_available_memory_bytes=0;
    cfg.estimated_energy_budget_uj=0;
    cfg.cpu_budget_ns=0;
    plu_coordinator* c=nullptr;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter counter{c};
    plu_coord_result result=output();
    for(uint32_t id=1;id<=PLU_COORD_MAX_JOBS;++id) {
        auto work=job(id,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,
                      &counter,1,1000,0,0);
        auto signal=signal_at(30000+id);
        CHECK(plu_coord_tick(c,&signal,&work,1,&result,1)==PLF_OK);
        CHECK(result.status==static_cast<uint32_t>(PLF_OK) &&
              result.authorized_units==1);
    }
    plu_coord_snapshot snap{};snap.struct_size=sizeof(snap);
    CHECK(plu_coord_snapshot_state(c,&snap)==PLF_OK);
    CHECK(snap.tracked_job_ids==PLU_COORD_MAX_JOBS);
    // More than 32 lifetime identities must not wedge the launcher.
    for(uint32_t id=PLU_COORD_MAX_JOBS+1;id<=PLU_COORD_MAX_JOBS+128;++id) {
        auto work=job(id,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,
                      &counter,1,1000,0,0);
        auto signal=signal_at(30000+id);
        CHECK(plu_coord_tick(c,&signal,&work,1,&result,1)==PLF_OK);
        CHECK(result.id==id && result.status==static_cast<uint32_t>(PLF_OK));
    }
    CHECK(plu_coord_snapshot_state(c,&snap)==PLF_OK);
    CHECK(snap.tracked_job_ids==PLU_COORD_MAX_JOBS &&
          snap.ticks==PLU_COORD_MAX_JOBS+128);
    // Returning module identity can be admitted after idle eviction.
    auto old=job(1,PLU_WORK_GPU,PLP_ACTIVE_WORK_OPTIONAL,&counter,1,1000,0,0);
    auto signal=signal_at(31000);
    CHECK(plu_coord_tick(c,&signal,&old,1,&result,1)==PLF_OK);
    CHECK(result.id==1 && result.authorized_units==1);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
}
static void headroom_energy_and_live_breakers() {
    auto cfg=config();
    cfg.maximum_jobs_per_tick=1;
    cfg.estimated_energy_budget_uj=10;
    cfg.cpu_budget_ns=0;
    plu_coordinator* c=nullptr;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter counter{c};
    auto work=job(901,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,
                  &counter,20,1000,0,64);
    auto result=output();
    auto sig=signal_at(60000);
    CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OK);
    CHECK(result.disposition==PLU_DISPATCH_DEFER &&
          (result.reason_flags&PLU_COORD_REASON_INSUFFICIENT_DATA));
    work.estimated_energy_uj=20;
    sig=signal_at(60001,0,1030);
    CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OK);
    CHECK(result.disposition==PLU_DISPATCH_DEFER &&
          (result.reason_flags&PLU_COORD_REASON_MEMORY_HEADROOM));
    sig=signal_at(60002,0,1100);
    CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OK);
    CHECK(result.disposition==PLU_DISPATCH_REDUCE &&
          result.authorized_units<=10 &&
          result.estimated_energy_charged_uj<=10);
    plu_coord_snapshot stats{};stats.struct_size=sizeof(stats);
    CHECK(plu_coord_snapshot_state(c,&stats)==PLF_OK &&
          stats.owner_live_memory_bytes==0);
    CHECK(plu_coord_destroy(&c)==PLF_OK);
    cfg.breaker_failure_threshold=1;
    cfg.breaker_cooldown_ns=2000;
    cfg.estimated_energy_budget_uj=0;
    cfg.minimum_available_memory_bytes=0;
    CHECK(plu_coord_create(&cfg,&c)==PLF_OK);
    Counter faults{c};faults.fail=true;
    for(uint32_t id=1;id<=PLU_COORD_MAX_JOBS;++id) {
        work=job(id,PLU_WORK_CPU,PLP_ACTIVE_WORK_INTERACTIVE,
                 &faults,1,1000,0,0);
        sig=signal_at(61000+id);
        CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OK);
        CHECK(result.circuit_open_until_ns>sig.now_ns);
    }
    work.id=9001;
    sig=signal_at(61100);
    CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OUT_OF_MEMORY);
    CHECK(plu_coord_snapshot_state(c,&stats)==PLF_OK &&
          stats.ticks==PLU_COORD_MAX_JOBS);
    faults.fail=false;
    sig=signal_at(64000);
    CHECK(plu_coord_tick(c,&sig,&work,1,&result,1)==PLF_OK &&
          result.status==static_cast<uint32_t>(PLF_OK));
    CHECK(plu_coord_destroy(&c)==PLF_OK);
}
int main() {
    headroom_energy_and_live_breakers();
    bounded_identity_reuse();
    integrated_policy();
    breaker_and_recovery();
    budgets_and_fairness();
    bounded_soak();
    std::puts("Unified CPU/GPU/IO + thermal/energy/memory + breaker + fairness 20k-tick PASS");
}
