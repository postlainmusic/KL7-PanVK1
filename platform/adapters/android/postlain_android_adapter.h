#ifndef POSTLAIN_ANDROID_ADAPTER_H
#define POSTLAIN_ANDROID_ADAPTER_H
#include "platform/abi/postlain_platform.h"
#ifdef __cplusplus
extern "C" {
#endif

/* Android OS/permission/runtime observations must be supplied by the app's
 * authorized lifecycle/permission callbacks. No root, private sysfs, or
 * forged Vulkan/GPU capabilities. Access is caller-serialized with Runtime.
 */
typedef struct plp_android_state {
    uint32_t struct_size;
    uint32_t has_observation;
    plc_capability_snapshot observed;
} plp_android_state;

plf_status plp_android_state_initialize(plp_android_state* state);
plf_status plp_android_state_update(plp_android_state* state,
                                     const plc_capability_snapshot* observed);
plf_status plp_android_adapter_make(plp_android_state* state,
                                    plp_adapter_v1* adapter);
#ifdef __cplusplus
}
#endif
#endif
