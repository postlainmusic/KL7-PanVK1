#ifndef POSTLAIN_ECOSYSTEM_LOCAL_H
#define POSTLAIN_ECOSYSTEM_LOCAL_H
/* Local index, search, deterministic rule execution and explicit notices.
 * All values are caller-authorized, copied and bounded; no OS I/O. */
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFLX_ABI_MAJOR=1,PFLX_ABI_MINOR=1,PFLX_MAX_ITEMS=512,
       PFLX_MAX_TEXT=160,PFLX_MAX_RESULTS=64,PFLX_MAX_RULES=64,
       PFLX_MAX_NOTICES=128 };
typedef struct pflx_local pflx_local;
enum { PFLX_KIND_GAME=1,PFLX_KIND_VIDEO=2,PFLX_KIND_AUDIO=3,
       PFLX_KIND_DOCUMENT=4,PFLX_KIND_OTHER=5 };
typedef struct pflx_content {
 uint32_t struct_size,kind,flags,available;
 uint64_t id,provider,content_hash,revision;
 plf_string_view title,normalized_tags;
} pflx_content;
typedef struct pflx_search_query {
 uint32_t struct_size,kind_mask,limit,offset;
 plf_string_view term;
} pflx_search_query;
typedef struct pflx_search_result {
 uint32_t struct_size,kind;
 uint64_t id;
 uint32_t relevance,revision;
} pflx_search_result;
typedef struct pflx_rule {
 uint32_t struct_size,priority;
 uint64_t id,event_type,required_capability,action_code;
 uint32_t flags,limit;
} pflx_rule;
typedef struct pflx_rule_decision {
 uint32_t struct_size,source,explanation_code,action_code;
 uint64_t rule_id,event_type;
} pflx_rule_decision;
enum { PFLX_RULE_EXPLICIT=1,PFLX_RULE_DEFAULT=2 };
typedef struct pflx_notice {
 uint32_t struct_size,category,priority,flags;
 uint64_t id,source_id,eligible_ns,expiry_ns;
 plf_string_view key;
} pflx_notice;
typedef struct pflx_notice_out {
 uint32_t struct_size,category,priority,flags;
 uint64_t id,source_id,eligible_ns,expiry_ns;
 char key[PFE_MAX_KEY+1];
} pflx_notice_out;
typedef struct pflx_content_capability {
 uint32_t struct_size,format_id,provider_flags,privacy_flags;
 uint64_t provider_id,max_bytes;
 uint32_t supports_thumbnail,requires_explicit_consent;
} pflx_content_capability;
typedef struct pflx_accessible_result {
 uint32_t struct_size,kind,relevance,label_bytes;
 uint64_t id,revision;
 char accessible_label[PFLX_MAX_TEXT+1];
} pflx_accessible_result;
typedef struct pflx_stats {
 uint32_t struct_size,items,rules,notices;
 uint64_t catalog_revision,index_updates,rule_decisions,suppressed_notices;
} pflx_stats;
typedef struct pflx_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pflx_local**);
 plf_status (*destroy_checked)(pflx_local**);
 plf_status (*upsert)(pflx_local*,const pflx_content*);
 plf_status (*remove)(pflx_local*,uint64_t id);
 plf_status (*lookup)(pflx_local*,uint64_t id,pflx_content*);
 plf_status (*search)(pflx_local*,const pflx_search_query*,
                       pflx_search_result*,size_t,size_t*);
 plf_status (*register_rule)(pflx_local*,const pflx_rule*);
 plf_status (*rule_decide)(pflx_local*,uint64_t event_type,
    uint64_t actual_capabilities,pflx_rule_decision*);
 plf_status (*notice_schedule)(pflx_local*,const pflx_notice*);
 plf_status (*notice_cancel)(pflx_local*,uint64_t id);
 plf_status (*notice_next)(pflx_local*,uint64_t now_ns,pflx_notice_out*);
 plf_status (*stats)(pflx_local*,pflx_stats*);
 plf_status (*provider_register)(pflx_local*,const pflx_content_capability*);
 plf_status (*provider_get)(pflx_local*,uint64_t,pflx_content_capability*);
 plf_status (*accessible_search)(pflx_local*,const pflx_search_query*,
                                  pflx_accessible_result*,size_t,size_t*);
} pflx_api_v1;
const pflx_api_v1* pflx_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
