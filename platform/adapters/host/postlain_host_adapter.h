#ifndef POSTLAIN_HOST_ADAPTER_H
#define POSTLAIN_HOST_ADAPTER_H
#include "platform/abi/postlain_platform.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Portable public-OS host metadata, explicitly requested. Unknown CPU/RAM
 * stay zero; GPU and capability/permission observations are NOT invented.
 * This is a minimal adapter, NOT OS-wide performance control. */
plf_status plp_host_device_info_current(plp_device_info* out);
plf_status plp_host_adapter_make(plp_adapter_v1* out);
#ifdef __cplusplus
}
#endif
#endif
