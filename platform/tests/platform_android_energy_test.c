#include "platform/adapters/android/postlain_android_energy.h"
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <limits.h>
#define CHECK(x) do{if(!(x)){fprintf(stderr,"ENERGY FAIL %d\n",__LINE__);abort();}}while(0)
int main(void){
    plp_battery_electrical_sample s={0};s.struct_size=sizeof(s);
    CHECK(plp_android_battery_electrical(-500000,4000,&s)==PLF_OK);
    CHECK(s.flow==PLP_BATTERY_FLOW_DISCHARGING && s.absolute_battery_power_uw==2000000);
    CHECK(s.signed_current_ua==-500000 && s.voltage_mv==4000);
    CHECK(plp_android_battery_electrical(125000,4000,&s)==PLF_OK);
    CHECK(s.flow==PLP_BATTERY_FLOW_CHARGING && s.absolute_battery_power_uw==500000);
    CHECK(plp_android_battery_electrical(0,3900,&s)==PLF_OK);
    CHECK(s.flow==PLP_BATTERY_FLOW_IDLE && s.absolute_battery_power_uw==0);
    s.voltage_mv=999;
    CHECK(plp_android_battery_electrical(INT32_MIN,3900,&s)==PLF_NOT_FOUND);
    CHECK(s.voltage_mv==999);
    CHECK(plp_android_battery_electrical(-10,0,&s)==PLF_NOT_FOUND);
    CHECK(s.voltage_mv==999);
    CHECK(plp_android_battery_electrical(INT64_MAX,30000,&s)==PLF_INVALID_ARGUMENT);
    CHECK(s.voltage_mv==999);
    CHECK(plp_android_battery_electrical(-10,4500,NULL)==PLF_INVALID_ARGUMENT);
    puts("Android public-SDK battery power provenance PASS");
}
