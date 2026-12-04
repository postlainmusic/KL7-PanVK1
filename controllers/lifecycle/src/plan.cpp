#include "controllers/lifecycle/include/postlain_lifecycle_plan.hpp"
#include "controllers/capability/postlain_capability.h"

#include <unordered_map>
#include <utility>

namespace postlain::lifecycle {
namespace {
Plan resolve_impl(const std::vector<Module>& modules, uint64_t capabilities,
                  size_t selected) {
    const size_t n = modules.size();
    if (selected != n && selected >= n) return {PLF_INVALID_ARGUMENT, {}};
    std::unordered_map<std::string, size_t> by_id;
    by_id.reserve(n);
    for (size_t i = 0; i < n; ++i) {
        if (!by_id.emplace(modules[i].module_id, i).second)
            return {PLF_ALREADY_EXISTS, {}};
    }
    std::vector<std::vector<size_t>> edges(n);
    std::vector<unsigned char> included(n, selected == n ? 1 : 0);
    if (selected != n) {
        included[selected] = 1;
        std::vector<size_t> pending{selected};
        while (!pending.empty()) {
            const size_t i = pending.back();
            pending.pop_back();
            for (const auto& dep : modules[i].dependencies) {
                const auto match = by_id.find(dep.module_id);
                if (match == by_id.end()) {
                    if (dep.optional) continue;
                    return {PLF_NOT_FOUND, {}};
                }
                const auto& target = modules[match->second];
                if (target.version.major != dep.minimum.major ||
                    target.version.minor < dep.minimum.minor) {
                    if (dep.optional) continue;
                    return {PLF_INVALID_STATE, {}};
                }
                if (dep.optional && (target.required_capabilities & capabilities) !=
                                    target.required_capabilities) continue;
                edges[i].push_back(match->second);
                if (!included[match->second]) {
                    included[match->second] = 1;
                    pending.push_back(match->second);
                }
            }
        }
    }
    for (size_t i = 0; i < n; ++i) {
        if (!included[i]) continue;
        plc_capability_result check{sizeof(plc_capability_result), 0, 0, 0, 0};
        if (plc_capability_evaluate(capabilities, modules[i].required_capabilities, &check) != PLF_OK ||
            !check.supported) return {PLF_INVALID_STATE, {}};
        if (selected != n) continue; // Selected closure was already validated.
        edges[i].reserve(modules[i].dependencies.size());
        for (const auto& dep : modules[i].dependencies) {
            const auto match = by_id.find(dep.module_id);
            if (match == by_id.end()) {
                if (dep.optional) continue;
                return {PLF_NOT_FOUND, {}};
            }
            const auto& target = modules[match->second];
            if (target.version.major != dep.minimum.major ||
                target.version.minor < dep.minimum.minor) {
                if (dep.optional) continue;
                return {PLF_INVALID_STATE, {}};
            }
            if (dep.optional && (target.required_capabilities & capabilities) !=
                                target.required_capabilities) continue;
            edges[i].push_back(match->second);
        }
    }
    std::vector<unsigned char> marks(n, 0);
    std::vector<size_t> order;
    order.reserve(n);
    std::vector<std::pair<size_t, size_t>> stack;
    stack.reserve(n);
    for (size_t root = 0; root < n; ++root) {
        if (!included[root] || marks[root]) continue;
        marks[root] = 1;
        stack.emplace_back(root, 0);
        while (!stack.empty()) {
            auto& frame = stack.back();
            const size_t node = frame.first;
            if (frame.second == edges[node].size()) {
                marks[node] = 2;
                order.push_back(node);
                stack.pop_back();
                continue;
            }
            const size_t dep = edges[node][frame.second++];
            if (marks[dep] == 1) return {PLF_INVALID_STATE, {}};
            if (marks[dep] == 0) {
                marks[dep] = 1;
                stack.emplace_back(dep, 0);
            }
        }
    }
    return {PLF_OK, std::move(order)};
}
} // namespace

Plan resolve(const std::vector<Module>& modules, uint64_t capabilities) {
    return resolve_impl(modules, capabilities, modules.size());
}
Plan resolve_selected(const std::vector<Module>& modules, uint64_t capabilities, size_t requested) {
    return resolve_impl(modules, capabilities, requested);
}
} // namespace postlain::lifecycle
