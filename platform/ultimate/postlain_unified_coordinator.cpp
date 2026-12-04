#include "platform/ultimate/postlain_unified_coordinator.h"
#include <algorithm>
#include <atomic>
#include <array>
#include <cstddef>
#include <cstdint>
#include <new>

struct CoordSlot {
    uint32_t id=0;
    uint32_t failures=0;
    uint64_t open_until=0;
    uint64_t last_selected_tick=0;
    uint64_t last_wall_ns=0;
};
struct plu_coordinator {
    plu_coord_config config{};
    plu_session* core=nullptr;
    std::array<CoordSlot,PLU_COORD_MAX_JOBS> slots{};
    plu_coord_snapshot stats{};
    std::atomic_flag lock=ATOMIC_FLAG_INIT;
};
namespace {
struct Guard {
    plu_coordinator* owner;
    bool acquired;
    explicit Guard(plu_coordinator* s):owner(s),
        acquired(s && !s->lock.test_and_set(std::memory_order_acquire)) {}
    ~Guard(){if(acquired)owner->lock.clear(std::memory_order_release);}
};
uint64_t sat_add(uint64_t a,uint64_t b) {
    return b>UINT64_MAX-a?UINT64_MAX:a+b;
}
uint64_t scaled(uint64_t value,uint32_t permille) {
    return (value/1000U)*permille+(value%1000U)*permille/1000U;
}
uint64_t lane_budget(const plu_coord_config& cfg,uint32_t kind) {
    if(kind==PLU_WORK_CPU || kind==PLU_WORK_MAINTENANCE)return cfg.cpu_budget_ns;
    if(kind==PLU_WORK_GPU)return cfg.gpu_budget_ns;
    return cfg.io_budget_ns;
}
uint32_t lane_index(uint32_t kind) {
    return kind==PLU_WORK_GPU?1U:kind==PLU_WORK_IO?2U:0U;
}
uint32_t importance_score(uint32_t importance) {
    if(importance==PLP_ACTIVE_WORK_CRITICAL)return 30;
    if(importance==PLP_ACTIVE_WORK_INTERACTIVE)return 20;
    return 10;
}
CoordSlot* slot_for(plu_coordinator* c,uint32_t id) {
    for(auto& slot:c->slots)if(slot.id==id)return &slot;
    return nullptr;
}
uint32_t core_reasons(uint32_t reasons) {
    uint32_t r=0;
    if(reasons&(PLU_REASON_THERMAL|PLU_REASON_COOLDOWN))r|=PLU_COORD_REASON_THERMAL;
    if(reasons&PLU_REASON_MEMORY)r|=PLU_COORD_REASON_MEMORY_HEADROOM;
    if(reasons&PLU_REASON_POWER)r|=PLU_COORD_REASON_BATTERY;
    if(reasons&PLU_REASON_BUDGET)r|=PLU_COORD_REASON_LIMIT;
    if(reasons&(PLU_REASON_UNOBSERVED|PLU_REASON_SHUTDOWN|
                PLU_REASON_BACKGROUND|PLU_REASON_DEADLINE))r|=PLU_COORD_REASON_LIMIT;
    return r;
}
uint64_t prediction(const CoordSlot& slot,uint64_t submitted_hint) {
    if(!slot.last_wall_ns)return submitted_hint;
    return sat_add(scaled(slot.last_wall_ns,750),
                   scaled(submitted_hint,250));
}
uint32_t allowed_units(uint64_t remaining,uint64_t predicted,uint32_t units) {
    if(remaining>=predicted)return units;
    if(!remaining)return 0;
    const uint64_t per_unit=predicted/units+(predicted%units!=0?1U:0U);
    return static_cast<uint32_t>(std::min<uint64_t>(units,
             remaining/std::max<uint64_t>(1U,per_unit)));
}
bool is_valid(const plu_coord_config* c) {
    return c && c->struct_size==sizeof(*c) && !c->reserved && !c->reserved2 &&
           c->core.struct_size==sizeof(plu_config) && !c->core.reserved &&
           !c->core.reserved2 && c->core.observation_max_age_ns &&
           c->breaker_failure_threshold && c->breaker_cooldown_ns &&
           c->maximum_jobs_per_tick>0 &&
           c->maximum_jobs_per_tick<=PLU_COORD_MAX_JOBS &&
           c->battery_conserve_below_permille<=1000;
}
bool is_valid(const plu_coord_signal* s) {
    if(!s || s->struct_size!=sizeof(*s) || s->reserved ||
       (s->known_mask&~(PLU_COORD_BATTERY_LEVEL|
                         PLU_COORD_BATTERY_TERMINAL_POWER|
                         PLU_COORD_AVAILABLE_MEMORY)) ||
       s->os.struct_size!=sizeof(plu_environment) ||
       s->os.reserved || !s->now_ns || s->now_ns!=s->os.monotonic_ns ||
       (s->known_mask&PLU_COORD_BATTERY_LEVEL && s->battery_level_permille>1000))
        return false;
    return true;
}
bool is_valid(const plu_coord_job& j) {
    return j.struct_size==sizeof(j) && j.id && j.callback &&
           j.kind>=PLU_WORK_CPU && j.kind<=PLU_WORK_MAINTENANCE &&
           j.importance>=PLP_ACTIVE_WORK_CRITICAL &&
           j.importance<=PLP_ACTIVE_WORK_OPTIONAL && j.units &&
           j.estimated_wall_ns && !j.reserved;
}
void bump_fault(plu_coordinator* c,CoordSlot& slot,uint64_t now) {
    if(slot.failures<UINT32_MAX)++slot.failures;
    if(slot.failures>=c->config.breaker_failure_threshold) {
        slot.open_until=sat_add(now,c->config.breaker_cooldown_ns);
    }
}
void sync_snapshot(plu_coordinator* c) {
    plu_snapshot native{};
    native.struct_size=sizeof(native);
    if(plu_snapshot_state(c->core,&native)==PLF_OK) {
        c->stats.owner_live_memory_bytes=native.live_memory_bytes;
        c->stats.owner_peak_memory_bytes=native.peak_memory_bytes;
    }
    uint32_t total=0,open=0;
    for(const auto& slot:c->slots) {
        if(slot.id)++total;
        if(slot.id && slot.open_until>c->stats.last_tick_ns)++open;
    }
    c->stats.tracked_job_ids=total;
    c->stats.active_fault_circuits=open;
}
}
extern "C" plf_status plu_coord_create(const plu_coord_config* config,
                                       plu_coordinator** out) {
    if(!is_valid(config) || !out || *out)return PLF_INVALID_ARGUMENT;
    auto* c=new(std::nothrow)plu_coordinator();
    if(!c)return PLF_OUT_OF_MEMORY;
    c->config=*config;
    c->stats.struct_size=sizeof(c->stats);
    const auto status=plu_create(&c->config.core,&c->core);
    if(status!=PLF_OK){delete c;return status;}
    *out=c;
    return PLF_OK;
}
extern "C" plf_status plu_coord_destroy(plu_coordinator** owner) {
    if(!owner || !*owner)return PLF_INVALID_ARGUMENT;
    auto* c=*owner;
    Guard guard(c);
    if(!guard.acquired)return PLF_INVALID_STATE;
    const auto status=plu_destroy(&c->core);
    if(status!=PLF_OK)return status;
    guard.acquired=false;
    c->lock.clear(std::memory_order_release);
    delete c;
    *owner=nullptr;
    return PLF_OK;
}
extern "C" plf_status plu_coord_tick(plu_coordinator* c,
                            const plu_coord_signal* signal,
                            const plu_coord_job* jobs,uint32_t count,
                            plu_coord_result* results,uint32_t result_capacity) {
    if(!c || !is_valid(signal) || count>PLU_COORD_MAX_JOBS ||
       result_capacity<count || (count && (!jobs || !results)))
        return PLF_INVALID_ARGUMENT;
    Guard guard(c);
    if(!guard.acquired)return PLF_INVALID_STATE;
    if(signal->now_ns<=c->stats.last_tick_ns)return PLF_INVALID_STATE;
    for(uint32_t i=0;i<count;++i) {
        if(!is_valid(jobs[i]) || results[i].struct_size!=sizeof(plu_coord_result))
            return PLF_INVALID_ARGUMENT;
        for(uint32_t j=0;j<i;++j)
            if(jobs[i].id==jobs[j].id)return PLF_INVALID_ARGUMENT;
    }
    /* Reserve every identity before changing observations or output. A stable
     * task ID is part of the logical fault-isolation contract. */
    uint32_t free_slots=0,needed=0;
    for(const auto& slot:c->slots)if(!slot.id)++free_slots;
    for(uint32_t i=0;i<count;++i)if(!slot_for(c,jobs[i].id))++needed;
    /* Evict only absent identities whose fault cooldown has expired.
     * Saturated live circuits fail closed instead of resetting fault state. */
    while(needed>free_slots) {
        CoordSlot* victim=nullptr;
        for(auto& slot:c->slots) {
            if(!slot.id)continue;
            bool submitted=false;
            for(uint32_t i=0;i<count;++i)
                if(jobs[i].id==slot.id){submitted=true;break;}
            if(submitted || slot.open_until>signal->now_ns)continue;
            if(!victim || slot.last_selected_tick<victim->last_selected_tick)
                victim=&slot;
        }
        if(!victim)return PLF_OUT_OF_MEMORY;
        *victim=CoordSlot{};
        ++free_slots;
    }
    for(uint32_t i=0;i<count;++i)if(!slot_for(c,jobs[i].id)) {
        for(auto& slot:c->slots)if(!slot.id){slot.id=jobs[i].id;break;}
    }
    const auto observed=plu_observe(c->core,&signal->os);
    if(observed!=PLF_OK)return observed;
    const auto reset=plu_epoch_reset(c->core,signal->now_ns);
    if(reset!=PLF_OK)return reset;
    c->stats.ticks=sat_add(c->stats.ticks,1);
    c->stats.last_tick_ns=signal->now_ns;

    std::array<bool,PLU_COORD_MAX_JOBS> visited{};
    for(uint32_t i=0;i<count;++i) {
        auto& out=results[i];
        out={};out.struct_size=sizeof(out);out.id=jobs[i].id;
        out.disposition=PLU_DISPATCH_DEFER;
        out.status=static_cast<uint32_t>(PLF_OK);
    }
    uint64_t lane_used[3]{};
    uint64_t energy_used=0;
    const bool memory_known=(signal->known_mask&PLU_COORD_AVAILABLE_MEMORY)!=0;
    const bool memory_tight=c->config.minimum_available_memory_bytes &&
        memory_known && signal->available_memory_bytes<
                        c->config.minimum_available_memory_bytes;
    const bool energy_high=c->config.battery_power_advisory_uw &&
        (signal->known_mask&PLU_COORD_BATTERY_TERMINAL_POWER) &&
        signal->battery_terminal_power_uw>c->config.battery_power_advisory_uw;
    const bool battery_low=c->config.battery_conserve_below_permille &&
        (signal->known_mask&PLU_COORD_BATTERY_LEVEL) &&
        signal->battery_level_permille<c->config.battery_conserve_below_permille;
    const bool memory_unknown=c->config.minimum_available_memory_bytes &&
                              !memory_known;
    uint32_t selected=0;
    while(selected<c->config.maximum_jobs_per_tick && selected<count) {
        uint32_t best=UINT32_MAX;
        uint64_t top_score=0;
        for(uint32_t i=0;i<count;++i)if(!visited[i]) {
            auto* slot=slot_for(c,jobs[i].id);
            if(!slot || slot->open_until>signal->now_ns)continue;
            const uint64_t waiting=slot->last_selected_tick?
                c->stats.ticks-slot->last_selected_tick:c->stats.ticks;
            const uint64_t age=std::min<uint64_t>(100,waiting);
            const uint64_t score=importance_score(jobs[i].importance)+age*2;
            if(best==UINT32_MAX || score>top_score){
                best=i;top_score=score;
            }
        }
        if(best==UINT32_MAX)break;
        visited[best]=true;
        ++selected;
        const auto& job=jobs[best];
        auto& out=results[best];
        auto* slot=slot_for(c,job.id);
        uint32_t scale=1000;
        /* Scratch is fixed-size even when units are reduced. */
        const bool scratch_exceeds_headroom=memory_known &&
            c->config.minimum_available_memory_bytes &&
            (signal->available_memory_bytes<=c->config.minimum_available_memory_bytes ||
             job.scratch_bytes>signal->available_memory_bytes-
                               c->config.minimum_available_memory_bytes);
        if(scratch_exceeds_headroom && job.scratch_bytes &&
           job.importance!=PLP_ACTIVE_WORK_CRITICAL) {
            out.reason_flags|=PLU_COORD_REASON_MEMORY_HEADROOM;
            continue;
        }
        if(signal->os.thermal_status>=2 && job.importance!=PLP_ACTIVE_WORK_CRITICAL) {
            scale=std::min<uint32_t>(scale,700);out.reason_flags|=PLU_COORD_REASON_THERMAL;
        }
        if((memory_tight || memory_unknown) &&
           job.importance==PLP_ACTIVE_WORK_OPTIONAL) {
            scale=0;out.reason_flags|=memory_tight?
                PLU_COORD_REASON_MEMORY_HEADROOM:
                PLU_COORD_REASON_INSUFFICIENT_DATA;
        } else if((memory_tight || memory_unknown) &&
                  job.importance!=PLP_ACTIVE_WORK_CRITICAL) {
            scale=std::min<uint32_t>(scale,500);
            out.reason_flags|=memory_tight?PLU_COORD_REASON_MEMORY_HEADROOM:
                                           PLU_COORD_REASON_INSUFFICIENT_DATA;
        }
        if((energy_high || battery_low) &&
           job.importance!=PLP_ACTIVE_WORK_CRITICAL) {
            scale=std::min<uint32_t>(scale,500);
            out.reason_flags|=PLU_COORD_REASON_BATTERY;
        }
        uint32_t units=static_cast<uint32_t>(
            static_cast<uint64_t>(job.units)*scale/1000U);
        if(scale && !units && job.importance==PLP_ACTIVE_WORK_CRITICAL)units=1;
        const auto lane=lane_index(job.kind);
        const uint64_t budget=lane_budget(c->config,job.kind);
        const uint64_t predicted=prediction(*slot,job.estimated_wall_ns);
        if(budget && units) {
            const uint64_t remaining=lane_used[lane]>=budget?
                    0:budget-lane_used[lane];
            const uint32_t cap=allowed_units(remaining,predicted,job.units);
            if(cap<units){units=cap;out.reason_flags|=PLU_COORD_REASON_LANE;}
        }
        if(c->config.estimated_energy_budget_uj && units) {
            if(!job.estimated_energy_uj &&
               job.importance!=PLP_ACTIVE_WORK_CRITICAL) {
                units=0;out.reason_flags|=PLU_COORD_REASON_INSUFFICIENT_DATA;
            } else if(job.estimated_energy_uj) {
                const uint64_t remaining=
                    energy_used>=c->config.estimated_energy_budget_uj?0:
                    c->config.estimated_energy_budget_uj-energy_used;
                const uint32_t cap=allowed_units(remaining,
                                                  job.estimated_energy_uj,job.units);
                if(cap<units){units=cap;out.reason_flags|=PLU_COORD_REASON_ENERGY;}
            }
        }
        if(!units)continue;
        plu_work work{};
        work.struct_size=sizeof(work);
        work.kind=job.kind;work.importance=job.importance;
        work.units=units;work.now_ns=signal->now_ns;
        work.owned_memory_bytes=job.scratch_bytes;
        plu_decision admission{};admission.struct_size=sizeof(admission);
        const plf_status executed=plu_execute_buffered(c->core,&work,
                                         job.callback,job.user,&admission);
        out.status=static_cast<uint32_t>(executed);
        out.disposition=admission.disposition?admission.disposition:
                        static_cast<uint32_t>(PLU_DISPATCH_DEFER);
        if(out.disposition==PLU_DISPATCH_RUN &&
           admission.admitted_units<job.units)
            out.disposition=PLU_DISPATCH_REDUCE;
        out.authorized_units=admission.admitted_units;
        out.reason_flags|=core_reasons(admission.reason_flags);
        if(executed!=PLF_OK) {
            c->stats.failed_jobs=sat_add(c->stats.failed_jobs,1);
            c->stats.failed_units=sat_add(c->stats.failed_units,admission.admitted_units);
            bump_fault(c,*slot,signal->now_ns);
        } else if(admission.disposition!=PLU_DISPATCH_DEFER) {
            slot->failures=0;slot->open_until=0;
            c->stats.succeeded_jobs=sat_add(c->stats.succeeded_jobs,1);
            c->stats.completed_units=sat_add(c->stats.completed_units,
                                              admission.admitted_units);
        }
        out.consecutive_faults=slot->failures;
        out.circuit_open_until_ns=slot->open_until;
        if(admission.disposition!=PLU_DISPATCH_DEFER) {
            /* Waiting age resets only when work was actually invoked. */
            slot->last_selected_tick=c->stats.ticks;
            c->stats.selected_jobs=sat_add(c->stats.selected_jobs,1);
            plu_execution_metrics m{};m.struct_size=sizeof(m);
            if(plu_last_execution(c->core,&m)==PLF_OK) {
                if(m.valid_mask&PLU_METRIC_WALL) {
                    out.measurement_mask|=PLU_COORD_METRIC_WALL;
                    out.callback_wall_ns=m.callback_wall_ns;
                    slot->last_wall_ns=m.callback_wall_ns;
                    c->stats.observed_callback_wall_ns=sat_add(
                        c->stats.observed_callback_wall_ns,m.callback_wall_ns);
                }
                if(m.valid_mask&PLU_METRIC_THREAD_CPU) {
                    out.measurement_mask|=PLU_COORD_METRIC_THREAD_CPU;
                    out.callback_thread_cpu_ns=m.callback_thread_cpu_ns;
                    c->stats.observed_callback_thread_cpu_ns=sat_add(
                        c->stats.observed_callback_thread_cpu_ns,
                        m.callback_thread_cpu_ns);
                }
            }
            const uint64_t actual=out.measurement_mask&PLU_COORD_METRIC_WALL?
                out.callback_wall_ns:0;
            const uint64_t proportional=job.units?
                (predicted/job.units)*admission.admitted_units+
                (predicted%job.units)*admission.admitted_units/job.units:predicted;
            lane_used[lane]=sat_add(lane_used[lane],std::max(actual,proportional));
            if(job.estimated_energy_uj) {
                /* Preserve nonzero fractional modeled energy when splitting work. */
                const uint64_t whole=job.estimated_energy_uj/job.units;
                const uint64_t fraction=(job.estimated_energy_uj%job.units)*
                    admission.admitted_units;
                const uint64_t used=sat_add(whole*admission.admitted_units,
                    fraction/job.units+(fraction%job.units!=0));
                energy_used=sat_add(energy_used,used);
                out.estimated_energy_charged_uj=used;
                c->stats.estimated_energy_charged_uj=sat_add(
                    c->stats.estimated_energy_charged_uj,used);
            }
        }
    }
    for(uint32_t i=0;i<count;++i) {
        auto& out=results[i];
        auto* slot=slot_for(c,jobs[i].id);
        if(slot) {
            out.consecutive_faults=slot->failures;
            out.circuit_open_until_ns=slot->open_until;
        }
        if(!visited[i]) {
            out.reason_flags|=(slot && slot->open_until>signal->now_ns)?
                PLU_COORD_REASON_BREAKER:PLU_COORD_REASON_LIMIT;
        }
        if(out.disposition==PLU_DISPATCH_DEFER)
            c->stats.deferred_jobs=sat_add(c->stats.deferred_jobs,1);
    }
    sync_snapshot(c);
    return PLF_OK;
}
extern "C" plf_status plu_coord_snapshot_state(plu_coordinator* c,
                                                plu_coord_snapshot* out) {
    if(!c || !out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    Guard guard(c);
    if(!guard.acquired)return PLF_INVALID_STATE;
    sync_snapshot(c);
    *out=c->stats;
    return PLF_OK;
}
