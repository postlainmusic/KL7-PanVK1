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
/* Iterative, bounded-stack, deterministic O(V+E) average traversal.
 * Present compatible optional deps are included in activation ordering. */
Plan resolve(const std::vector<Module>& modules, uint64_t capabilities);
/* Validates/activates only the requested dependency closure.
 * Unrelated unavailable modules do not block a selected activation. */
Plan resolve_selected(const std::vector<Module>& modules, uint64_t capabilities,
                      size_t requested);
} // namespace postlain::lifecycle
#endif
