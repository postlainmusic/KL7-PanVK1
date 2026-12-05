#ifndef POSTLAIN_INTEGRATION_FRAMEWORK_H
#define POSTLAIN_INTEGRATION_FRAMEWORK_H
#include "framework/application/abi/postlain_application.h"
#ifdef __cplusplus
extern "C" {
#endif
enum { PFIX_ABI_MAJOR=1,PFIX_ABI_MINOR=1,PFIX_MAX_SERVICES=32 };
typedef struct pfix_gateway pfix_gateway;
typedef struct pfix_service {
 uint32_t struct_size,flags;
 uint64_t id,required_capabilities;
 void* user;
 plf_status (*invoke)(void*,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
} pfix_service;
typedef struct pfix_identity_contract {
    uint32_t struct_size,provider,flow,reserved;
    plf_string_view audience; /* copied by gateway */
    uint64_t required_capabilities;
} pfix_identity_contract;
enum { PFIX_IDENTITY_GOOGLE=1,PFIX_IDENTITY_FLOW_NATIVE_CREDENTIAL=1 };
typedef struct pfix_identity_result {
    uint32_t struct_size,state;
    uint64_t correlation_id;
    uint32_t reserved[2];
} pfix_identity_result;
enum { PFIX_IDENTITY_UNCONFIGURED=0,PFIX_IDENTITY_READY=1,
       PFIX_IDENTITY_UNAVAILABLE=2,PFIX_IDENTITY_RESTRICTED=3 };
typedef struct pfix_api_v1 {
 uint32_t struct_size,major,minor;
 plf_status (*create)(pfa_application*,pfix_gateway**);
 plf_status (*destroy_checked)(pfix_gateway**);
 plf_status (*register_service)(pfix_gateway*,const pfix_service*);
 plf_status (*unregister_service)(pfix_gateway*,uint64_t);
 plf_status (*invoke)(pfix_gateway*,uint64_t,const uint8_t*,size_t,uint8_t*,size_t,size_t*);
 plf_status (*identity_register)(pfix_gateway*,const pfix_identity_contract*);
 plf_status (*identity_state)(pfix_gateway*,pfix_identity_result*);
} pfix_api_v1;
const pfix_api_v1* pfix_get_api(uint32_t,uint32_t);
#ifdef __cplusplus
}
#endif
#endif
