#ifndef POSTLAIN_LIFECYCLE_PLAN_HPP
#define POSTLAIN_LIFECYCLE_PLAN_HPP

#include "contracts/modules/postlain_module.h"
#include <cstdint>
#include <string>
#include <vector>

namespace postlain::lifecycle {
struct Dependency {
    std::string module_id;
    plm_version minimum;
    bool optional;
};
struct Module {
    std::string module_id;
    plm_version version;
    uint64_t required_capabilities;
    std::vector<Dependency> dependencies;
};
struct Plan {
    plf_status status;
    std::vector<size_t> order;
};
/* Validation is all-or-nothing. Includes present, compatible optional deps.
 * Deterministic registration order for otherwise-unrelated modules. */
Plan resolve(const std::vector<Module>& modules, uint64_t capabilities);
} // namespace postlain::lifecycle
#endif
