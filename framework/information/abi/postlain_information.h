#ifndef POSTLAIN_INFORMATION_FRAMEWORK_H
#define POSTLAIN_INFORMATION_FRAMEWORK_H

/* Application-owned, in-memory typed/revisioned state. Not an EE per-frame
 * state replacement, not a persistence engine or encrypted secure storage.
 * C99 ABI, bounded entries/patches and no per-operation allocation.
 * Caller serializes destruction; reentrant callbacks are rejected.
 */
#include "foundation/abi/postlain_foundation.h"

#ifdef __cplusplus
extern "C" {
#endif
enum { PFI_ABI_MAJOR=1, PFI_ABI_MINOR=2, PFI_MAX_ENTRIES=1024,
       PFI_MAX_KEY_BYTES=96, PFI_MAX_PATCHES=64, PFI_MAX_SUBSCRIPTIONS=16 };
typedef struct pfi_store pfi_store;
typedef uint32_t pfi_value_kind;
enum { PFI_BOOL=1, PFI_I64=2, PFI_F64=3 };
typedef struct pfi_value {
    uint32_t struct_size, kind;
    union { uint64_t boolean; int64_t i64; double f64; } data;
} pfi_value;
typedef struct pfi_entry {
    uint32_t struct_size, reserved;
    plf_string_view key; /* caller key on get; borrowed record key on enumerate */
    uint64_t revision;
    pfi_value value;
} pfi_entry;
typedef struct pfi_patch {
    uint32_t struct_size, erase;
    plf_string_view key;
    uint64_t expected_revision; /* 0 create-only, UINT64_MAX unconditional */
    pfi_value value;            /* ignored when erase != 0 */
} pfi_patch;
typedef struct pfi_snapshot {
    uint32_t struct_size, capacity, used, subscriptions;
    uint64_t revision, committed_batches, rejected_batches;
} pfi_snapshot;
typedef void (*pfi_change_handler)(void* user,uint64_t revision,
                                    plf_string_view key,uint32_t erased);
typedef plf_status (*pfi_entry_visitor)(void* user,const pfi_entry* entry);

typedef struct pfi_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*create)(uint32_t capacity,pfi_store**);
    plf_status (*destroy_checked)(pfi_store**);
    plf_status (*get)(pfi_store*,plf_string_view,pfi_entry*);
    plf_status (*apply)(pfi_store*,const pfi_patch*,uint32_t count,
                         uint64_t* committed_revision);
    plf_status (*subscribe)(pfi_store*,pfi_change_handler,void*,uint64_t*);
    plf_status (*unsubscribe)(pfi_store*,uint64_t);
    plf_status (*enumerate)(pfi_store*,pfi_entry_visitor,void*);
    plf_status (*snapshot)(pfi_store*,pfi_snapshot*);
    /* ABI 1.1: host-owned byte buffer, snapshot import/export validates
     * all records before changing state; NOT encrypted or durable by itself. */
    plf_status (*export_snapshot)(pfi_store*,uint8_t*,size_t capacity,size_t* required);
    plf_status (*import_snapshot)(pfi_store*,const uint8_t*,size_t bytes);
    /* ABI 1.2: synchronize multiple caller threads through an explicit
     * revisioned snapshot callback, no hidden threads or worker ownership. */
    plf_status (*read_revision)(pfi_store*,uint64_t*);
} pfi_api_v1;
const pfi_api_v1* pfi_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
