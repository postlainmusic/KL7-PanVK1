#include "platform/adapters/host/postlain_host_adapter.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do {if(!(x)){fprintf(stderr,"HOST ADAPTER FAIL %d\n",__LINE__);abort();}}while(0)
int main(void) {
    plp_device_info observed={0};
    observed.struct_size=sizeof(observed);
    CHECK(plp_host_device_info_current(&observed)==PLF_OK);
#if defined(_WIN32)
    CHECK(observed.platform==PLP_PLATFORM_WINDOWS);
#elif defined(__APPLE__)
    CHECK(observed.platform==PLP_PLATFORM_MACOS);
#elif defined(__linux__)
    CHECK(observed.platform==PLP_PLATFORM_LINUX);
#endif
    CHECK(observed.cpu_logical_count>0 && observed.physical_memory_bytes>0);
    CHECK(observed.gpu_api_major==0 && observed.gpu_api_minor==0);
    plp_adapter_v1 adapter={0};adapter.struct_size=sizeof(adapter);
    CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
    CHECK(adapter.platform==observed.platform && adapter.device_info!=NULL);
    CHECK(adapter.capabilities==NULL);
    const plp_api_v1* api=plp_get_api(PLP_ABI_MAJOR,PLP_ABI_MINOR);
    CHECK(api && api->struct_size==sizeof(*api));
    plp_host* host=NULL;
    CHECK(api->create(&adapter,&host)==PLF_OK && host!=NULL);
    plp_device_info actual={0};actual.struct_size=sizeof(actual);
    CHECK(api->device_info(host,&actual)==PLF_OK);
    CHECK(actual.platform==observed.platform && actual.cpu_logical_count>0);
    plp_feature_result capability={0};capability.struct_size=sizeof(capability);
    CHECK(api->assess(host,1,&capability)==PLF_OK);
    CHECK(capability.state==PLP_FEATURE_UNKNOWN);
    CHECK(api->destroy_checked(&host,1000)==PLF_OK && host==NULL);
    puts("Portable public OS host adapter, unknown capabilities PASS");
}
