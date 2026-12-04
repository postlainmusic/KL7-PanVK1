#ifndef POSTLAIN_DATA_FRAMEWORK_H
#define POSTLAIN_DATA_FRAMEWORK_H
/* Platform-neutral persistent snapshot transactions. The host owns durable
 * read/write/flush/atomic-replace adapters and must enforce OS file permissions.
 * No Framework API is authorized to read arbitrary user paths or cloud data.
 * Data are never automatically encrypted; caller must supply an approved
 * secure storage adapter for sensitive values and credentials.
 */
#include "framework/information/abi/postlain_information.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFD_ABI_MAJOR=1, PFD_ABI_MINOR=1,PFD_MAX_BLOB=1048576,
       PFD_MAX_KEYS=128,PFD_MAX_KEY=64,PFD_MAX_VALUE=4096 };
typedef struct pfd_store pfd_store;
typedef struct pfd_io {
    uint32_t struct_size,flags;
    void* user;
    /* Read one complete durable snapshot from an app-owned, scoped location.
     * NOT_FOUND signals no previous persisted state. */
    plf_status (*read)(void* user,uint8_t* dst,size_t cap,size_t* received);
    /* Must atomically replace the previous snapshot after durable storage.
     * Do not report OK before fsync/rename guarantees appropriate to OS. */
    plf_status (*atomic_replace)(void* user,const uint8_t* src,size_t size);
} pfd_io;
typedef struct pfd_config {
    uint32_t struct_size,schema_major,schema_minor,reserved;
    plf_string_view namespace_id; /* account/application scope, immutable */
    pfd_io io;
} pfd_config;
typedef struct pfd_record {
    uint32_t struct_size,reserved;
    plf_string_view key;
    const uint8_t* value;
    uint32_t value_size,reserved2;
} pfd_record;
typedef struct pfd_snapshot {
    uint32_t struct_size,record_count,schema_major,schema_minor;
    uint64_t revision;
    uint32_t dirty,reserved;
} pfd_snapshot;
typedef plf_status (*pfd_visit)(void*,const pfd_record*);
typedef plf_status (*pfd_migration)(void* user,
    uint32_t old_major,uint32_t old_minor,
    uint8_t* inout,size_t* size,size_t capacity);
typedef struct pfd_api_v1 {
    uint32_t struct_size,major,minor;
    plf_status (*create)(const pfd_config*,pfd_store**);
    plf_status (*destroy_checked)(pfd_store**);
    plf_status (*load)(pfd_store*);
    plf_status (*put)(pfd_store*,plf_string_view key,const uint8_t*,size_t);
    plf_status (*erase)(pfd_store*,plf_string_view);
    plf_status (*get)(pfd_store*,plf_string_view,uint8_t*,size_t,size_t*);
    plf_status (*commit)(pfd_store*);
    plf_status (*walk)(pfd_store*,pfd_visit,void*);
    plf_status (*snapshot)(pfd_store*,pfd_snapshot*);
    /* ABI 1.1: host-supplied deterministic schema migration hook.
     * Migration produces the target serialized snapshot in the caller buffer.
     * Imported bytes are validated by the existing strict load routine.
     * No automatic data loss or namespace privilege change. */
    plf_status (*migrate)(pfd_store*,pfd_migration,void* user);
} pfd_api_v1;
const pfd_api_v1* pfd_get_api(uint32_t major,uint32_t min_minor);
#ifdef __cplusplus
}
#endif
#endif
