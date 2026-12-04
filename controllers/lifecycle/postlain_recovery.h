#ifndef POSTLAIN_LIFECYCLE_RECOVERY_H
#define POSTLAIN_LIFECYCLE_RECOVERY_H
#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif
/* An event-driven pure retry decision; the caller owns all state and scheduling.
 * attempt counts prior failed executions; no retries run without a caller event. */
typedef struct plc_recovery_request {
    uint32_t struct_size;
    uint32_t attempt;
    uint32_t max_attempts;
    uint32_t safety_allowed;
    uint32_t dependencies_ready;
    uint32_t reserved;
    uint64_t now_tick;
    uint64_t last_failure_tick;
    uint64_t base_backoff_ticks;
    uint64_t max_backoff_ticks;
} plc_recovery_request;
enum { PLC_RECOVERY_STOP = 0, PLC_RECOVERY_RETRY = 1, PLC_RECOVERY_DEFER = 2 };
enum { PLC_RECOVERY_REASON_READY = 0, PLC_RECOVERY_REASON_SAFETY = 1,
       PLC_RECOVERY_REASON_CIRCUIT_OPEN = 2, PLC_RECOVERY_REASON_DEPENDENCY = 3,
       PLC_RECOVERY_REASON_BACKOFF = 4 };
typedef struct plc_recovery_decision {
    uint32_t struct_size;
    uint32_t action;
    uint32_t reason;
    uint32_t remaining_attempts;
    uint64_t wait_ticks;
} plc_recovery_decision;
plf_status plc_lifecycle_recovery(const plc_recovery_request* request,
                                  plc_recovery_decision* decision);
#ifdef __cplusplus
}
#endif
#endif
