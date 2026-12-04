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
    /* Public Android-style thermal severity, with freshness and workload class.
     * Only our optional jobs may be deferred; core lifecycle always allowed. */
    plp_active_environment environment={0};
    environment.struct_size=sizeof(environment);
    environment.observed_mask=PLP_ACTIVE_ENV_THERMAL|PLP_ACTIVE_ENV_MEMORY|PLP_ACTIVE_ENV_POWER;
    environment.monotonic_ns=1000000000ULL;
    environment.thermal_status=3;
    plp_active_work_request work={0};
    work.struct_size=sizeof(work);
    work.now_ns=1100000000ULL;
    work.max_age_ns=200000000ULL;
    work.importance=PLP_ACTIVE_WORK_OPTIONAL;
    plp_active_work_decision admission={0};
    admission.struct_size=sizeof(admission);
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK);
    CHECK(admission.disposition==PLP_ACTIVE_ADMIT_DEFER &&
          admission.suggested_work_permille==0 &&
          (admission.reason_flags&PLP_ACTIVE_ADMIT_REASON_THERMAL));
    work.importance=PLP_ACTIVE_WORK_INTERACTIVE;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_REDUCE &&
          admission.suggested_work_permille==500);
    work.importance=PLP_ACTIVE_WORK_CRITICAL;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_REDUCE);
    environment.thermal_status=0;
    work.importance=PLP_ACTIVE_WORK_OPTIONAL;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_RUN);
    environment.memory_low=1;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_DEFER);
    environment.memory_low=0;
    environment.power_save=1;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_DEFER);
    environment.power_save=0;
    environment.thermal_status=2;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_REDUCE);
    environment.thermal_status=6;
    work.importance=PLP_ACTIVE_WORK_INTERACTIVE;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_OK &&
          admission.disposition==PLP_ACTIVE_ADMIT_DEFER);
    environment.thermal_status=7;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_INVALID_ARGUMENT);
    environment.thermal_status=0;
    admission.disposition=99;
    work.now_ns=environment.monotonic_ns+work.max_age_ns+1ULL;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_NOT_FOUND &&
          admission.disposition==99);
    work.now_ns=1100000000ULL;
    environment.observed_mask=PLP_ACTIVE_ENV_POWER;
    CHECK(plp_active_admit_work(&environment,&work,&admission)==PLF_NOT_FOUND &&
          admission.disposition==99);
    /* Thread-specific process accounting is distinct from process-wide CPU. */
    plp_active_thread_sample tb={0}, ta={0};
    plp_active_thread_delta td={0};
    tb.struct_size=ta.struct_size=sizeof(tb);
    td.struct_size=sizeof(td);
    tb.valid=ta.valid=1;
    tb.monotonic_ns=100000000ULL; ta.monotonic_ns=200000000ULL;
    tb.thread_cpu_ns=5000000ULL; ta.thread_cpu_ns=65000000ULL;
    CHECK(plp_active_compute_thread_delta(&tb,&ta,&td)==PLF_OK &&
          td.valid==1 && td.thread_cpu_delta_ns==60000000ULL &&
          td.thread_busy_permille==600);
    ta.thread_cpu_ns=105000000ULL;
    CHECK(plp_active_compute_thread_delta(&tb,&ta,&td)==PLF_OK &&
          td.thread_busy_permille==1000);
    td.thread_busy_permille=17;
    ta.monotonic_ns=tb.monotonic_ns;
    CHECK(plp_active_compute_thread_delta(&tb,&ta,&td)==PLF_INVALID_STATE &&
          td.thread_busy_permille==17);
    ta.monotonic_ns=200000000ULL;
    ta.thread_cpu_ns=tb.thread_cpu_ns-1;
    CHECK(plp_active_compute_thread_delta(&tb,&ta,&td)==PLF_INVALID_STATE &&
          td.thread_busy_permille==17);
    ta.valid=0;
    CHECK(plp_active_compute_thread_delta(&tb,&ta,&td)==PLF_NOT_FOUND &&
          td.thread_busy_permille==17);
#ifndef __ANDROID__
    CHECK(plp_active_sample_thread(&ta)==PLF_NOT_FOUND);
#endif
    plp_owned_memory own={0}; own.struct_size=sizeof(own);
    CHECK(plp_owned_memory_change(&own,4096,1)==PLF_OK);
    CHECK(plp_owned_memory_change(&own,1024,1)==PLF_OK);
    CHECK(own.live_bytes==5120 && own.peak_bytes==5120 &&
          own.successful_allocations==2);
    CHECK(plp_owned_memory_change(&own,4096,0)==PLF_OK);
    CHECK(own.live_bytes==1024 && own.successful_frees==1);
    CHECK(plp_owned_memory_change(&own,2048,0)==PLF_INVALID_STATE &&
          own.live_bytes==1024);
    CHECK(plp_owned_memory_change(&own,1024,0)==PLF_OK && own.live_bytes==0);
    CHECK(plp_owned_memory_change(&own,0,1)==PLF_INVALID_ARGUMENT);
    plp_io_window iow={0};iow.struct_size=sizeof(iow);
    CHECK(plp_io_compute(4096,1000000,&iow)==PLF_OK);
    CHECK(iow.valid==1 && iow.bytes_per_second==4096000ULL);
    CHECK(plp_io_compute(4096,0,&iow)==PLF_INVALID_ARGUMENT);
    CHECK(iow.bytes_per_second==4096000ULL);
    plp_gpu_probe gpu_probe={0};gpu_probe.struct_size=sizeof(gpu_probe);
    CHECK(plp_gpu_probe_android(3,&gpu_probe)==PLF_INVALID_ARGUMENT);
#ifndef __ANDROID__
    CHECK(plp_gpu_probe_android(PLP_GPU_QUERY_ONLY,&gpu_probe)==PLF_NOT_FOUND);
#endif
    plp_io_probe cache_probe={0};
    cache_probe.struct_size=sizeof(cache_probe);
    CHECK(plp_io_probe_android(NULL,&cache_probe)==PLF_INVALID_ARGUMENT);
#ifndef __ANDROID__
    CHECK(plp_io_probe_android("/tmp",&cache_probe)==PLF_NOT_FOUND);
#endif
    CHECK(cache_probe.checksum_valid==0);
    plp_gpu_compute_probe compute={0};
    compute.struct_size=sizeof(compute);
    compute.bytes_verified=77;
    CHECK(plp_gpu_compute_android(3,&compute)==PLF_INVALID_ARGUMENT);
    CHECK(compute.bytes_verified==77);
#ifndef __ANDROID__
    CHECK(plp_gpu_compute_android(PLP_GPU_COMPUTE_QUERY_ONLY,&compute)==PLF_NOT_FOUND);
    CHECK(compute.bytes_verified==77);
#endif

    plp_gpu_render_probe render={0};
    render.struct_size=sizeof(render);
    render.pixels_verified=77;
    CHECK(plp_gpu_render_android(3,&render)==PLF_INVALID_ARGUMENT);
    CHECK(render.pixels_verified==77);
#ifndef __ANDROID__
    CHECK(plp_gpu_render_android(PLP_GPU_RENDER_QUERY_ONLY,&render)==PLF_NOT_FOUND);
    CHECK(render.pixels_verified==77);
#endif
    puts("Platform Active Intelligence measurement provenance PASS");
    return 0;
}
