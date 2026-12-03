#include "controllers/master/postlain_controller.h"
#include "controllers/lifecycle/include/postlain_lifecycle_plan.hpp"

#include <algorithm>
#include <cstring>
#include <memory>
#include <new>
#include <string>
#include <utility>
#include <vector>

namespace {
bool valid(plf_string_view s) noexcept { return s.size == 0 || s.data != nullptr; }
std::string copy(plf_string_view s) { return s.size ? std::string(s.data, s.size) : std::string(); }
struct Registered {
    postlain::lifecycle::Module metadata;
    plm_callback initialize;
    plm_callback start;
    plm_callback stop;
    plm_callback shutdown;
    void* user;
    plm_module_state state = PLM_REGISTERED;
};
plf_status call(plm_callback callback, void* user, plf_context* foundation) noexcept {
    if (!callback) return PLF_OK;
    try { return callback(user, foundation); }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
} // namespace

struct plc_controller {
    uint64_t capabilities = 0;
    const plf_api_v1* foundation_api = nullptr;
    plf_context* foundation = nullptr;
    std::vector<Registered> modules;
    std::vector<size_t> active_order;
};

namespace {
plf_status create(uint64_t capabilities, plc_controller** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    const auto* foundation = plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR);
    if (!foundation || foundation->struct_size < sizeof(plf_api_v1)) return PLF_INVALID_STATE;
    try {
        auto controller = std::make_unique<plc_controller>();
        controller->capabilities = capabilities;
        controller->foundation_api = foundation;
        auto status = foundation->context_create(&controller->foundation);
        if (status != PLF_OK) return status;
        *out = controller.release();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status stop_all(plc_controller* controller) noexcept {
    if (!controller) return PLF_INVALID_ARGUMENT;
    // Caller must serialize all controller operations and child callback lifetimes.
    const plf_status idle = controller->foundation_api->task_wait_idle(controller->foundation);
    if (idle != PLF_OK) return idle;
    plf_status result = PLF_OK;
    for (auto it = controller->active_order.rbegin(); it != controller->active_order.rend(); ++it) {
        auto& module = controller->modules[*it];
        auto status = call(module.stop, module.user, controller->foundation);
        if (result == PLF_OK && status != PLF_OK) result = status;
        // A stop callback may schedule final work on Foundation before cleanup.
        status = controller->foundation_api->task_wait_idle(controller->foundation);
        if (result == PLF_OK && status != PLF_OK) result = status;
        status = call(module.shutdown, module.user, controller->foundation);
        if (result == PLF_OK && status != PLF_OK) result = status;
        module.state = PLM_REGISTERED;
    }
    controller->active_order.clear();
    return result;
}
void destroy(plc_controller* controller) noexcept {
    if (!controller) return;
    (void)stop_all(controller);
    controller->foundation_api->context_destroy(controller->foundation);
    delete controller;
}
plf_status register_module(plc_controller* controller, const plm_module_descriptor* input) noexcept {
    if (!controller || !input || input->struct_size != sizeof(plm_module_descriptor) ||
        input->contract_major != PLM_CONTRACT_MAJOR || input->contract_minor > PLM_CONTRACT_MINOR ||
        !valid(input->module_id) || !input->module_id.size ||
        (input->dependency_count && !input->dependencies)) return PLF_INVALID_ARGUMENT;
    if (!controller->active_order.empty()) return PLF_INVALID_STATE;
    try {
        Registered module{};
        module.metadata.module_id = copy(input->module_id);
        module.metadata.version = input->module_version;
        module.metadata.required_capabilities = input->required_capabilities;
        module.metadata.dependencies.reserve(input->dependency_count);
        for (size_t i = 0; i < input->dependency_count; ++i) {
            const auto& dep = input->dependencies[i];
            if (!valid(dep.module_id) || dep.module_id.size == 0) return PLF_INVALID_ARGUMENT;
            module.metadata.dependencies.push_back({copy(dep.module_id), dep.minimum, dep.optional != 0});
        }
        for (const auto& previous : controller->modules)
            if (previous.metadata.module_id == module.metadata.module_id) return PLF_ALREADY_EXISTS;
        module.initialize = input->initialize;
        module.start = input->start;
        module.stop = input->stop;
        module.shutdown = input->shutdown;
        module.user = input->user;
        controller->modules.push_back(std::move(module));
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status activate_all(plc_controller* controller) noexcept {
    if (!controller) return PLF_INVALID_ARGUMENT;
    if (!controller->active_order.empty()) return PLF_INVALID_STATE;
    try {
        std::vector<postlain::lifecycle::Module> metadata;
        metadata.reserve(controller->modules.size());
        for (const auto& module : controller->modules) metadata.push_back(module.metadata);
        auto plan = postlain::lifecycle::resolve(metadata, controller->capabilities);
        if (plan.status != PLF_OK) return plan.status;
        controller->active_order.reserve(plan.order.size());
        for (size_t index : plan.order) {
            auto& module = controller->modules[index];
            auto status = call(module.initialize, module.user, controller->foundation);
            if (status == PLF_OK) {
                status = call(module.start, module.user, controller->foundation);
            }
            if (status != PLF_OK) {
                (void)controller->foundation_api->task_wait_idle(controller->foundation);
                (void)call(module.shutdown, module.user, controller->foundation);
            }
            if (status != PLF_OK) {
                module.state = PLM_FAILED;
                (void)stop_all(controller); // rollback successfully activated modules
                return status;
            }
            module.state = PLM_ACTIVE;
            controller->active_order.push_back(index);
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) {
        (void)stop_all(controller);
        return PLF_OUT_OF_MEMORY;
    } catch (...) {
        (void)stop_all(controller);
        return PLF_INTERNAL_ERROR;
    }
}
plf_status get_state(plc_controller* controller, plf_string_view module_id, plm_module_state* out) noexcept {
    if (!controller || !out || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    try {
        const auto key = copy(module_id);
        for (const auto& module : controller->modules) if (module.metadata.module_id == key) {
            *out = module.state;
            return PLF_OK;
        }
        return PLF_NOT_FOUND;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
size_t registered_count(plc_controller* controller) noexcept { return controller ? controller->modules.size() : 0; }
const plc_api_v1 API = {static_cast<uint32_t>(sizeof(plc_api_v1)), PLC_ABI_MAJOR, PLC_ABI_MINOR,
    create, destroy, register_module, activate_all, stop_all, get_state, registered_count};
} // namespace
extern "C" const plc_api_v1* plc_get_api(uint32_t major, uint32_t minimum_minor) {
    return major == PLC_ABI_MAJOR && minimum_minor <= PLC_ABI_MINOR ? &API : nullptr;
}
