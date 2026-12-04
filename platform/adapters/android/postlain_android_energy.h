#ifndef POSTLAIN_ANDROID_ENERGY_H
#define POSTLAIN_ANDROID_ENERGY_H
#include "platform/abi/postlain_platform.h"
#ifdef __cplusplus
extern "C" {
#endif
/* These values come ONLY from caller-observed Android BatteryManager public
 * properties and ACTION_BATTERY_CHANGED voltage. No special permission,
 * battery driver access, OS-wide GPU energy attribution or polling.
 * Power is approximate net BATTERY electrical power, NOT total chip watts. */
enum { PLP_BATTERY_FLOW_UNKNOWN=0, PLP_BATTERY_FLOW_CHARGING=1,
       PLP_BATTERY_FLOW_DISCHARGING=2, PLP_BATTERY_FLOW_IDLE=3 };
typedef struct plp_battery_electrical_sample {
    uint32_t struct_size;
    uint32_t flow;
    int64_t signed_current_ua;
    uint32_t voltage_mv;
    uint32_t reserved;
    uint64_t absolute_battery_power_uw;
} plp_battery_electrical_sample;
/* Android BatteryManager.BATTERY_PROPERTY_CURRENT_NOW returns Integer.MIN_VALUE
 * when unsupported. A missing/invalid voltage or current returns NOT_FOUND
 * and leaves output untouched. Values are caller-supplied SDK observations. */
plf_status plp_android_battery_electrical(
    int64_t observed_current_ua,uint32_t observed_voltage_mv,
    plp_battery_electrical_sample* out);
#ifdef __cplusplus
}
#endif
#endif
