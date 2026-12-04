#ifndef POSTLAIN_LOCALIZATION_FRAMEWORK_H
#define POSTLAIN_LOCALIZATION_FRAMEWORK_H
/* Offline locale registry and message lookup. UTF-8 is validated, but this
 * library does NOT render glyphs, perform BiDi or Unicode shaping.
 * Those functions require an integrated engine/font provider.
 */
#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFL_ABI_MAJOR=1,PFL_ABI_MINOR=0,PFL_MAX_LANGUAGES=32,
       PFL_MAX_MESSAGES=512,PFL_MAX_TEXT_BYTES=1024 };
typedef struct pfl_localizer pfl_localizer;
typedef struct pfl_message {
    uint32_t struct_size,flags;
    plf_string_view language,key,value;
} pfl_message;
typedef struct pfl_locale_info {
    uint32_t struct_size,rtl;
    plf_string_view tag; /* borrowed until destroy */
} pfl_locale_info;
typedef struct pfl_api_v1 {
    uint32_t struct_size,major,minor;
    plf_status (*create)(pfl_localizer**);
    plf_status (*destroy_checked)(pfl_localizer**);
    plf_status (*register_language)(pfl_localizer*,plf_string_view tag,uint32_t rtl);
    plf_status (*add)(pfl_localizer*,const pfl_message*);
    plf_status (*set_current)(pfl_localizer*,plf_string_view tag);
    plf_status (*lookup)(pfl_localizer*,plf_string_view key,char* out,
                          size_t capacity,size_t* required);
    plf_status (*locale)(pfl_localizer*,pfl_locale_info*);
} pfl_api_v1;
const pfl_api_v1* pfl_get_api(uint32_t major,uint32_t minimum_minor);
#ifdef __cplusplus
}
#endif
#endif
