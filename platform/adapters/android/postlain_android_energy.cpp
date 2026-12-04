#include "platform/adapters/android/postlain_android_energy.h"
#include <cstdint>
#include <climits>
#include <limits>
extern "C" plf_status plp_android_battery_electrical(
        int64_t current,uint32_t voltage,plp_battery_electrical_sample* out) {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    if(current==INT32_MIN || !voltage || voltage>30000U)return PLF_NOT_FOUND;
    if(current==INT64_MIN)return PLF_INVALID_ARGUMENT;
    const uint64_t abs_current=static_cast<uint64_t>(current<0?-current:current);
    if(abs_current>UINT64_MAX/static_cast<uint64_t>(voltage))
        return PLF_INVALID_ARGUMENT;
    plp_battery_electrical_sample sample{};
    sample.struct_size=sizeof(sample);
    sample.signed_current_ua=current;
    sample.voltage_mv=voltage;
    sample.absolute_battery_power_uw=
        abs_current*static_cast<uint64_t>(voltage)/1000ULL;
    sample.flow=current<0?PLP_BATTERY_FLOW_DISCHARGING:
                current>0?PLP_BATTERY_FLOW_CHARGING:PLP_BATTERY_FLOW_IDLE;
    *out=sample;
    return PLF_OK;
}
