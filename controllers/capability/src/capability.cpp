#include "controllers/capability/postlain_capability.h"

extern "C" plf_status plc_capability_evaluate(uint64_t available, uint64_t required,
                                               plc_capability_result* result) {
    if (!result || result->struct_size != sizeof(plc_capability_result)) return PLF_INVALID_ARGUMENT;
    result->available = available;
    result->required = required;
    result->missing = required & ~available;
    result->supported = result->missing == 0 ? 1U : 0U;
    return PLF_OK;
}
