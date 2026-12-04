#include "controllers/master/postlain_controller.h"
#include "controllers/lifecycle/postlain_recovery.h"
#include "controllers/capability/postlain_capability.h"
#include "controllers/policy/postlain_policy.h"
#include "controllers/resource/postlain_resource.h"
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "FAIL %s:%d: %s\n", __FILE__, __LINE__, #x); abort(); } } while (0)
#include <stdio.h>
#include <string.h>
static plf_string_view sv(const char* s) { plf_string_view v = {s, strlen(s)}; return v; }
typedef struct fixture { int starts, stops; } fixture;
static plf_status start(void* user, plf_context* c) { CHECK(c); ++((fixture*)user)->starts; return PLF_OK; }
static plf_status stop(void* user, plf_context* c) { CHECK(c); ++((fixture*)user)->stops; return PLF_OK; }
static plm_module_descriptor module(const char* id, fixture* f, const plm_dependency* dep) {
    plm_module_descriptor m = {0};
    m.struct_size = sizeof(m); m.contract_major = 1; m.module_version.major = 1;
    m.module_id = sv(id); m.dependencies = dep; m.dependency_count = dep ? 1 : 0;
    m.start = start; m.stop = stop; m.user = f;
    return m;
}
int main(void) {
    const plc_api_v1* api = plc_get_api(1, 1);
    CHECK(api && api->minor >= 1 && api->struct_size == sizeof(*api));
    CHECK(plc_get_api(1, 2) && plc_get_api(1, 3) && plc_get_api(1, 4) && plc_get_api(1, 5) && plc_get_api(1, 6) && !plc_get_api(1, 7));
    plc_feedback_request feedback = {sizeof(feedback), 200, 1000, 500};
    plc_feedback_decision observation = {0}; observation.struct_size = sizeof(observation);
    CHECK(plc_policy_feedback(&feedback, &observation) == PLF_OK);
    CHECK(observation.smoothed == 600 && observation.predicted == 1000 && observation.trend == 400);
    plc_adaptive_request ar = {0}; ar.struct_size = sizeof(ar);
    ar.safety_allowed = 1; ar.current_enabled = 1;
    ar.pressure_per_mille = 900; ar.enable_below = 300; ar.disable_above = 700;
    ar.now_tick = 20; ar.last_transition_tick = 10; ar.cooldown_ticks = 5;
    plc_adaptive_decision ad = {0}; ad.struct_size = sizeof(ad);
    CHECK(plc_policy_adapt(&ar, &ad) == PLF_OK && ad.enabled == 0 &&
           ad.changed == 1 && ad.source == PLC_POLICY_ADAPTIVE);
    ar.now_tick = 12;
    CHECK(plc_policy_adapt(&ar, &ad) == PLF_OK && ad.enabled == 1 &&
           ad.reason == PLC_ADAPTIVE_COOLDOWN);
    ar.has_user_choice = 1; ar.user_enabled = 0;
    CHECK(plc_policy_adapt(&ar, &ad) == PLF_OK && ad.enabled == 0 &&
           ad.source == PLC_POLICY_USER);
    plc_capability_snapshot cs = {0};
    cs.struct_size = sizeof(cs); cs.generation = 7; cs.known = 0x7;
    cs.hardware = 0x7; cs.os_supported = 0x7; cs.permitted = 0x3;
    cs.runtime_available = 0x7;
    plc_capability_assessment assessment = {0}; assessment.struct_size = sizeof(assessment);
    CHECK(plc_capability_assess(&cs, 0xC, &assessment) == PLF_OK);
    CHECK(assessment.supported == 0 && assessment.missing == 0x4 &&
           assessment.unknown == 0x8 && assessment.generation == 7);
    plc_resource_budget_request rq = {0};
    rq.struct_size = sizeof(rq);
    rq.foreground = 1; rq.latency_sensitive = 1;
    rq.queue_pressure = 800; rq.cpu_pressure = 500; rq.memory_pressure = 500;
    rq.max_workers = 16; rq.max_pending = 128;
    rq.policy.struct_size = sizeof(rq.policy);
    rq.policy.safety_allowed = 1; rq.policy.default_enabled = 1;
    plc_resource_budget_decision budget = {0}; budget.struct_size = sizeof(budget);
    CHECK(plc_resource_budget_evaluate(&rq, &budget) == PLF_OK &&
           budget.eligible && budget.worker_limit == 16 && budget.priority == 3);
    rq.thermal_pressure = 900;
    CHECK(plc_resource_budget_evaluate(&rq, &budget) == PLF_OK &&
           budget.worker_limit == 1 && (budget.reason_flags & PLC_RESOURCE_REASON_THERMAL));
    plc_resource_extended_request ex = {0};
    ex.struct_size = sizeof(ex); ex.base = rq;
    ex.base.thermal_pressure=0;
    ex.gpu_pressure=900; ex.io_pressure=900;
    ex.energy_pressure=800; ex.latency_pressure=900;
    CHECK(plc_resource_budget_evaluate_extended(&ex,&budget)==PLF_OK);
    CHECK(budget.eligible && budget.worker_limit==1 && budget.max_pending<=4);
    CHECK((budget.reason_flags & PLC_RESOURCE_REASON_GPU) &&
          (budget.reason_flags & PLC_RESOURCE_REASON_IO) &&
          (budget.reason_flags & PLC_RESOURCE_REASON_ENERGY) &&
          (budget.reason_flags & PLC_RESOURCE_REASON_LATENCY));
    ex.energy_pressure=0; ex.gpu_pressure=0; ex.io_pressure=0;
    CHECK(plc_resource_budget_evaluate_extended(&ex,&budget)==PLF_OK &&
          budget.priority==3 && budget.worker_limit==16);
    ex.latency_pressure=1001;
    CHECK(plc_resource_budget_evaluate_extended(&ex,&budget)==PLF_INVALID_ARGUMENT);
    ex.latency_pressure=0;
    ex.base.policy.safety_allowed=0;
    CHECK(plc_resource_budget_evaluate_extended(&ex,&budget)==PLF_OK && !budget.eligible);
    rq.thermal_pressure = 0; rq.policy.safety_allowed = 0;
    CHECK(plc_resource_budget_evaluate(&rq, &budget) == PLF_OK && !budget.eligible);
    rq.policy.safety_allowed = 1;
    CHECK(plc_resource_budget_evaluate(&rq, &budget) == PLF_OK && budget.eligible);
    plc_recovery_request recovery = {0}; recovery.struct_size = sizeof(recovery);
    recovery.max_attempts = 3; recovery.attempt = 1; recovery.safety_allowed = 1;
    recovery.dependencies_ready = 1; recovery.base_backoff_ticks = 10;
    recovery.max_backoff_ticks = 100; recovery.last_failure_tick = 15; recovery.now_tick = 20;
    plc_recovery_decision recovered = {0}; recovered.struct_size = sizeof(recovered);
    CHECK(plc_lifecycle_recovery(&recovery, &recovered) == PLF_OK &&
           recovered.action == PLC_RECOVERY_DEFER && recovered.wait_ticks == 5);
    recovery.now_tick = 25;
    CHECK(plc_lifecycle_recovery(&recovery, &recovered) == PLF_OK &&
           recovered.action == PLC_RECOVERY_RETRY);
    recovery.attempt = 3;
    CHECK(plc_lifecycle_recovery(&recovery, &recovered) == PLF_OK &&
           recovered.action == PLC_RECOVERY_STOP &&
           recovered.reason == PLC_RECOVERY_REASON_CIRCUIT_OPEN);
    plc_controller* c = NULL;
    CHECK(api->create(0, &c) == PLF_OK && c);
    fixture foundation = {0}, app = {0};
    plm_dependency dep = {0}; dep.module_id = sv("base"); dep.minimum.major = 1;
    plm_module_descriptor a = module("app", &app, &dep);
    plm_module_descriptor b = module("base", &foundation, NULL);
    CHECK(api->register_module(c, &a) == PLF_OK);
    CHECK(api->register_module(c, &b) == PLF_OK);
    plc_controller_snapshot snapshot = {0}; snapshot.struct_size = sizeof(snapshot);
    CHECK(api->snapshot(c, &snapshot) == PLF_OK && snapshot.registered_modules == 2 &&
           snapshot.active_modules == 0 && snapshot.live_foundation_workers == 0);
    CHECK(api->activate_one(c, sv("app")) == PLF_OK);
    CHECK(foundation.starts == 1 && app.starts == 1);
    CHECK(api->snapshot(c, &snapshot) == PLF_OK && snapshot.active_modules == 2);
    CHECK(api->set_capabilities(c, 3) == PLF_OK);
    CHECK(api->stop_one(c, sv("base")) == PLF_OK);
    CHECK(foundation.stops == 1 && app.stops == 1);
    CHECK(api->set_capabilities(c, 3) == PLF_OK);
    CHECK(api->snapshot(c, &snapshot) == PLF_OK && snapshot.capabilities == 3);
    CHECK(api->apply_budget(c, &budget) == PLF_OK);
    plc_controller_observation observation_in = {0};
    observation_in.struct_size = sizeof(observation_in);
    observation_in.generation = 1;
    observation_in.now_tick = 100;
    observation_in.cpu_pressure = 100;
    observation_in.max_workers = 16;
    observation_in.max_pending = 128;
    observation_in.feedback_alpha = 500;
    observation_in.enable_below = 300;
    observation_in.disable_above = 900;
    observation_in.policy.struct_size = sizeof(observation_in.policy);
    observation_in.policy.safety_allowed = 1;
    observation_in.policy.default_enabled = 1;
    plc_controller_adaptation adaptation = {0};
    adaptation.struct_size = sizeof(adaptation);
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_OK &&
           adaptation.budget.eligible && adaptation.applied);
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_OK &&
           adaptation.applied == 0);
    /* Same generation must not mask changed environmental or policy signals. */
    observation_in.cpu_pressure = 200;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_INVALID_STATE);
    observation_in.cpu_pressure = 100;
    observation_in.policy.default_enabled = 0;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_INVALID_STATE);
    observation_in.policy.default_enabled = 1;
    observation_in.now_tick = 101;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_INVALID_STATE);
    observation_in.now_tick = 100;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_OK && !adaptation.applied);
    observation_in.generation = 2;
    observation_in.now_tick = 200;
    observation_in.cpu_pressure = 1000;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_OK &&
           !adaptation.budget.eligible && adaptation.applied); /* fallback shrinks stale budget */
    observation_in.generation = 3;
    observation_in.now_tick = 300;
    observation_in.cpu_pressure = 0;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_OK &&
           adaptation.budget.eligible);
    observation_in.generation = 1;
    CHECK(api->reconcile(c, &observation_in, &adaptation) == PLF_INVALID_STATE);
    CHECK(api->activate_all(c) == PLF_OK);
    CHECK(api->stop_all_for(c, 5000) == PLF_OK);
    CHECK(api->destroy_checked(&c, 5000) == PLF_OK && c == NULL);
    puts("autonomous controller contracts passed");
    return 0;
}
