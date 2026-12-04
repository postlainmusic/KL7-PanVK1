#ifndef POSTLAIN_HOST_PROCESS_ISOLATION_H
#define POSTLAIN_HOST_PROCESS_ISOLATION_H
#include "platform/ultimate/postlain_ultimate_runtime.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Explicit, synchronous, caller-owned child process supervision.
 * No shell invocation, network, root, daemon or detached worker.
 * Child process crash/timeout cannot crash/hang the supervising Runtime
 * except for OS kernel failures. The child executable MUST be trusted:
 * this is an address-space fault boundary, NOT a security sandbox.
 * Android and iOS application sandbox restrictions are respected; an
 * unsupported app-host process launch returns PLF_NOT_FOUND. */
enum { PLP_ISOLATE_EXITED=1, PLP_ISOLATE_CRASHED=2, PLP_ISOLATE_TIMEOUT=3 };
enum { PLP_ISOLATE_MAX_ARGS=16, PLP_ISOLATE_MAX_PATH=4096 };
typedef struct plp_isolated_request {
    uint32_t struct_size;
    uint32_t argc; /* 1..16, argv[0] must identify executable */
    const char* absolute_executable_utf8;
    const char* const* argv_utf8; /* borrowed for this synchronous call */
    uint32_t timeout_ms; /* >0, capped at 60000 */
    uint32_t reserved;
} plp_isolated_request;
typedef struct plp_isolated_result {
    uint32_t struct_size;
    uint32_t state; /* PLP_ISOLATE_* */
    int32_t exit_code; /* meaningful only in EXITED */
    int32_t termination_signal; /* POSIX, meaningful only in CRASHED */
    uint64_t elapsed_wall_ns; /* child duration + supervision, not CPU use */
    uint32_t observed;
    uint32_t reserved;
} plp_isolated_result;
plf_status plp_host_isolated_run(const plp_isolated_request* input,
                                 plp_isolated_result* out);
/* Direct adapter usable as a plu_coord_job.callback. Execute exactly one
 * explicitly requested trusted child job, map abnormal exit/timeout to a
 * work failure so the unified circuit breaker delays future retries.
 * No auto-restart or background process when the host does not tick. */
typedef struct plp_isolated_coord_task {
    uint32_t struct_size;
    uint32_t reserved;
    plp_isolated_request request;
    plp_isolated_result last;
} plp_isolated_coord_task;
plf_status plp_host_isolated_coord_callback(void* task,uint32_t units,
                                            void* scratch,uint64_t scratch_bytes);

#ifdef __cplusplus
}
#endif
#endif
