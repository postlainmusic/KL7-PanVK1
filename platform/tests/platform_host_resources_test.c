#include "platform/adapters/host/postlain_host_resources.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do{if(!(x)){fprintf(stderr,"HOST RESOURCES FAIL %d\n",__LINE__);abort();}}while(0)
int main(void){
    plp_host_resource_sample sample={0};
    sample.struct_size=sizeof(sample);
    sample.available_memory_bytes=123;
    CHECK(plp_host_sample_resources(NULL)==PLF_INVALID_ARGUMENT);
    const plf_status status=plp_host_sample_resources(&sample);
#if defined(_WIN32) || (defined(__linux__) && !defined(__ANDROID__)) || defined(__APPLE__)
    CHECK(status==PLF_OK);
    CHECK(sample.observed_monotonic_ns>0);
    CHECK((sample.known_mask&PLP_HOST_MEM_TOTAL)!=0);
    CHECK(sample.physical_memory_bytes>0);
    if(sample.known_mask&PLP_HOST_MEM_AVAILABLE)
        CHECK(sample.available_memory_bytes<=sample.physical_memory_bytes);
#else
    CHECK(status==PLF_NOT_FOUND && sample.available_memory_bytes==123);
#endif
    puts("Public OS resource observation and provenance PASS");
    return 0;
}
