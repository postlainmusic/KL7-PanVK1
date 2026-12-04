#ifndef POSTLAIN_RESOURCE_FRAMEWORK_H
#define POSTLAIN_RESOURCE_FRAMEWORK_H

/* Bounded, caller-owned memory resource cache. A lease pins immutable bytes
 * until explicit release. Stale/unknown leases do not affect other buffers.
 * No background eviction, disk I/O, GPU allocation or OS memory probing.
 */
#include "foundation/abi/postlain_foundation.h"
#include "experience/composition/abi/postlain_composition.h"

#ifdef __cplusplus
extern "C" {
#endif
enum { PFR_ABI_MAJOR=1, PFR_ABI_MINOR=2, PFR_MAX_RESOURCES=256,
       PFR_MAX_LEASES=512 };
typedef struct pfr_cache pfr_cache;
typedef struct pfr_async_job pfr_async_job;
typedef struct pfr_provider {
    uint32_t struct_size,priority;
    uint64_t key,size_bytes;
    uint32_t chunk_bytes,reserved;
    void* user;
    /* Exact-sized reads; borrowed provider must outlive asynchronous jobs. */
    plf_status (*read)(void*,uint64_t offset,uint8_t* dst,size_t bytes);
} pfr_provider;
typedef struct pfr_resource_view {
    uint32_t struct_size, priority;
    uint64_t key, lease;
    const uint8_t* data; /* borrowed until matching lease release/destroy */
    uint64_t size_bytes;
} pfr_resource_view;
typedef struct pfr_cache_stats {
    uint32_t struct_size, max_resources, resource_count, live_leases;
    uint64_t memory_budget, owned_bytes, cache_hits, cache_misses;
    uint64_t evictions, rejected_operations;
} pfr_cache_stats;
typedef struct pfr_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(uint32_t max_resources,uint64_t memory_budget,pfr_cache**);
    plf_status (*destroy_checked)(pfr_cache**);
    plf_status (*put)(pfr_cache*,uint64_t key,const void* data,
                      uint64_t bytes,uint32_t priority);
    plf_status (*acquire)(pfr_cache*,uint64_t key,pfr_resource_view*);
    plf_status (*release)(pfr_cache*,uint64_t lease);
    plf_status (*remove)(pfr_cache*,uint64_t key);
    /* Reclaim to target bytes. Pinned resources cannot be evicted. */
    plf_status (*trim)(pfr_cache*,uint64_t target_bytes,
                       uint64_t* reclaimed_bytes);
    /* Reducing budget may fail without changing any state if leases prevent it. */
    plf_status (*budget_set)(pfr_cache*,uint64_t bytes);
    plf_status (*stats)(pfr_cache*,pfr_cache_stats*);
    /* ABI 1.1 append-only; no private thread or unapproved file access. */
    plf_status (*load)(pfr_cache*,const pfr_provider*);
    plf_status (*load_async)(pfr_cache*,plf_context*,const pfr_provider*,pfr_async_job**);
    plf_status (*job_poll)(pfr_async_job*,plf_task_state*,plf_status*);
    plf_status (*job_release)(pfr_async_job**);
    /* ABI 1.2: pixel/bitmap provider records supplied by app sources,
     * copied into Composition-owned texture/font CPU/GPU backend. */
    plf_status (*upload_texture)(pfr_cache*,pxc_runtime*,uint64_t key,
                                 uint64_t texture_id,uint32_t width,
                                 uint32_t height,uint32_t stride_bytes);
    plf_status (*upload_font)(pfr_cache*,pxc_runtime*,uint64_t key,
                              const pxc_bitmap_font* metadata);
} pfr_api_v1;
const pfr_api_v1* pfr_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
