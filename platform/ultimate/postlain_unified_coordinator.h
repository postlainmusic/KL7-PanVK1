#ifndef POSTLAIN_UNIFIED_COORDINATOR_H
#define POSTLAIN_UNIFIED_COORDINATOR_H
#include "platform/ultimate/postlain_ultimate_runtime.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Caller-owned synchronous coordination of admitted CPU/GPU/IO/maintenance
 * work. Never schedules OS threads, changes GPU clocks, polls or phones home.
 * Only work explicitly registered in the supplied job array is controlled.
 * A fault circuit breaker is logical containment, NOT process isolation. */
enum { PLU_COORD_MAJOR=1, PLU_COORD_MINOR=0, PLU_COORD_MAX_JOBS=32 };
/* MAX_JOBS is the per-tick active registry limit, not a lifetime limit.
 * Idle identities may be evicted when a new ID needs capacity; retained IDs
 * preserve their breaker and measured-cost history. */
enum { PLU_COORD_BATTERY_LEVEL=1u, PLU_COORD_BATTERY_TERMINAL_POWER=2u,
       PLU_COORD_AVAILABLE_MEMORY=4u };
enum { PLU_COORD_REASON_LANE=1u, PLU_COORD_REASON_ENERGY=2u,
       PLU_COORD_REASON_BREAKER=4u, PLU_COORD_REASON_MEMORY_HEADROOM=8u,
       PLU_COORD_REASON_BATTERY=16u, PLU_COORD_REASON_THERMAL=32u,
       PLU_COORD_REASON_LIMIT=64u, PLU_COORD_REASON_INSUFFICIENT_DATA=128u };
enum { PLU_COORD_METRIC_WALL=1u, PLU_COORD_METRIC_THREAD_CPU=2u };
typedef struct plu_coordinator plu_coordinator;
typedef struct plu_coord_config {
    uint32_t struct_size;
    uint32_t reserved;
    plu_config core; /* versioned existing fail-closed resource/session policy */
    uint64_t cpu_budget_ns; /* per host tick; 0 = unlimited */
    uint64_t gpu_budget_ns; /* includes actual callback and driver wall-time */
    uint64_t io_budget_ns;
    uint64_t estimated_energy_budget_uj; /* owner estimates, NOT measured watts */
    uint64_t minimum_available_memory_bytes; /* public OS advisory only */
    uint64_t battery_power_advisory_uw; /* net battery terminal power, not GPU */
    uint64_t breaker_cooldown_ns; /* >0, explicit host clock */
    uint32_t breaker_failure_threshold; /* >0, per stable job ID */
    uint32_t maximum_jobs_per_tick; /* 1..32 */
    uint32_t battery_conserve_below_permille; /* 0 disables */
    uint32_t reserved2;
} plu_coord_config;
typedef struct plu_coord_signal {
    uint32_t struct_size;
    uint32_t known_mask; /* PLU_COORD_*; values otherwise ignored */
    plu_environment os; /* fresh, monotonic, thermal/memory required */
    uint64_t now_ns; /* same monotonic clock origin as os.monotonic_ns */
    uint64_t available_memory_bytes; /* OS-wide, not process free allocation */
    uint64_t battery_terminal_power_uw; /* net battery, not workload watts */
    uint32_t battery_level_permille; /* 0..1000 */
    uint32_t reserved;
} plu_coord_signal;
typedef struct plu_coord_job {
    uint32_t struct_size;
    uint32_t id; /* persistent nonzero ID for adaptation and fault history */
    uint32_t kind; /* PLU_WORK_* */
    uint32_t importance; /* PLP_ACTIVE_WORK_* */
    uint32_t units; /* nonzero, caller-defined transferable work units */
    uint32_t reserved;
    uint64_t scratch_bytes; /* real managed session allocation while invoked */
    uint64_t estimated_wall_ns; /* supplied workload hint; >0 */
    uint64_t estimated_energy_uj; /* supplied model, may be unknown=0 */
    plu_buffered_callback callback; /* synchronous; cannot reenter session */
    void* user;
} plu_coord_job;
typedef struct plu_coord_result {
    uint32_t struct_size;
    uint32_t id;
    uint32_t disposition; /* PLU_DISPATCH_* */
    uint32_t reason_flags; /* PLU_COORD_REASON_* ORed with reason shift? */
    uint32_t authorized_units;
    uint32_t status; /* plf_status */
    uint32_t measurement_mask;
    uint32_t consecutive_faults;
    uint64_t callback_wall_ns; /* measured, never total system GPU time */
    uint64_t callback_thread_cpu_ns;
    uint64_t estimated_energy_charged_uj; /* model units ONLY */
    uint64_t circuit_open_until_ns;
} plu_coord_result;
typedef struct plu_coord_snapshot {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t ticks;
    uint64_t selected_jobs;
    uint64_t succeeded_jobs;
    uint64_t failed_jobs;
    uint64_t deferred_jobs;
    uint64_t completed_units;
    uint64_t failed_units;
    uint64_t estimated_energy_charged_uj;
    uint64_t observed_callback_wall_ns;
    uint64_t observed_callback_thread_cpu_ns;
    uint64_t owner_live_memory_bytes;
    uint64_t owner_peak_memory_bytes;
    uint64_t last_tick_ns;
    uint32_t active_fault_circuits;
    uint32_t tracked_job_ids;
} plu_coord_snapshot;
plf_status plu_coord_create(const plu_coord_config* config,plu_coordinator** out);
plf_status plu_coord_destroy(plu_coordinator** owner);
/* One atomic-ish caller-owned iteration: validate all inputs first, ingest a
 * fresh Android-style public observation, adapt lane/time/energy/memory policy,
 * prioritize fairly, invoke approved callbacks, meter and trip fault circuits.
 * Caller must serialize calls; no reentrant callbacks or persistent workers.
 * Outputs are set only after input validation; callback failures are returned
 * in per-job result, not disguised as a successful user workload. */
plf_status plu_coord_tick(plu_coordinator* coordinator,const plu_coord_signal* signal,
                          const plu_coord_job* jobs,uint32_t count,
                          plu_coord_result* results,uint32_t result_capacity);
plf_status plu_coord_snapshot_state(plu_coordinator* coordinator,
                                    plu_coord_snapshot* out);
#ifdef __cplusplus
}
#endif
#endif
