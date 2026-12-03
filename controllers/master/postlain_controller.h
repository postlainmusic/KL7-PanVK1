#ifndef POSTLAIN_CONTROLLER_API_H
#define POSTLAIN_CONTROLLER_API_H

#include "contracts/modules/postlain_module.h"

#ifdef __cplusplus
extern "C" {
#endif

enum { PLC_ABI_MAJOR = 1, PLC_ABI_MINOR = 0 };
typedef struct plc_controller plc_controller;

typedef struct plc_api_v1 {
    uint32_t struct_size;
    uint32_t major;
    uint32_t minor;
    plf_status (*create)(uint64_t capabilities, plc_controller** out);
    void (*destroy)(plc_controller* controller); /* calls stop_all, releases Foundation */
    plf_status (*register_module)(plc_controller* controller, const plm_module_descriptor* module);
    plf_status (*activate_all)(plc_controller* controller); /* validates before any callback */
    plf_status (*stop_all)(plc_controller* controller); /* reverse dependency order */
    plf_status (*get_state)(plc_controller* controller, plf_string_view module_id, plm_module_state* out);
    size_t (*registered_count)(plc_controller* controller);
} plc_api_v1;

/* Same version handshake convention as Foundation; no platform ABI validation yet. */
const plc_api_v1* plc_get_api(uint32_t requested_major, uint32_t minimum_minor);

#ifdef __cplusplus
}
#endif
#endif
