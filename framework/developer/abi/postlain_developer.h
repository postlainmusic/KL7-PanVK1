#ifndef POSTLAIN_DEVELOPER_FRAMEWORK_H
#define POSTLAIN_DEVELOPER_FRAMEWORK_H
/* Native framework authoring, measured performance and source consumer.
 * No test runs or ABI qualification are claimed by this interface itself.
 * Host monotonic clock readings and sampled frame data are explicit.
 */
#include "framework/application/abi/postlain_application.h"
#include "framework/ui/abi/postlain_ui.h"
#include "framework/accessibility/abi/postlain_accessibility.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFDV_ABI_MAJOR=1,PFDV_ABI_MINOR=0,PFDV_MAX_SAMPLES=256,
       PFDV_MAX_BUILDERS=256 };
typedef struct pfdv_metrics pfdv_metrics;
typedef struct pfdv_builder pfdv_builder;
typedef struct pfdv_sample {
 uint32_t struct_size,subsystem,flags,reserved;
 uint64_t started_ns,completed_ns,owned_bytes;
} pfdv_sample;
typedef struct pfdv_stats {
 uint32_t struct_size,samples,failed_samples,reserved;
 uint64_t minimum_ns,p50_ns,p95_ns,p99_ns,maximum_ns;
 uint64_t owned_bytes_peak,sequence;
} pfdv_stats;
typedef struct pfdv_accessibility_gate {
 uint32_t struct_size,required_nodes,focusable_nodes,min_name_bytes;
 uint32_t contrast_required,reduce_motion_required,observed_nodes;
 uint32_t passed,failed,unmeasured;
} pfdv_accessibility_gate;
typedef struct pfdv_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*metrics_create)(pfdv_metrics**);
 plf_status (*metrics_destroy)(pfdv_metrics**);
 plf_status (*sample)(pfdv_metrics*,const pfdv_sample*);
 plf_status (*metrics_snapshot)(pfdv_metrics*,pfdv_stats*);
 plf_status (*builder_create)(pfdv_builder**);
 plf_status (*builder_destroy)(pfdv_builder**);
 plf_status (*builder_add)(pfdv_builder*,const pfu_element*);
 plf_status (*builder_apply)(pfdv_builder*,pfu_session*);
 plf_status (*builder_clear)(pfdv_builder*);
 plf_status (*accessibility_check)(pfu_session* ui,
      const uint64_t* keys,uint32_t count,const pfa11y_policy* policy,
      pfdv_accessibility_gate* out);
} pfdv_api_v1;
const pfdv_api_v1* pfdv_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
