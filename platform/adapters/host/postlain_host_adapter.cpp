#include "platform/adapters/host/postlain_host_adapter.h"
#include <cstdint>
#if defined(_WIN32)
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#elif defined(__APPLE__)
#include <TargetConditionals.h>
#include <sys/sysctl.h>
#elif defined(__ANDROID__) || defined(__linux__)
#include <unistd.h>
#endif

namespace {
plf_status probe_host(void*,plp_device_info* out) {
    return plp_host_device_info_current(out);
}
uint32_t host_kind() {
#if defined(__ANDROID__)
    return PLP_PLATFORM_ANDROID;
#elif defined(_WIN32)
    return PLP_PLATFORM_WINDOWS;
#elif defined(__APPLE__)
#if TARGET_OS_IPHONE
    return PLP_PLATFORM_IOS;
#else
    return PLP_PLATFORM_MACOS;
#endif
#elif defined(__linux__)
    return PLP_PLATFORM_LINUX;
#elif defined(__EMSCRIPTEN__)
    return PLP_PLATFORM_WEB;
#else
    return PLP_PLATFORM_UNKNOWN;
#endif
}
}
extern "C" plf_status plp_host_device_info_current(plp_device_info* out) {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    plp_device_info observed{};
    observed.struct_size=sizeof(observed);
    observed.platform=host_kind();
#if defined(_WIN32)
    SYSTEM_INFO system{};
    GetNativeSystemInfo(&system);
    observed.cpu_logical_count=system.dwNumberOfProcessors;
    MEMORYSTATUSEX memory{};
    memory.dwLength=sizeof(memory);
    if(GlobalMemoryStatusEx(&memory))
        observed.physical_memory_bytes=static_cast<uint64_t>(memory.ullTotalPhys);
#elif defined(__APPLE__)
    uint32_t cpus=0;
    size_t count_size=sizeof(cpus);
    if(sysctlbyname("hw.logicalcpu",&cpus,&count_size,nullptr,0)==0 &&
       count_size==sizeof(cpus))
        observed.cpu_logical_count=cpus;
    uint64_t bytes=0;
    size_t ram_size=sizeof(bytes);
    if(sysctlbyname("hw.memsize",&bytes,&ram_size,nullptr,0)==0 &&
       ram_size==sizeof(bytes))
        observed.physical_memory_bytes=bytes;
#elif defined(__ANDROID__) || defined(__linux__)
    const long cpu=sysconf(_SC_NPROCESSORS_ONLN);
    if(cpu>0 && static_cast<uint64_t>(cpu)<=UINT32_MAX)
        observed.cpu_logical_count=static_cast<uint32_t>(cpu);
    const long pages=sysconf(_SC_PHYS_PAGES);
    const long page_size=sysconf(_SC_PAGESIZE);
    if(pages>0 && page_size>0 &&
       static_cast<uint64_t>(pages)<=UINT64_MAX/static_cast<uint64_t>(page_size))
        observed.physical_memory_bytes=
            static_cast<uint64_t>(pages)*static_cast<uint64_t>(page_size);
#endif
    if(observed.platform==PLP_PLATFORM_UNKNOWN)return PLF_NOT_FOUND;
    *out=observed;
    return PLF_OK;
}
extern "C" plf_status plp_host_adapter_make(plp_adapter_v1* out) {
    if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
    const uint32_t kind=host_kind();
    if(kind==PLP_PLATFORM_UNKNOWN)return PLF_NOT_FOUND;
    plp_adapter_v1 adapter{};
    adapter.struct_size=sizeof(adapter);
    adapter.major=PLP_ADAPTER_MAJOR;
    adapter.minor=PLP_ADAPTER_MINOR;
    adapter.platform=kind;
    adapter.device_info=probe_host;
    /* No fake capability snapshot, permission observations or GPU driver. */
    adapter.capabilities=nullptr;
    *out=adapter;
    return PLF_OK;
}
