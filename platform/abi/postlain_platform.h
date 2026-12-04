#ifndef POSTLAIN_PLATFORM_RUNTIME_H
#define POSTLAIN_PLATFORM_RUNTIME_H

/* POSTLAIN Platform Runtime 1.0. C99 ABI; all callbacks and userdata are borrowed.
 * Host operations are caller-serialized; concurrent/reentrant calls fail fast.
 * The host never escalates permissions, polls, spawns threads, or controls OS
 * schedulers. Platform adapters must report capabilities truthfully.
 */
#include "controllers/master/postlain_controller.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PLP_ABI_MAJOR = 1, PLP_ABI_MINOR = 0, PLP_ADAPTER_MAJOR = 1, PLP_ADAPTER_MINOR = 0 };
typedef struct plp_host plp_host;

typedef uint32_t plp_platform_kind;
enum { PLP_PLATFORM_UNKNOWN=0, PLP_PLATFORM_ANDROID=1, PLP_PLATFORM_WINDOWS=2,
       PLP_PLATFORM_MACOS=3, PLP_PLATFORM_IOS=4, PLP_PLATFORM_LINUX=5, PLP_PLATFORM_WEB=6 };

typedef uint32_t plp_feature_state;
enum { PLP_FEATURE_UNKNOWN=0, PLP_FEATURE_AVAILABLE=1,
       PLP_FEATURE_UNAVAILABLE=2, PLP_FEATURE_RESTRICTED=3 };

typedef struct plp_device_info {
    uint32_t struct_size;
    uint32_t platform;
    uint32_t os_api_level;
    uint32_t cpu_logical_count;
    uint64_t physical_memory_bytes;
    uint32_t gpu_api_major; /* 0 means unknown, not "no GPU" */
    uint32_t gpu_api_minor;
    uint32_t reserved[2];
} plp_device_info;

/* Adapter data is caller-owned, not a snapshot of privileges granted by POSTLAIN.
 * A snapshot must be fully initialized, with reserved=0, on success.
 * Unknown bits must remain absent from known.
 */
typedef struct plp_adapter_v1 {
    uint32_t struct_size;
    uint32_t major;
    uint32_t minor;
    uint32_t platform;
    void* user;
    plf_status (*device_info)(void* user, plp_device_info* out);
    plf_status (*capabilities)(void* user, plc_capability_snapshot* out);
} plp_adapter_v1;

/* Caller supplies monotonic event generation and clock ticks (same units).
 * Values in 0..1000; GPU/I/O/energy/latency are advisory, never OS controls.
 * No automatic telemetry collection; host only counts explicit operations.
 */
typedef struct plp_resource_signal {
    uint32_t struct_size;
    uint32_t foreground;
    uint32_t latency_sensitive;
    uint32_t keep_background;
    uint64_t generation;
    uint64_t now_tick;
    uint64_t required_capabilities;
    uint32_t cpu_pressure;
    uint32_t memory_pressure;
    uint32_t thermal_pressure;
    uint32_t queue_pressure;
    uint32_t gpu_pressure;
    uint32_t io_pressure;
    uint32_t energy_pressure;
    uint32_t latency_pressure;
    uint32_t max_workers;
    uint32_t max_pending;
    uint32_t feedback_alpha;
    uint32_t enable_below;
    uint32_t disable_above;
    uint32_t reserved;
    uint64_t cooldown_ticks;
    plc_policy_request policy;
} plp_resource_signal;

/* Synchronous, zero-queue event gateway. Payload is borrowed only for the call.
 * No handler can escalate privileges; Controller validates generations. */
enum { PLP_EVENT_CAPABILITIES=1, PLP_EVENT_RESOURCE_PRESSURE=2 };
typedef struct plp_event {
    uint32_t struct_size;
    uint32_t type;
    uint32_t reserved;
    uint32_t reserved2;
    const void* payload;
    size_t payload_size;
} plp_event;

typedef struct plp_runtime_snapshot {
    uint32_t struct_size;
    uint32_t platform;
    uint32_t has_capability_observation;
    uint32_t reserved;
    uint64_t capability_generation;
    uint64_t known_capabilities;
    uint64_t effective_capabilities;
    uint64_t accepted_events;
    uint64_t rejected_events;
    uint64_t resource_observations;
    uint64_t adapter_errors;
    plc_controller_snapshot controller;
} plp_runtime_snapshot;

typedef struct plp_feature_result {
    uint32_t struct_size;
    uint32_t state;
    uint64_t available;
    uint64_t missing;
    uint64_t unknown;
} plp_feature_result;

/* A single ABI table permits backward-compatible append-only growth.
 * Controller is owned by host, modules are borrowed from caller. The owning
 * application must stop all concurrent calls before destroy_checked.
 */
typedef struct plp_api_v1 {
    uint32_t struct_size;
    uint32_t major;
    uint32_t minor;
    plf_status (*create)(const plp_adapter_v1* adapter, plp_host** out);
    plf_status (*destroy_checked)(plp_host** host, uint32_t timeout_ms);
    plf_status (*refresh_capabilities)(plp_host* host);
    plf_status (*ingest_capabilities)(plp_host* host, const plc_capability_snapshot* observation);
    plf_status (*assess)(plp_host* host, uint64_t required, plp_feature_result* out);
    plf_status (*device_info)(plp_host* host, plp_device_info* out);
    plf_status (*reconcile)(plp_host* host, const plp_resource_signal* observation,
                            plc_controller_adaptation* out);
    plf_status (*evaluate_extended)(plp_host* host, const plp_resource_signal* observation,
                                     plc_resource_budget_decision* out);
    plf_status (*register_module)(plp_host* host, const plm_module_descriptor* descriptor);
    plf_status (*activate_one)(plp_host* host, plf_string_view id);
    plf_status (*stop_one_for)(plp_host* host, plf_string_view id, uint32_t timeout_ms);
    plf_status (*unregister_module)(plp_host* host, plf_string_view id);
    plf_status (*snapshot)(plp_host* host, plp_runtime_snapshot* out);
    /* Explicit and bounded: affects only Foundation context owned by Master. */
    plf_status (*apply_budget)(plp_host* host, const plc_resource_budget_decision* budget);
    /* Caller-triggered lifecycle/recovery, never an implicit retry timer. */
    plf_status (*suspend_one)(plp_host* host, plf_string_view id);
    plf_status (*resume_one)(plp_host* host, plf_string_view id);
    plf_status (*recover_one)(plp_host* host, plf_string_view id,
                              const plc_recovery_request* request, plc_recovery_decision* decision);
    /* Resource events require a sized adaptation output; capability events do not. */
    plf_status (*dispatch)(plp_host* host, const plp_event* event,
                            plc_controller_adaptation* adaptation);
} plp_api_v1;

/* NULL for unsupported major/minor. Provider table is process-lifetime static. */
const plp_api_v1* plp_get_api(uint32_t requested_major, uint32_t minimum_minor);

#ifdef __cplusplus
}
#endif
#endif
