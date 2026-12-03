#ifndef POSTLAIN_CAPABILITY_CONTROLLER_H
#define POSTLAIN_CAPABILITY_CONTROLLER_H

#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif

/* Host/platform supplies observed capabilities; Foundation never probes OS devices. */
typedef struct plc_capability_result {
    uint32_t struct_size;
    uint32_t supported;
    uint64_t available;
    uint64_t required;
    uint64_t missing;
} plc_capability_result;

/* PLF_OK means the evaluation completed, not necessarily that requirements are met. */
plf_status plc_capability_evaluate(uint64_t available, uint64_t required,
                                   plc_capability_result* result);
#ifdef __cplusplus
}
#endif
#endif
