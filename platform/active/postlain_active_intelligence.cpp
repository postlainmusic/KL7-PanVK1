#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#include <limits>
#ifdef __ANDROID__
#include <sys/resource.h>
#include <sys/types.h>
#include <time.h>
#include <unistd.h>
#include <stdio.h>
#include <string.h>
#endif

extern "C" plf_status plp_active_sample_thread(plp_active_thread_sample* out) {
    if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    plp_active_thread_sample sample{};
    sample.struct_size = sizeof(sample);
    timespec wall{}, cpu{};
    if (clock_gettime(CLOCK_MONOTONIC, &wall) != 0 ||
        clock_gettime(CLOCK_THREAD_CPUTIME_ID, &cpu) != 0) return PLF_INTERNAL_ERROR;
    sample.monotonic_ns = static_cast<uint64_t>(wall.tv_sec)*1000000000ULL +
                          static_cast<uint64_t>(wall.tv_nsec);
    sample.thread_cpu_ns = static_cast<uint64_t>(cpu.tv_sec)*1000000000ULL +
                           static_cast<uint64_t>(cpu.tv_nsec);
    sample.valid = 1;
    *out = sample;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
}

extern "C" plf_status plp_active_compute_thread_delta(
    const plp_active_thread_sample* before,
    const plp_active_thread_sample* after,
    plp_active_thread_delta* out) {
    if (!before || !after || !out ||
        before->struct_size != sizeof(*before) ||
        after->struct_size != sizeof(*after) ||
        out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
    if (before->valid != 1 || after->valid != 1)
        return PLF_NOT_FOUND;
    if (after->monotonic_ns <= before->monotonic_ns ||
        after->thread_cpu_ns < before->thread_cpu_ns)
        return PLF_INVALID_STATE;
    const uint64_t wall = after->monotonic_ns - before->monotonic_ns;
    const uint64_t cpu = after->thread_cpu_ns - before->thread_cpu_ns;
    plp_active_thread_delta d{};
    d.struct_size = sizeof(d);
    d.valid = 1;
    d.elapsed_ns = wall;
    d.thread_cpu_delta_ns = cpu;
    const uint64_t unit = wall / 1000ULL + (wall % 1000ULL != 0);
    d.thread_busy_permille = cpu >= wall ? 1000U : static_cast<uint32_t>(cpu / unit);
    *out = d;
    return PLF_OK;
}

extern "C" plf_status plp_active_admit_work(
    const plp_active_environment* environment,
    const plp_active_work_request* request,
    plp_active_work_decision* out) {
    if (!environment || !request || !out ||
        environment->struct_size != sizeof(*environment) ||
        request->struct_size != sizeof(*request) ||
        out->struct_size != sizeof(*out) ||
        environment->reserved || request->reserved[0] || request->reserved[1] ||
        (environment->observed_mask & ~(PLP_ACTIVE_ENV_THERMAL | PLP_ACTIVE_ENV_MEMORY |
                                         PLP_ACTIVE_ENV_POWER)) ||
        (environment->observed_mask & PLP_ACTIVE_ENV_THERMAL &&
         environment->thermal_status > 6) ||
        (environment->observed_mask & PLP_ACTIVE_ENV_MEMORY &&
         environment->memory_low > 1) ||
        (environment->observed_mask & PLP_ACTIVE_ENV_POWER &&
         environment->power_save > 1) ||
        request->importance < PLP_ACTIVE_WORK_CRITICAL ||
        request->importance > PLP_ACTIVE_WORK_OPTIONAL ||
        !request->max_age_ns)
        return PLF_INVALID_ARGUMENT;
    if ((environment->observed_mask &
         (PLP_ACTIVE_ENV_THERMAL | PLP_ACTIVE_ENV_MEMORY)) !=
        (PLP_ACTIVE_ENV_THERMAL | PLP_ACTIVE_ENV_MEMORY) ||
        environment->monotonic_ns > request->now_ns ||
        request->now_ns - environment->monotonic_ns > request->max_age_ns)
        return PLF_NOT_FOUND;

    plp_active_work_decision d{};
    d.struct_size = sizeof(d);
    d.disposition = PLP_ACTIVE_ADMIT_RUN;
    d.suggested_work_permille = 1000;
    if (environment->memory_low) d.reason_flags |= PLP_ACTIVE_ADMIT_REASON_MEMORY;
    if (environment->thermal_status >= 3)
        d.reason_flags |= PLP_ACTIVE_ADMIT_REASON_THERMAL;
    if ((environment->observed_mask & PLP_ACTIVE_ENV_POWER) &&
        environment->power_save)
        d.reason_flags |= PLP_ACTIVE_ADMIT_REASON_POWER;

    /* Never block essential recovery/lifecycle operations; only provide an
     * advisory workload reduction. Caller must enforce at work boundaries. */
    if (request->importance == PLP_ACTIVE_WORK_CRITICAL) {
        if (d.reason_flags) {
            d.disposition = PLP_ACTIVE_ADMIT_REDUCE;
            d.suggested_work_permille = 500;
        }
    } else if (request->importance == PLP_ACTIVE_WORK_OPTIONAL) {
        if (environment->thermal_status >= 3 ||
            environment->memory_low ||
            ((environment->observed_mask & PLP_ACTIVE_ENV_POWER) &&
             environment->power_save)) {
            d.disposition = PLP_ACTIVE_ADMIT_DEFER;
            d.suggested_work_permille = 0;
        } else if (environment->thermal_status >= 2) {
            d.disposition = PLP_ACTIVE_ADMIT_REDUCE;
            d.suggested_work_permille = 500;
            d.reason_flags |= PLP_ACTIVE_ADMIT_REASON_THERMAL;
        }
    } else {
        if (environment->thermal_status >= 5 || environment->memory_low) {
            d.disposition = PLP_ACTIVE_ADMIT_DEFER;
            d.suggested_work_permille = 0;
        } else if (environment->thermal_status >= 3 ||
                   ((environment->observed_mask & PLP_ACTIVE_ENV_POWER) &&
                    environment->power_save)) {
            d.disposition = PLP_ACTIVE_ADMIT_REDUCE;
            d.suggested_work_permille = 500;
        }
    }
    *out = d;
    return PLF_OK;
}

extern "C" plf_status plp_active_sample_android(plp_active_sample* out) {
    if (!out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
#ifdef __ANDROID__
    plp_active_sample sample{};
    sample.struct_size=sizeof(sample);
    const long logical=sysconf(_SC_NPROCESSORS_ONLN);
    if (logical <= 0 || logical > 256) return PLF_NOT_FOUND;
    sample.cpu_logical_count=static_cast<uint32_t>(logical);
    timespec clock{}, cpu{};
    if (clock_gettime(CLOCK_MONOTONIC,&clock)!=0 ||
        clock_gettime(CLOCK_PROCESS_CPUTIME_ID,&cpu)!=0) return PLF_INTERNAL_ERROR;
    sample.monotonic_ns=static_cast<uint64_t>(clock.tv_sec)*1000000000ULL+
                        static_cast<uint64_t>(clock.tv_nsec);
    sample.process_cpu_ns=static_cast<uint64_t>(cpu.tv_sec)*1000000000ULL+
                           static_cast<uint64_t>(cpu.tv_nsec);
    sample.valid_mask|=PLP_ACTIVE_CPU;
    /* Android /proc/self/statm is not guaranteed readable on all OS builds.
     * Never promote missing or peak RSS to live RSS. */
    FILE* f=fopen("/proc/self/statm","r");
    if(f) {
        unsigned long long total=0,resident=0;
        if(fscanf(f,"%llu %llu",&total,&resident)==2) {
            const long page=sysconf(_SC_PAGESIZE);
            if(page>0 && resident <= UINT64_MAX/static_cast<uint64_t>(page)) {
                sample.process_rss_bytes=static_cast<uint64_t>(resident)*
                                         static_cast<uint64_t>(page);
                sample.valid_mask|=PLP_ACTIVE_MEMORY;
            }
        }
        fclose(f);
    }
    /* proc/self/io can be restricted by procfs permissions; never infer I/O
     * from elapsed time or bytes of the caller's workload. */
    FILE* io=fopen("/proc/self/io","r");
    if(io) {
        char line[160]{};
        char name[64]{};
        unsigned long long value=0;
        uint64_t rd=0, wr=0;
        bool has_read=false,has_write=false;
        while(fgets(line,sizeof(line),io)) {
            if(sscanf(line,"%63[^:]: %llu",name,&value)!=2) continue;
            if(strcmp(name,"read_bytes")==0){rd=value;has_read=true;}
            if(strcmp(name,"write_bytes")==0){wr=value;has_write=true;}
        }
        fclose(io);
        if(has_read && has_write) {
            sample.process_read_bytes=rd;
            sample.process_write_bytes=wr;
            sample.valid_mask|=PLP_ACTIVE_IO;
        }
    }
    *out=sample;
    return PLF_OK;
#else
    return PLF_NOT_FOUND;
#endif
}

extern "C" plf_status plp_active_compute(
    const plp_active_sample* before,
    const plp_active_sample* after,
    plp_active_observation* out) {
    if (!before || !after || !out ||
        before->struct_size != sizeof(*before) ||
        after->struct_size != sizeof(*after) ||
        out->struct_size != sizeof(*out) ||
        before->reserved || after->reserved ||
        before->valid_mask & ~(PLP_ACTIVE_CPU|PLP_ACTIVE_MEMORY|PLP_ACTIVE_IO|PLP_ACTIVE_LATENCY) ||
        after->valid_mask & ~(PLP_ACTIVE_CPU|PLP_ACTIVE_MEMORY|PLP_ACTIVE_IO|PLP_ACTIVE_LATENCY) ||
        before->monotonic_ns >= after->monotonic_ns ||
        before->cpu_logical_count != after->cpu_logical_count ||
        before->cpu_logical_count == 0 || before->cpu_logical_count > 256)
        return PLF_INVALID_ARGUMENT;

    const uint32_t both = before->valid_mask & after->valid_mask;
    if ((both & PLP_ACTIVE_CPU) && before->process_cpu_ns > after->process_cpu_ns)
        return PLF_INVALID_STATE;
    if ((both & PLP_ACTIVE_IO) &&
        (before->process_read_bytes > after->process_read_bytes ||
         before->process_write_bytes > after->process_write_bytes))
        return PLF_INVALID_STATE;
    if ((both & PLP_ACTIVE_LATENCY) && before->operation_count > after->operation_count)
        return PLF_INVALID_STATE;
    const uint64_t interval=after->monotonic_ns-before->monotonic_ns;
    plp_active_observation observed{};
    observed.struct_size=sizeof(observed);
    observed.interval_ns=interval;
    observed.cpu_source=PLP_ACTIVE_SOURCE_NONE;
    observed.io_source=PLP_ACTIVE_SOURCE_NONE;
    if (both & PLP_ACTIVE_CPU) {
        observed.observed_mask |= PLP_ACTIVE_CPU;
        observed.cpu_source=PLP_ACTIVE_SOURCE_PROCESS;
        observed.process_cpu_delta_ns=after->process_cpu_ns-before->process_cpu_ns;
        const uint64_t capacity=interval >
            UINT64_MAX / before->cpu_logical_count ? UINT64_MAX :
            interval*before->cpu_logical_count;
        const uint64_t denominator=capacity/1000ULL + (capacity%1000ULL != 0);
        observed.process_cpu_permille=observed.process_cpu_delta_ns>=capacity ? 1000U :
            static_cast<uint32_t>(observed.process_cpu_delta_ns/denominator);
    }
    if (both & PLP_ACTIVE_MEMORY) {
        observed.observed_mask|=PLP_ACTIVE_MEMORY;
        observed.process_rss_before=before->process_rss_bytes;
        observed.process_rss_after=after->process_rss_bytes;
        observed.process_rss_delta_abs=before->process_rss_bytes>after->process_rss_bytes ?
            before->process_rss_bytes-after->process_rss_bytes :
            after->process_rss_bytes-before->process_rss_bytes;
    }
    if (both & PLP_ACTIVE_IO) {
        observed.observed_mask|=PLP_ACTIVE_IO;
        observed.io_source=PLP_ACTIVE_SOURCE_PROCESS;
        observed.read_delta_bytes=after->process_read_bytes-before->process_read_bytes;
        observed.write_delta_bytes=after->process_write_bytes-before->process_write_bytes;
        /* Observed throughput is not a saturation or system-wide I/O pressure. */
    }
    if (both & PLP_ACTIVE_LATENCY) {
        observed.observed_mask|=PLP_ACTIVE_LATENCY;
        observed.operations=after->operation_count-before->operation_count;
    }
    if (observed.observed_mask == 0) return PLF_NOT_FOUND;
    *out=observed;
    return PLF_OK;
}
extern "C" plf_status plp_active_project_resource(
    const plp_active_observation* observed,
    const plp_resource_signal* original,
    plp_resource_signal* out) {
    if (!observed || !original || !out ||
        observed->struct_size!=sizeof(*observed) ||
        original->struct_size!=sizeof(*original) ||
        out->struct_size!=sizeof(*out) ||
        observed->observed_mask & ~(PLP_ACTIVE_CPU|PLP_ACTIVE_MEMORY|PLP_ACTIVE_IO|PLP_ACTIVE_LATENCY) ||
        !(observed->observed_mask & PLP_ACTIVE_CPU) ||
        observed->cpu_source != PLP_ACTIVE_SOURCE_PROCESS ||
        observed->process_cpu_permille > 1000 ||
        original->cpu_pressure > 1000 ||
        original->gpu_pressure > 1000 || original->io_pressure > 1000)
        return PLF_INVALID_ARGUMENT;
    /* Caller explicitly passes the workload window. No thermal/permissions change. */
    plp_resource_signal updated=*original;
    updated.cpu_pressure=observed->process_cpu_permille;
    *out=updated;
    return PLF_OK;
}
