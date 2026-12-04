#ifndef POSTLAIN_CAPABILITY_CONTROLLER_H
#define POSTLAIN_CAPABILITY_CONTROLLER_H

#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif

/* Caller supplies observed capability bits; no implicit device probing. */
typedef struct plc_capability_result {
    uint32_t struct_size;
    uint32_t supported;
    uint64_t available;
    uint64_t required;
    uint64_t missing;
} plc_capability_result;
plf_status plc_capability_evaluate(uint64_t available, uint64_t required,
                                   plc_capability_result* result);

/* Versioned, externally supplied snapshot. Unknown is never treated as permitted. */
typedef struct plc_capability_snapshot {
    uint32_t struct_size;
    uint32_t reserved;
    uint64_t generation;
    uint64_t known;
    uint64_t hardware;
    uint64_t os_supported;
    uint64_t permitted;
    uint64_t runtime_available;
} plc_capability_snapshot;

typedef struct plc_capability_assessment {
    uint32_t struct_size;
    uint32_t supported;
    uint64_t generation;
    uint64_t available;
    uint64_t missing;
    uint64_t unknown;
} plc_capability_assessment;
plf_status plc_capability_assess(const plc_capability_snapshot* snapshot,
                                  uint64_t required, plc_capability_assessment* result);
#ifdef __cplusplus
}
#endif
#endif
