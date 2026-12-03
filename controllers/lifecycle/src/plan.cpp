#include "controllers/lifecycle/include/postlain_lifecycle_plan.hpp"
#include "controllers/capability/postlain_capability.h"

#include <functional>
#include <unordered_map>
#include <utility>

namespace postlain::lifecycle {
Plan resolve(const std::vector<Module>& modules, uint64_t capabilities) {
    std::unordered_map<std::string, size_t> by_id;
    for (size_t i = 0; i < modules.size(); ++i) {
        if (!by_id.emplace(modules[i].module_id, i).second) return {PLF_ALREADY_EXISTS, {}};
        plc_capability_result check{};
        check.struct_size = sizeof(check);
        if (plc_capability_evaluate(capabilities, modules[i].required_capabilities, &check) != PLF_OK || !check.supported)
            return {PLF_INVALID_STATE, {}};
    }
    std::vector<std::vector<size_t>> edges(modules.size());
    for (size_t i = 0; i < modules.size(); ++i) {
        for (const auto& dep : modules[i].dependencies) {
            auto match = by_id.find(dep.module_id);
            if (match == by_id.end()) {
                if (dep.optional) continue;
                return {PLF_NOT_FOUND, {}};
            }
            const auto& target = modules[match->second];
            const bool compatible = target.version.major == dep.minimum.major &&
                                    target.version.minor >= dep.minimum.minor;
            if (!compatible) {
                if (dep.optional) continue;
                return {PLF_INVALID_STATE, {}};
            }
            edges[i].push_back(match->second);
        }
    }
    std::vector<unsigned char> marks(modules.size(), 0);
    std::vector<size_t> order;
    order.reserve(modules.size());
    std::function<bool(size_t)> visit = [&](size_t index) {
        if (marks[index] == 1) return false;
        if (marks[index] == 2) return true;
        marks[index] = 1;
        for (size_t dep : edges[index]) if (!visit(dep)) return false;
        marks[index] = 2;
        order.push_back(index);
        return true;
    };
    for (size_t i = 0; i < modules.size(); ++i) {
        if (!visit(i)) return {PLF_INVALID_STATE, {}};
    }
    return {PLF_OK, std::move(order)};
}
} // namespace postlain::lifecycle
