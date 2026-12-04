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

extern "C" plf_status plc_capability_assess(const plc_capability_snapshot* snapshot,
                                            uint64_t required, plc_capability_assessment* out) {
    if (!snapshot || !out || snapshot->struct_size != sizeof(plc_capability_snapshot) ||
        out->struct_size != sizeof(plc_capability_assessment) || snapshot->reserved != 0)
        return PLF_INVALID_ARGUMENT;
    const uint64_t available = snapshot->known & snapshot->hardware &
                               snapshot->os_supported & snapshot->permitted &
                               snapshot->runtime_available;
    out->generation = snapshot->generation;
    out->available = available;
    out->unknown = required & ~snapshot->known;
    out->missing = required & snapshot->known & ~available;
    out->supported = (out->missing | out->unknown) == 0 ? 1U : 0U;
    return PLF_OK;
}
