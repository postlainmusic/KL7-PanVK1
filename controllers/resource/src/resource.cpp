#include "controllers/resource/postlain_resource.h"

extern "C" plf_status plc_resource_plan(const plc_resource_request* request,
                                         plc_resource_decision* decision) {
    if (!request || !decision || request->struct_size != sizeof(plc_resource_request) ||
        decision->struct_size != sizeof(plc_resource_decision) ||
        request->foreground > 1 || request->keep_background > 1) return PLF_INVALID_ARGUMENT;
    plc_capability_result capability{};
    capability.struct_size = sizeof(capability);
    auto status = plc_capability_evaluate(request->available_capabilities,
                                          request->required_capabilities, &capability);
    if (status != PLF_OK) return status;
    plc_policy_decision policy{};
    policy.struct_size = sizeof(policy);
    status = plc_policy_choose(&request->policy, &policy);
    if (status != PLF_OK) return status;
    decision->eligible = (capability.supported && policy.enabled) ? PLC_RESOURCE_ELIGIBLE : PLC_RESOURCE_INELIGIBLE;
    decision->priority = decision->eligible ? (request->foreground ? PLC_RESOURCE_FOREGROUND : PLC_RESOURCE_BACKGROUND) : 0;
    decision->policy_source = policy.source;
    decision->missing_capabilities = capability.missing;
    // This hint applies independently of eligibility for the current workload.
    // No code here terminates, suspends or downgrades another user's workload.
    decision->keep_background = request->keep_background;
    return PLF_OK;
}
