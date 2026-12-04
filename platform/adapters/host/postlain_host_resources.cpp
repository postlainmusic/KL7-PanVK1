#include "platform/adapters/host/postlain_host_resources.h"
#include <chrono>
#include <cstdint>
#if defined(_WIN32)
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#elif defined(__APPLE__)
#include <TargetConditionals.h>
#include <mach/mach.h>
#include <sys/sysctl.h>
#elif defined(__linux__) && !defined(__ANDROID__)
#include <cstdio>
#include <limits>
#endif

extern "C" plf_status plp_host_sample_resources(plp_host_resource_sample* out) {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    plp_host_resource_sample sample{};
    sample.struct_size=sizeof(sample);
#if defined(_WIN32)
    MEMORYSTATUSEX memory{};
    memory.dwLength=sizeof(memory);
    if(GlobalMemoryStatusEx(&memory) && memory.ullAvailPhys<=memory.ullTotalPhys) {
        sample.source=PLP_HOST_SOURCE_WINDOWS;
        sample.known_mask|=PLP_HOST_MEM_AVAILABLE|PLP_HOST_MEM_TOTAL;
        sample.available_memory_bytes=static_cast<uint64_t>(memory.ullAvailPhys);
        sample.physical_memory_bytes=static_cast<uint64_t>(memory.ullTotalPhys);
    }
    SYSTEM_POWER_STATUS power{};
    if(GetSystemPowerStatus(&power) && power.BatteryLifePercent<=100) {
        sample.source=PLP_HOST_SOURCE_WINDOWS;
        sample.known_mask|=PLP_HOST_BATTERY_PERCENT;
        sample.battery_percent_permille=
            static_cast<uint32_t>(power.BatteryLifePercent)*10U;
    }
#elif defined(__APPLE__)
    uint64_t physical=0;
    size_t physical_size=sizeof(physical);
    if(sysctlbyname("hw.memsize",&physical,&physical_size,nullptr,0)==0 &&
       physical_size==sizeof(physical) && physical) {
        sample.known_mask|=PLP_HOST_MEM_TOTAL;
        sample.physical_memory_bytes=physical;
        sample.source=PLP_HOST_SOURCE_MACH;
    }
    uint64_t page_size=0;
    size_t page_size_bytes=sizeof(page_size);
    if(sysctlbyname("hw.pagesize",&page_size,&page_size_bytes,nullptr,0)==0 &&
       page_size_bytes==sizeof(page_size) && page_size>0) {
        vm_statistics64_data_t memory{};
        mach_msg_type_number_t count=HOST_VM_INFO64_COUNT;
        const mach_port_t host=mach_host_self();
        const kern_return_t status=host_statistics64(
            host,HOST_VM_INFO64,reinterpret_cast<host_info64_t>(&memory),&count);
        (void)mach_port_deallocate(mach_task_self(),host);
        if(status==KERN_SUCCESS) {
            const uint64_t pages=static_cast<uint64_t>(memory.free_count)+
                                 static_cast<uint64_t>(memory.inactive_count);
            if(pages<=UINT64_MAX/page_size) {
                const uint64_t available=pages*page_size;
                if(!(sample.known_mask&PLP_HOST_MEM_TOTAL) ||
                   available<=sample.physical_memory_bytes) {
                    sample.available_memory_bytes=available;
                    sample.known_mask|=PLP_HOST_MEM_AVAILABLE;
                    sample.source=PLP_HOST_SOURCE_MACH;
                }
            }
        }
    }
#elif defined(__linux__) && !defined(__ANDROID__)
    /* procfs MemAvailable is an OS estimate of allocatable RAM, not a
     * measurement of this process' RSS or a memory pressure event. */
    std::FILE* mem=std::fopen("/proc/meminfo","r");
    if(mem) {
        char line[128]{};
        uint64_t available=0,total=0;
        while(std::fgets(line,sizeof(line),mem)) {
            unsigned long long kib=0;
            if(std::sscanf(line,"MemAvailable: %llu kB",&kib)==1) {
                if(kib<=UINT64_MAX/1024ULL)
                    available=static_cast<uint64_t>(kib)*1024ULL;
            } else if(std::sscanf(line,"MemTotal: %llu kB",&kib)==1) {
                if(kib<=UINT64_MAX/1024ULL)
                    total=static_cast<uint64_t>(kib)*1024ULL;
            }
        }
        (void)std::fclose(mem);
        if(total) {
            sample.physical_memory_bytes=total;
            sample.known_mask|=PLP_HOST_MEM_TOTAL;
            sample.source=PLP_HOST_SOURCE_PROCFS;
        }
        if(available && (!total || available<=total)) {
            sample.available_memory_bytes=available;
            sample.known_mask|=PLP_HOST_MEM_AVAILABLE;
            sample.source=PLP_HOST_SOURCE_PROCFS;
        }
    }
#endif
    if(!sample.known_mask)return PLF_NOT_FOUND;
    sample.observed_monotonic_ns=static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
          std::chrono::steady_clock::now().time_since_epoch()).count());
    *out=sample;
    return PLF_OK;
}
