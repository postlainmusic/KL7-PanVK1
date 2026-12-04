#include "platform/active/postlain_active_intelligence.h"
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "FAIL %s:%d: %s\n",__FILE__,__LINE__,#x); abort(); } } while (0)
int main(void) {
    plp_active_sample a={0},b={0};
    a.struct_size=b.struct_size=sizeof(a);
    a.valid_mask=b.valid_mask=PLP_ACTIVE_CPU|PLP_ACTIVE_MEMORY|PLP_ACTIVE_IO|PLP_ACTIVE_LATENCY;
    a.cpu_logical_count=b.cpu_logical_count=8;
    a.monotonic_ns=1000000000ULL; b.monotonic_ns=1100000000ULL;
    a.process_cpu_ns=100000000; b.process_cpu_ns=300000000;
    a.process_rss_bytes=1000000; b.process_rss_bytes=1400000;
    a.process_read_bytes=100; b.process_read_bytes=250;
    a.process_write_bytes=300; b.process_write_bytes=500;
    a.operation_count=1; b.operation_count=101;
    plp_active_observation observed={0};observed.struct_size=sizeof(observed);
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_OK);
    CHECK(observed.observed_mask==(PLP_ACTIVE_CPU|PLP_ACTIVE_MEMORY|PLP_ACTIVE_IO|PLP_ACTIVE_LATENCY));
    CHECK(observed.process_cpu_permille==250 && observed.operations==100);
    CHECK(observed.process_rss_delta_abs==400000 && observed.read_delta_bytes==150 && observed.write_delta_bytes==200);
    CHECK(observed.gpu_pressure==0 && !(observed.observed_mask & PLP_ACTIVE_GPU));
    plp_resource_signal original={0}; original.struct_size=sizeof(original);
    original.cpu_pressure=900; original.memory_pressure=100; original.thermal_pressure=200;
    original.gpu_pressure=0;original.max_workers=2;original.max_pending=8;
    plp_resource_signal target={0};target.struct_size=sizeof(target);
    CHECK(plp_active_project_resource(&observed,&original,&target)==PLF_OK);
    CHECK(target.cpu_pressure==250 && target.thermal_pressure==200);
    CHECK(target.memory_pressure==100 && target.gpu_pressure==0);
    observed.observed_mask &= ~PLP_ACTIVE_CPU;
    target.cpu_pressure=123;
    CHECK(plp_active_project_resource(&observed,&original,&target)==PLF_INVALID_ARGUMENT);
    CHECK(target.cpu_pressure==123);
    observed.observed_mask |= PLP_ACTIVE_CPU;
    b.monotonic_ns=a.monotonic_ns;
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_INVALID_ARGUMENT);
    b.monotonic_ns=a.monotonic_ns+100000000ULL;
    b.process_cpu_ns=a.process_cpu_ns-1;
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_INVALID_STATE);
    b.process_cpu_ns=a.process_cpu_ns+200000000;
    b.process_read_bytes=a.process_read_bytes-1;
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_INVALID_STATE);
    b.process_read_bytes=a.process_read_bytes+1;
    b.valid_mask=PLP_ACTIVE_MEMORY;
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_OK);
    CHECK(observed.observed_mask==PLP_ACTIVE_MEMORY && observed.cpu_source==PLP_ACTIVE_SOURCE_NONE);
    b.valid_mask=0;
    CHECK(plp_active_compute(&a,&b,&observed)==PLF_NOT_FOUND);
    CHECK(observed.observed_mask==PLP_ACTIVE_MEMORY); /* no clobber */
    puts("Platform Active Intelligence measurement provenance PASS");
    return 0;
}
