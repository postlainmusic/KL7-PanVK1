#include "controllers/lifecycle/include/postlain_lifecycle_plan.hpp"
#include <cstdlib>
#define CHECK(x) do { if (!(x)) std::abort(); } while (0)
#include <cstdio>
#include <string>
#include <vector>
int main() {
    using postlain::lifecycle::Module;
    std::vector<Module> modules(10000);
    for (size_t i = 0; i < modules.size(); ++i) {
        modules[i].module_id = "m" + std::to_string(i);
        modules[i].version = {1, 0};
        modules[i].required_capabilities = 0;
        if (i) modules[i].dependencies.push_back(
            {"m" + std::to_string(i-1), {1,0}, false});
    }
    auto plan = postlain::lifecycle::resolve(modules, 0);
    CHECK(plan.status == PLF_OK && plan.order.size() == modules.size());
    for (size_t i = 0; i < modules.size(); ++i) CHECK(plan.order[i] == i);
    modules[0].dependencies.push_back({"m9999",{1,0},false});
    plan = postlain::lifecycle::resolve(modules, 0);
    CHECK(plan.status == PLF_INVALID_STATE);
    modules[0].dependencies.clear();
    modules.back().dependencies.push_back({"missing",{1,0},false});
    plan = postlain::lifecycle::resolve_selected(modules, 0, 0);
    CHECK(plan.status == PLF_OK && plan.order.size() == 1);
    plan = postlain::lifecycle::resolve(modules, 0);
    CHECK(plan.status == PLF_NOT_FOUND);
    std::puts("iterative graph stress/selection passed");
}
