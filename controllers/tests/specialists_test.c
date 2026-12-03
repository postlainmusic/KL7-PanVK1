#include "controllers/capability/postlain_capability.h"
#include "controllers/policy/postlain_policy.h"
#include "controllers/resource/postlain_resource.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "%s:%d: %s\n", __FILE__, __LINE__, #x); abort(); } } while (0)

int main(void) {
    plc_capability_result cap = {0};
    cap.struct_size = sizeof(cap);
    CHECK(plc_capability_evaluate(0x5, 0x1, &cap) == PLF_OK && cap.supported == 1 && cap.missing == 0);
    CHECK(plc_capability_evaluate(0x1, 0x3, &cap) == PLF_OK && cap.supported == 0 && cap.missing == 2);
    cap.struct_size = 0;
    CHECK(plc_capability_evaluate(0, 0, &cap) == PLF_INVALID_ARGUMENT);

    plc_policy_request req = {0};
    plc_policy_decision out = {0};
    req.struct_size = sizeof(req); out.struct_size = sizeof(out);
    req.safety_allowed = 1; req.default_enabled = 1;
    CHECK(plc_policy_choose(&req, &out) == PLF_OK && out.enabled == 1 && out.source == PLC_POLICY_DEFAULT);
    req.has_adaptive_choice = 1; req.adaptive_enabled = 0;
    CHECK(plc_policy_choose(&req, &out) == PLF_OK && out.enabled == 0 && out.source == PLC_POLICY_ADAPTIVE);
    req.has_user_choice = 1; req.user_enabled = 1;
    CHECK(plc_policy_choose(&req, &out) == PLF_OK && out.enabled == 1 && out.source == PLC_POLICY_USER);
    req.safety_allowed = 0;
    CHECK(plc_policy_choose(&req, &out) == PLF_OK && out.enabled == 0 && out.source == PLC_POLICY_SAFETY);
    req.safety_allowed = 1; req.user_enabled = 0;
    CHECK(plc_policy_choose(&req, &out) == PLF_OK && out.enabled == 0 && out.source == PLC_POLICY_USER);
    req.user_enabled = 2;
    CHECK(plc_policy_choose(&req, &out) == PLF_INVALID_ARGUMENT);
    req.user_enabled = 1;

    plc_resource_request workload = {0};
    plc_resource_decision result = {0};
    workload.struct_size = sizeof(workload); result.struct_size = sizeof(result);
    workload.policy = req;
    workload.available_capabilities = 0x3;
    workload.required_capabilities = 0x2;
    workload.foreground = 1;
    workload.keep_background = 1;
    CHECK(plc_resource_plan(&workload, &result) == PLF_OK);
    CHECK(result.eligible == PLC_RESOURCE_ELIGIBLE && result.priority == PLC_RESOURCE_FOREGROUND);
    CHECK(result.keep_background == 1 && result.policy_source == PLC_POLICY_USER);
    workload.foreground = 0;
    CHECK(plc_resource_plan(&workload, &result) == PLF_OK && result.priority == PLC_RESOURCE_BACKGROUND);
    workload.required_capabilities = 0x8;
    CHECK(plc_resource_plan(&workload, &result) == PLF_OK && result.eligible == 0 && result.missing_capabilities == 0x8);
    workload.required_capabilities = 0x2;
    workload.policy.safety_allowed = 0;
    CHECK(plc_resource_plan(&workload, &result) == PLF_OK && result.eligible == 0 && result.keep_background == 1);
    workload.struct_size = 1;
    CHECK(plc_resource_plan(&workload, &result) == PLF_INVALID_ARGUMENT);
    puts("capability/policy/resource specialist tests passed");
    return 0;
}
