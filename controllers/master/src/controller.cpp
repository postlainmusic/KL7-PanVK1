#include "controllers/master/postlain_controller.h"
#include "controllers/lifecycle/include/postlain_lifecycle_plan.hpp"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstddef>
#include <cstring>
#include <memory>
#include <new>
#include <string>
#include <string_view>
#include <unordered_map>
#include <utility>
#include <vector>

namespace {
bool valid(plf_string_view s) noexcept { return s.size == 0 || s.data != nullptr; }
std::string_view view(plf_string_view s) noexcept { return s.size ? std::string_view(s.data, s.size) : std::string_view(); }
std::string copy(plf_string_view s) { return s.size ? std::string(s.data, s.size) : std::string(); }
struct StringHash {
    using is_transparent = void;
    size_t operator()(std::string_view v) const noexcept { return std::hash<std::string_view>{}(v); }
};
struct Registered {
    plm_callback initialize = nullptr;
    plm_callback start = nullptr;
    plm_callback stop = nullptr;
    plm_callback shutdown = nullptr;
    plm_callback suspend = nullptr;
    plm_callback resume = nullptr;
    void* user = nullptr;
    plm_module_state state = PLM_REGISTERED;
    bool pending_cleanup = false;
    bool stop_completed = false; /* successful stop must never be invoked twice on cleanup retry */
};
} // namespace

struct plc_controller {
    /* Nonblocking operation admission. No mutex or Controller worker: callers
     * racing against callbacks or another public operation fail fast instead
     * of accessing mutable vectors/maps concurrently. Pointer ownership
     * during destruction remains the caller's responsibility. */
    std::atomic_flag operation_gate = ATOMIC_FLAG_INIT;
    std::atomic<size_t> registered_count_snapshot{0};
    uint64_t capabilities = 0;
    uint64_t generation = 0;
    size_t total_dependencies = 0;
    const plf_api_v1* foundation_api = nullptr;
    plf_context* foundation = nullptr;
    std::vector<postlain::lifecycle::Module> metadata;
    std::vector<Registered> modules;
    std::unordered_map<std::string, size_t, StringHash, std::equal_to<>> by_id;
    std::vector<size_t> active_order;
    /* Lazy registry-generation-stable reverse required dependency index. */
    std::vector<std::vector<size_t>> required_dependents;
    bool dependents_cached = false;
    plc_capability_snapshot last_capability_snapshot{};
    bool has_capability_snapshot = false;
    postlain::lifecycle::Plan cached_plan{PLF_INVALID_STATE, {}};
    bool cached = false;
    std::atomic<uint32_t> callback_active{0};
    bool has_observation = false;
    bool adaptive_enabled = true;
    bool has_applied_budget = false;
    uint64_t last_observation_generation = 0;
    uint64_t last_observation_tick = 0;
    plc_controller_observation last_observation{};
    uint64_t last_adaptive_transition_tick = 0;
    uint32_t last_smoothed_pressure = 0;
    uint32_t last_worker_limit = 1;
    uint32_t last_max_pending = PLF_MAX_PENDING_TASKS;
    plc_controller_adaptation last_adaptation{};
};

namespace {
plf_status invoke(plc_controller* c, plm_callback callback, void* user) noexcept {
    if (!callback) return PLF_OK;
    c->callback_active.fetch_add(1, std::memory_order_relaxed);
    plf_status status = PLF_OK;
    try { status = callback(user, c->foundation); }
    catch (...) { status = PLF_INTERNAL_ERROR; }
    c->callback_active.fetch_sub(1, std::memory_order_relaxed);
    return status;
}
plf_status create(uint64_t capabilities, plc_controller** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    const auto* foundation = plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR);
    if (!foundation || foundation->struct_size < sizeof(plf_api_v1)) return PLF_INVALID_STATE;
    try {
        auto c = std::make_unique<plc_controller>();
        c->capabilities = capabilities;
        c->foundation_api = foundation;
        const plf_context_options options{sizeof(plf_context_options), PLF_MAX_WORKERS,
                                          PLF_MAX_PENDING_TASKS, PLF_MAX_TRACKED_TASKS};
        const auto status = foundation->context_create_ex(&options, &c->foundation);
        if (status != PLF_OK) return status;
        /* Foundation allocates workers lazily. Start at one eligible worker.
         * Static configuration does not create a Controller scheduling thread. */
        const plf_runtime_policy policy{sizeof(plf_runtime_policy), 1, 750, 750,
                                        PLF_MAX_PENDING_TASKS, PLF_MAX_TRACKED_TASKS, 0, 0};
        const auto applied = foundation->runtime_policy_apply(c->foundation, &policy);
        if (applied != PLF_OK) {
            foundation->context_destroy(c->foundation);
            return applied;
        }
        *out = c.release();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status wait_idle(plc_controller* c, bool bounded, uint32_t timeout_ms) noexcept {
    return bounded ? c->foundation_api->task_wait_idle_for(c->foundation, timeout_ms) :
                     c->foundation_api->task_wait_idle(c->foundation);
}
bool has_pending_cleanup(const plc_controller* c) noexcept {
    for (const auto& module : c->modules)
        if (module.pending_cleanup) return true;
    return false;
}
plf_status ensure_required_dependents(plc_controller* c) noexcept {
    if (c->dependents_cached) return PLF_OK;
    try {
        std::vector<std::vector<size_t>> next(c->metadata.size());
        for (size_t i = 0; i < c->metadata.size(); ++i) {
            for (const auto& dep : c->metadata[i].dependencies) {
                if (dep.optional) continue;
                const auto found = c->by_id.find(std::string_view(dep.module_id));
                if (found == c->by_id.end()) continue;
                const auto& target = c->metadata[found->second];
                if (target.version.major == dep.minimum.major &&
                    target.version.minor >= dep.minimum.minor)
                    next[found->second].push_back(i);
            }
        }
        c->required_dependents.swap(next);
        c->dependents_cached = true;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status stop_all_impl(plc_controller* c, bool bounded, uint32_t timeout_ms) noexcept {
    if (!c) return PLF_INVALID_ARGUMENT;
    if (c->callback_active) return PLF_INVALID_STATE;
    const auto deadline = std::chrono::steady_clock::now() +
                          std::chrono::milliseconds(timeout_ms);
    auto wait = [&]() noexcept {
        if (!bounded) return wait_idle(c, false, 0);
        const auto now = std::chrono::steady_clock::now();
        const auto remaining = now >= deadline ? 0U :
            static_cast<uint32_t>(std::chrono::duration_cast<std::chrono::milliseconds>(
                deadline - now).count());
        return wait_idle(c, true, remaining);
    };
    plf_status status = wait();
    if (status != PLF_OK) return status;
    /* Failed initialization may own resources even if never entered active_order.
     * Quiesce and dispose of these before stopping their prerequisites. */
    for (size_t index = 0; index < c->modules.size(); ++index) {
        auto& failed = c->modules[index];
        if (!failed.pending_cleanup) continue;
        status = invoke(c, failed.shutdown, failed.user);
        if (status != PLF_OK) return status; // Retain handle, retry cleanup later.
        failed.pending_cleanup = false;
        failed.stop_completed = false;
        /* A failed active-module shutdown already invoked stop; never stop it
         * a second time after a successful retry of shutdown. */
        const auto it = std::find(c->active_order.begin(), c->active_order.end(), index);
        if (it != c->active_order.end()) c->active_order.erase(it);
        failed.state = PLM_REGISTERED;
    }
    while (!c->active_order.empty()) {
        const size_t index = c->active_order.back();
        auto& m = c->modules[index];
        if (!m.stop_completed) {
            status = invoke(c, m.stop, m.user);
            if (status != PLF_OK) return status; /* Never shutdown a module whose stop failed. */
            m.stop_completed = true;
        }
        status = wait();
        if (status != PLF_OK) return status; /* Stop succeeded; retry only the wait. */
        status = invoke(c, m.shutdown, m.user);
        if (status != PLF_OK) {
            m.pending_cleanup = true;
            m.state = PLM_FAILED;
            return status;
        }
        m.state = PLM_REGISTERED;
        m.stop_completed = false;
        c->active_order.pop_back();
    }
    return PLF_OK;
}
plf_status stop_all(plc_controller* c) noexcept { return stop_all_impl(c, false, 0); }
plf_status stop_all_for(plc_controller* c, uint32_t timeout_ms) noexcept {
    return stop_all_impl(c, true, timeout_ms);
}
void destroy(plc_controller* c) noexcept {
    if (!c || c->operation_gate.test_and_set(std::memory_order_acquire)) return;
    if (c->callback_active) {
        c->operation_gate.clear(std::memory_order_release);
        return;
    }
    const auto status = stop_all(c); // Legacy destructor remains blocking for ABI compatibility.
    if (status != PLF_OK || !c->active_order.empty() || has_pending_cleanup(c)) {
        c->operation_gate.clear(std::memory_order_release); // Failed teardown remains retryable.
        return;
    }
    c->foundation_api->context_destroy(c->foundation);
    delete c; // Gate is intentionally not touched after freeing this instance.
}
plf_status destroy_checked(plc_controller** handle, uint32_t timeout_ms) noexcept {
    if (!handle || !*handle) return PLF_INVALID_ARGUMENT;
    plc_controller* c = *handle;
    if (c->callback_active) return PLF_INVALID_STATE;
    const auto deadline = std::chrono::steady_clock::now() +
                          std::chrono::milliseconds(timeout_ms);
    const auto status = stop_all_for(c, timeout_ms);
    if (status != PLF_OK || !c->active_order.empty() || has_pending_cleanup(c))
        return status == PLF_OK ? static_cast<plf_status>(PLF_INVALID_STATE) : status;
    const auto now = std::chrono::steady_clock::now();
    const auto remaining = now >= deadline ? 0U :
        static_cast<uint32_t>(std::chrono::duration_cast<std::chrono::milliseconds>(
            deadline - now).count());
    const auto idle = wait_idle(c, true, remaining);
    if (idle != PLF_OK) return idle;
    c->foundation_api->context_destroy(c->foundation);
    delete c;
    *handle = nullptr;
    return status;
}
plf_status register_module(plc_controller* c, const plm_module_descriptor* input) noexcept {
    if (!c || !input ||
        (input->struct_size != sizeof(plm_module_descriptor) &&
         !(input->struct_size == offsetof(plm_module_descriptor, suspend) &&
           input->contract_minor == 0)) ||
        input->contract_major != PLM_CONTRACT_MAJOR || input->contract_minor > PLM_CONTRACT_MINOR ||
        !valid(input->module_id) || !input->module_id.size || input->module_id.size > 256 ||
        (input->dependency_count && !input->dependencies) || input->dependency_count > 1024)
        return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c))
        return PLF_INVALID_STATE;
    if (c->modules.size() >= 10000 ||
        input->dependency_count > 100000 - c->total_dependencies) return PLF_QUEUE_FULL;
    try {
        postlain::lifecycle::Module meta{};
        meta.module_id = copy(input->module_id);
        meta.version = input->module_version;
        meta.required_capabilities = input->required_capabilities;
        if (c->by_id.find(std::string_view(meta.module_id)) != c->by_id.end())
            return PLF_ALREADY_EXISTS;
        meta.dependencies.reserve(input->dependency_count);
        for (size_t i = 0; i < input->dependency_count; ++i) {
            const auto& dep = input->dependencies[i];
            if (!valid(dep.module_id) || !dep.module_id.size || dep.module_id.size > 256)
                return PLF_INVALID_ARGUMENT;
            meta.dependencies.push_back({copy(dep.module_id), dep.minimum, dep.optional != 0});
        }
        const size_t index = c->modules.size();
        Registered module{};
        module.initialize = input->initialize;
        module.start = input->start;
        module.stop = input->stop;
        module.shutdown = input->shutdown;
        if (input->struct_size == sizeof(plm_module_descriptor)) {
            module.suspend = input->suspend;
            module.resume = input->resume;
        }
        module.user = input->user;
        c->modules.push_back(module);
        try {
            c->metadata.push_back(std::move(meta));
            try {
                c->by_id.emplace(c->metadata.back().module_id, index);
            } catch (...) {
                c->metadata.pop_back();
                throw;
            }
        } catch (...) {
            c->modules.pop_back();
            throw;
        }
        c->total_dependencies += input->dependency_count;
        c->cached = false;
        c->dependents_cached = false;
        c->required_dependents.clear();
        ++c->generation;
        c->registered_count_snapshot.store(c->modules.size(), std::memory_order_release);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status run_plan(plc_controller* c, const postlain::lifecycle::Plan& plan) noexcept {
    if (plan.status != PLF_OK) return plan.status;
    const size_t start_count = c->active_order.size();
    try {
        for (size_t index : plan.order)
            if (c->modules[index].state == PLM_SUSPENDED) return PLF_INVALID_STATE;
        c->active_order.reserve(c->active_order.size() + plan.order.size());
        for (size_t index : plan.order) {
            auto& m = c->modules[index];
            if (m.state == PLM_ACTIVE) continue;
            auto status = invoke(c, m.initialize, m.user);
            if (status == PLF_OK) status = invoke(c, m.start, m.user);
            if (status != PLF_OK) {
                m.state = PLM_FAILED;
                m.pending_cleanup = true;
                const auto idle = wait_idle(c, false, 0);
                if (idle != PLF_OK) return status; // Retain resources for a safe later cleanup.
                if (invoke(c, m.shutdown, m.user) != PLF_OK) return status;
                m.pending_cleanup = false;
                while (c->active_order.size() > start_count) {
                    const size_t rollback = c->active_order.back();
                    auto& previous = c->modules[rollback];
                    if (!previous.stop_completed) {
                        if (invoke(c, previous.stop, previous.user) != PLF_OK) return status;
                        previous.stop_completed = true;
                    }
                    if (wait_idle(c, false, 0) != PLF_OK) return status;
                    if (invoke(c, previous.shutdown, previous.user) != PLF_OK) {
                        previous.pending_cleanup = true;
                        previous.state = PLM_FAILED;
                        return status;
                    }
                    previous.state = PLM_REGISTERED;
                    previous.stop_completed = false;
                    c->active_order.pop_back();
                }
                return status;
            }
            m.state = PLM_ACTIVE;
            c->active_order.push_back(index);
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
struct ParallelJob {
    plc_controller* controller;
    size_t module_index;
    plf_status result = PLF_INVALID_STATE;
};
/* Foundation's existing task system, not an independent Controller worker.
 * This function only touches the selected job and atomically counts callbacks;
 * Master owns all state transitions after task_wait has joined the job. */
plf_status run_parallel_job(void* opaque) noexcept {
    auto* job = static_cast<ParallelJob*>(opaque);
    auto& module = job->controller->modules[job->module_index];
    auto status = invoke(job->controller, module.initialize, module.user);
    if (status == PLF_OK)
        status = invoke(job->controller, module.start, module.user);
    job->result = status;
    return status;
}
plf_status rollback_parallel(plc_controller* c, size_t start_count) noexcept {
    auto status = wait_idle(c, false, 0);
    if (status != PLF_OK) return status;
    while (c->active_order.size() > start_count) {
        const size_t index = c->active_order.back();
        auto& m = c->modules[index];
        if (!m.stop_completed) {
            status = invoke(c, m.stop, m.user);
            if (status != PLF_OK) return status;
            m.stop_completed = true;
        }
        status = wait_idle(c, false, 0);
        if (status != PLF_OK) return status;
        status = invoke(c, m.shutdown, m.user);
        if (status != PLF_OK) {
            m.state = PLM_FAILED;
            m.pending_cleanup = true;
            return status;
        }
        m.state = PLM_REGISTERED;
        m.stop_completed = false;
        c->active_order.pop_back();
    }
    return PLF_OK;
}
plf_status run_plan_parallel(plc_controller* c, const postlain::lifecycle::Plan& plan,
                             uint32_t maximum) noexcept {
    if (plan.status != PLF_OK) return plan.status;
    const size_t start_count = c->active_order.size();
    try {
        for (size_t index : plan.order)
            if (c->modules[index].state == PLM_SUSPENDED) return PLF_INVALID_STATE;
        std::vector<uint8_t> included(c->modules.size(), 0);
        std::vector<uint32_t> levels(c->modules.size(), 0);
        for (size_t index : plan.order) included[index] = 1;
        uint32_t highest = 0;
        for (size_t index : plan.order) {
            for (const auto& dep : c->metadata[index].dependencies) {
                const auto found = c->by_id.find(std::string_view(dep.module_id));
                if (found == c->by_id.end() || !included[found->second]) continue;
                levels[index] = std::max(levels[index], levels[found->second] + 1U);
            }
            highest = std::max(highest, levels[index]);
        }
        std::vector<std::vector<size_t>> stages(static_cast<size_t>(highest) + 1);
        for (size_t index : plan.order)
            if (c->modules[index].state != PLM_ACTIVE)
                stages[levels[index]].push_back(index);
        c->active_order.reserve(c->active_order.size() + plan.order.size());
        const size_t cap = static_cast<size_t>(maximum);
        std::vector<ParallelJob> jobs;
        jobs.reserve(cap);
        std::vector<uint64_t> ids;
        ids.reserve(cap);
        for (const auto& stage : stages) {
            for (size_t offset = 0; offset < stage.size(); offset += cap) {
                jobs.clear();
                ids.clear();
                const size_t finish = std::min(stage.size(), offset + cap);
                for (size_t i = offset; i < finish; ++i)
                    jobs.push_back({c, stage[i], PLF_INVALID_STATE});
                plf_status first_error = PLF_OK;
                for (size_t i = 0; i < jobs.size(); ++i) {
                    uint64_t id = 0;
                    const auto status = c->foundation_api->task_submit_ex(
                        c->foundation, run_parallel_job, &jobs[i], &id);
                    if (status != PLF_OK) { first_error = status; break; }
                    ids.push_back(id);
                }
                bool uncertain_task_completion = false;
                for (size_t i = 0; i < ids.size(); ++i) {
                    plf_status result = PLF_INVALID_STATE;
                    const auto waited = c->foundation_api->task_wait(c->foundation,
                                                                     ids[i], &result);
                    if (first_error == PLF_OK && waited != PLF_OK) first_error = waited;
                    if (waited != PLF_OK) uncertain_task_completion = true;
                    if (waited == PLF_OK) jobs[i].result = result;
                    const auto released = c->foundation_api->task_release(c->foundation, ids[i]);
                    if (first_error == PLF_OK && released != PLF_OK) first_error = released;
                    if (released != PLF_OK) uncertain_task_completion = true;
                    if (first_error == PLF_OK && result != PLF_OK) first_error = result;
                }
                if (uncertain_task_completion) {
                    /* Do not touch a job's stack storage or module state until
                     * all workers definitely quiesce on an unexpected tracking
                     * error. Retain ownership if quiescence itself fails. */
                    if (wait_idle(c, false, 0) != PLF_OK) return first_error;
                    for (uint64_t id : ids) (void)c->foundation_api->task_release(c->foundation, id);
                }
                /* Every submitted worker has returned before Master mutates its
                 * module state, including the rollback path. */
                for (size_t i = 0; i < ids.size(); ++i) {
                    auto& m = c->modules[jobs[i].module_index];
                    if (jobs[i].result == PLF_OK) {
                        m.state = PLM_ACTIVE;
                        c->active_order.push_back(jobs[i].module_index);
                    } else {
                        m.state = PLM_FAILED;
                        m.pending_cleanup = true;
                    }
                }
                if (first_error == PLF_OK) continue;
                const auto idle = wait_idle(c, false, 0);
                if (idle != PLF_OK) return first_error; // Retain userdata and failed ownership.
                /* Failed callbacks may own partially initialized resources. */
                for (size_t i = ids.size(); i > 0; --i) {
                    auto& m = c->modules[jobs[i - 1].module_index];
                    if (!m.pending_cleanup) continue;
                    if (invoke(c, m.shutdown, m.user) != PLF_OK)
                        return first_error;
                    m.pending_cleanup = false;
                }
                (void)rollback_parallel(c, start_count);
                return first_error;
            }
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status activate_all_parallel(plc_controller* c, uint32_t requested_workers) noexcept {
    if (!c || !requested_workers || requested_workers > PLF_MAX_WORKERS)
        return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        if (!c->cached) {
            c->cached_plan = postlain::lifecycle::resolve(c->metadata, c->capabilities);
            c->cached = true;
        }
        const uint32_t ceiling = std::min({requested_workers, c->last_worker_limit,
                                           c->last_max_pending});
        if (ceiling <= 1) return run_plan(c, c->cached_plan);
        return run_plan_parallel(c, c->cached_plan, ceiling);
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}

plf_status activate_all(plc_controller* c) noexcept {
    if (!c) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c))
        return PLF_INVALID_STATE;
    try {
        if (!c->cached) {
            c->cached_plan = postlain::lifecycle::resolve(c->metadata, c->capabilities);
            c->cached = true;
        }
        return run_plan(c, c->cached_plan);
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status activate_one(plc_controller* c, plf_string_view module_id) noexcept {
    if (!c || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        const auto it = c->by_id.find(view(module_id));
        if (it == c->by_id.end()) return PLF_NOT_FOUND;
        if (c->modules[it->second].state == PLM_ACTIVE) {
            /* A failed capability-revocation stop can leave a live module
             * without its required capability: never report it as eligible. */
            return postlain::lifecycle::resolve_selected(c->metadata, c->capabilities,
                                                          it->second).status;
        }
        const auto plan = postlain::lifecycle::resolve_selected(c->metadata, c->capabilities, it->second);
        return run_plan(c, plan);
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status stop_one_impl(plc_controller* c, plf_string_view module_id,
                             bool bounded, uint32_t timeout_ms) noexcept {
    const auto deadline = std::chrono::steady_clock::now() +
                          std::chrono::milliseconds(timeout_ms);
    auto wait = [&]() noexcept {
        if (!bounded) return wait_idle(c, false, 0);
        const auto now = std::chrono::steady_clock::now();
        const auto remaining = now >= deadline ? 0U :
            static_cast<uint32_t>(std::chrono::duration_cast<std::chrono::milliseconds>(
                deadline - now).count());
        return wait_idle(c, true, remaining);
    };
    if (!c || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        const auto it = c->by_id.find(view(module_id));
        if (it == c->by_id.end()) return PLF_NOT_FOUND;
        if (c->modules[it->second].state != PLM_ACTIVE &&
            c->modules[it->second].state != PLM_SUSPENDED) return PLF_OK;
        const auto dependency_status = ensure_required_dependents(c);
        if (dependency_status != PLF_OK) return dependency_status;
        const auto& dependents = c->required_dependents;
        std::vector<uint8_t> affected(c->metadata.size(), 0);
        std::vector<size_t> pending{it->second};
        affected[it->second] = 1;
        while (!pending.empty()) {
            const size_t current = pending.back();
            pending.pop_back();
            for (size_t child : dependents[current]) {
                if (!affected[child]) { affected[child] = 1; pending.push_back(child); }
            }
        }
        plf_status status = wait();
        if (status != PLF_OK) return status;
        for (size_t i = c->active_order.size(); i > 0; --i) {
            const size_t index = c->active_order[i - 1];
            if (!affected[index]) continue;
            auto& m = c->modules[index];
            if (!m.stop_completed) {
                status = invoke(c, m.stop, m.user);
                if (status != PLF_OK) return status;
                m.stop_completed = true;
            }
            status = wait();
            if (status != PLF_OK) return status;
            status = invoke(c, m.shutdown, m.user);
            if (status != PLF_OK) {
                m.pending_cleanup = true;
                m.state = PLM_FAILED;
                return status;
            }
            m.state = PLM_REGISTERED;
            m.stop_completed = false;
            c->active_order.erase(c->active_order.begin() + static_cast<std::ptrdiff_t>(i - 1));
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status stop_one(plc_controller* c, plf_string_view module_id) noexcept {
    return stop_one_impl(c, module_id, false, 0);
}
plf_status stop_one_for(plc_controller* c, plf_string_view module_id,
                        uint32_t timeout_ms) noexcept {
    return stop_one_impl(c, module_id, true, timeout_ms);
}
/* Atomic hot-unregister: build all replacement metadata before touching the
 * live registry. Required consumers must be removed first; optional consumers
 * remain operational. All callbacks and Foundation work quiesce before the
 * borrowed userdata can be released by its external owner. */
plf_status unregister_module(plc_controller* c, plf_string_view id) noexcept {
    if (!c || !valid(id) || !id.size) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        const auto found = c->by_id.find(view(id));
        if (found == c->by_id.end()) return PLF_NOT_FOUND;
        const size_t removed = found->second;
        const auto& target = c->metadata[removed];
        for (size_t i = 0; i < c->metadata.size(); ++i) {
            if (i == removed) continue;
            for (const auto& dependency : c->metadata[i].dependencies) {
                if (!dependency.optional && dependency.module_id == target.module_id)
                    return PLF_INVALID_STATE; // Never create a dangling required dependency.
            }
        }
        /* Preallocate/rebuild before any side-effecting lifecycle callback. */
        std::vector<postlain::lifecycle::Module> next_metadata;
        std::vector<Registered> next_modules;
        decltype(c->by_id) next_index;
        next_metadata.reserve(c->metadata.size() - 1);
        next_modules.reserve(c->modules.size() - 1);
        next_index.reserve(c->metadata.size() - 1);
        for (size_t i = 0; i < c->metadata.size(); ++i) {
            if (i == removed) continue;
            next_metadata.push_back(c->metadata[i]);
            next_modules.push_back(c->modules[i]);
            next_index.emplace(next_metadata.back().module_id, next_metadata.size() - 1);
        }
        const plf_string_view owned_id{target.module_id.data(), target.module_id.size()};
        const auto stopped = stop_one(c, owned_id);
        if (stopped != PLF_OK) return stopped; // Retain registered owner on failure.
        if (std::find(c->active_order.begin(), c->active_order.end(), removed) !=
            c->active_order.end()) return PLF_INVALID_STATE;
        const auto idle = wait_idle(c, false, 0);
        if (idle != PLF_OK) return idle;
        const size_t removed_dependencies = target.dependencies.size();
        c->metadata.swap(next_metadata);
        c->modules.swap(next_modules);
        c->by_id.swap(next_index);
        for (auto& index : c->active_order) if (index > removed) --index;
        c->total_dependencies -= removed_dependencies;
        c->cached = false;
        c->dependents_cached = false;
        c->required_dependents.clear();
        c->has_observation = false;
        ++c->generation;
        c->registered_count_snapshot.store(c->modules.size(), std::memory_order_release);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}

plf_status set_capabilities(plc_controller* c, uint64_t capabilities) noexcept {
    if (!c) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c))
        return PLF_INVALID_STATE;
    c->has_capability_snapshot = false; /* Raw legacy mask has no observed provenance. */
    if (c->capabilities != capabilities) {
        /* Publish observed effective capabilities FIRST, even if module stop
         * fails: queries and new activation must fail closed. The caller may
         * retry the same mask after resolving a transient stop failure. */
        c->capabilities = capabilities;
        ++c->generation;
        c->cached = false;
        c->has_observation = false;
        c->has_applied_budget = false;
    }
    {
        /* Stop revoked modules and REQUIRED dependents. Re-evaluate even if
         * the supplied mask did not change, so a failed stop can be retried. */
        for (size_t i = c->modules.size(); i > 0; --i) {
            if (c->modules[i - 1].state != PLM_ACTIVE &&
                c->modules[i - 1].state != PLM_SUSPENDED) continue;
            if ((c->metadata[i - 1].required_capabilities & capabilities) ==
                 c->metadata[i - 1].required_capabilities) continue;
            const auto& id = c->metadata[i - 1].module_id;
            const plf_string_view sv{id.data(), id.size()};
            const auto status = stop_one(c, sv);
            if (status != PLF_OK) return status;
        }
    }
    return PLF_OK;
}
plf_status ingest_capabilities(plc_controller* c,
                                const plc_capability_snapshot* observed) noexcept {
    if (!c || !observed || observed->struct_size != sizeof(plc_capability_snapshot) ||
        observed->reserved) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    if (c->has_capability_snapshot) {
        const auto& prior = c->last_capability_snapshot;
        if (observed->generation < prior.generation) return PLF_INVALID_STATE;
        if (observed->generation == prior.generation &&
            (observed->known != prior.known || observed->hardware != prior.hardware ||
             observed->os_supported != prior.os_supported ||
             observed->permitted != prior.permitted ||
             observed->runtime_available != prior.runtime_available))
            return PLF_INVALID_STATE; /* Same generation cannot redefine observation. */
    }
    const uint64_t effective = observed->known & observed->hardware &
                               observed->os_supported & observed->permitted &
                               observed->runtime_available;
    const auto status = set_capabilities(c, effective);
    /* Remember the actual input even after partial stop failure so replaying the
     * identical generation can finish containment without stale permissions. */
    c->last_capability_snapshot = *observed;
    c->has_capability_snapshot = true;
    return status;
}
plf_status get_capability_snapshot(plc_controller* c,
                                   plc_capability_snapshot* out) noexcept {
    if (!c || !out || out->struct_size != sizeof(plc_capability_snapshot))
        return PLF_INVALID_ARGUMENT;
    if (!c->has_capability_snapshot) return PLF_NOT_FOUND;
    *out = c->last_capability_snapshot;
    return PLF_OK;
}
plf_status apply_budget(plc_controller* c, const plc_resource_budget_decision* b) noexcept {
    if (!c || !b || b->struct_size != sizeof(*b) || b->eligible != PLC_RESOURCE_ELIGIBLE ||
        b->worker_limit < 1 || b->worker_limit > PLF_MAX_WORKERS ||
        b->max_pending < 1 || b->max_pending > PLF_MAX_PENDING_TASKS ||
        b->priority > 3 || c->callback_active) return PLF_INVALID_ARGUMENT;
    const plf_runtime_policy policy{sizeof(plf_runtime_policy), b->worker_limit,
                                    750, 750, b->max_pending, PLF_MAX_TRACKED_TASKS, 0, 0};
    const auto status = c->foundation_api->runtime_policy_apply(c->foundation, &policy);
    if (status == PLF_OK) {
        c->last_worker_limit = b->worker_limit;
        c->last_max_pending = b->max_pending;
        c->has_applied_budget = true;
        c->has_observation = false; /* Direct override invalidates stale cached decisions. */
    }
    return status;
}
plf_status reconcile(plc_controller* c, const plc_controller_observation* o,
                     plc_controller_adaptation* out) noexcept {
    if (!c || !o || !out || o->struct_size != sizeof(*o) ||
        out->struct_size != sizeof(*out) || o->reserved ||
        o->foreground > 1 || o->latency_sensitive > 1 || o->keep_background > 1 ||
        o->feedback_alpha > 1000 || o->enable_below >= o->disable_above ||
        o->disable_above > 1000 || o->cpu_pressure > 1000 ||
        o->memory_pressure > 1000 || o->thermal_pressure > 1000 ||
        o->queue_pressure > 1000 || o->max_pending > PLF_MAX_PENDING_TASKS ||
        c->callback_active)
        return PLF_INVALID_ARGUMENT;
    if (c->has_observation) {
        if (o->generation < c->last_observation_generation ||
            o->now_tick < c->last_observation_tick) return PLF_INVALID_STATE;
        if (o->generation == c->last_observation_generation) {
            /* Generation is an immutable event identity, including its timestamp
             * and policy fields. Reject conflicting replay rather than silently
             * returning an unrelated cached decision. Compare fields explicitly
             * to avoid padding-dependent memcmp on the C ABI structs. */
            const auto& prev = c->last_observation;
            if (o->now_tick != prev.now_tick || o->foreground != prev.foreground ||
                o->latency_sensitive != prev.latency_sensitive ||
                o->keep_background != prev.keep_background ||
                o->cpu_pressure != prev.cpu_pressure ||
                o->memory_pressure != prev.memory_pressure ||
                o->thermal_pressure != prev.thermal_pressure ||
                o->queue_pressure != prev.queue_pressure ||
                o->max_workers != prev.max_workers ||
                o->max_pending != prev.max_pending ||
                o->feedback_alpha != prev.feedback_alpha ||
                o->enable_below != prev.enable_below ||
                o->disable_above != prev.disable_above ||
                o->cooldown_ticks != prev.cooldown_ticks ||
                o->required_capabilities != prev.required_capabilities ||
                o->policy.struct_size != prev.policy.struct_size ||
                o->policy.safety_allowed != prev.policy.safety_allowed ||
                o->policy.has_user_choice != prev.policy.has_user_choice ||
                o->policy.user_enabled != prev.policy.user_enabled ||
                o->policy.has_adaptive_choice != prev.policy.has_adaptive_choice ||
                o->policy.adaptive_enabled != prev.policy.adaptive_enabled ||
                o->policy.default_enabled != prev.policy.default_enabled)
                return PLF_INVALID_STATE;
            *out = c->last_adaptation;
            out->applied = 0;
            return PLF_OK;
        }
    }
    uint32_t sample = o->cpu_pressure;
    if (o->memory_pressure > sample) sample = o->memory_pressure;
    if (o->thermal_pressure > sample) sample = o->thermal_pressure;
    if (o->queue_pressure > sample) sample = o->queue_pressure;
    uint32_t smoothed = sample;
    uint32_t predicted = sample;
    if (c->has_observation) {
        plc_feedback_request feedback{sizeof(plc_feedback_request),
                                       c->last_smoothed_pressure, sample, o->feedback_alpha};
        plc_feedback_decision decision{};
        decision.struct_size = sizeof(decision);
        const auto status = plc_policy_feedback(&feedback, &decision);
        if (status != PLF_OK) return status;
        smoothed = decision.smoothed;
        predicted = decision.predicted;
    }
    plc_resource_budget_request request{};
    request.struct_size = sizeof(request);
    request.foreground = o->foreground;
    request.latency_sensitive = o->latency_sensitive;
    request.keep_background = o->keep_background;
    request.cpu_pressure = o->cpu_pressure;
    request.memory_pressure = o->memory_pressure;
    request.thermal_pressure = o->thermal_pressure;
    request.queue_pressure = o->queue_pressure;
    request.max_workers = o->max_workers;
    request.max_pending = o->max_pending;
    request.available_capabilities = c->capabilities;
    request.required_capabilities = o->required_capabilities;
    request.policy = o->policy;
    bool new_adaptive_enabled = c->adaptive_enabled;
    uint64_t new_transition_tick = c->last_adaptive_transition_tick;
    if (!request.policy.has_user_choice && !request.policy.has_adaptive_choice) {
        plc_adaptive_request adaptive{};
        adaptive.struct_size = sizeof(adaptive);
        adaptive.safety_allowed = request.policy.safety_allowed;
        adaptive.current_enabled = c->adaptive_enabled ? 1U : 0U;
        adaptive.pressure_per_mille = predicted;
        adaptive.enable_below = o->enable_below;
        adaptive.disable_above = o->disable_above;
        adaptive.now_tick = o->now_tick;
        adaptive.last_transition_tick = c->last_adaptive_transition_tick;
        adaptive.cooldown_ticks = c->has_observation ? o->cooldown_ticks : 0;
        plc_adaptive_decision chosen{};
        chosen.struct_size = sizeof(chosen);
        const auto status = plc_policy_adapt(&adaptive, &chosen);
        if (status != PLF_OK) return status;
        new_adaptive_enabled = chosen.enabled != 0;
        new_transition_tick = chosen.transition_tick;
        request.policy.has_adaptive_choice = 1;
        request.policy.adaptive_enabled = chosen.enabled;
    }
    plc_resource_budget_decision budget{};
    budget.struct_size = sizeof(budget);
    const auto planned = plc_resource_budget_evaluate(&request, &budget);
    if (planned != PLF_OK) return planned;
    uint32_t applied = 0;
    /* A revoked capability or safety-policy denial must never leave a stale
     * high-concurrency budget active. Restrict only Controller-owned work. */
    plc_resource_budget_decision effective = budget;
    if (!budget.eligible) {
        effective.eligible = PLC_RESOURCE_ELIGIBLE;
        effective.worker_limit = 1;
        effective.max_pending = 1;
        effective.priority = 0;
    }
    if (!c->has_applied_budget || c->last_worker_limit != effective.worker_limit ||
        c->last_max_pending != effective.max_pending) {
        const auto status = apply_budget(c, &effective);
        if (status != PLF_OK) return status;
        applied = 1;
    }
    c->has_observation = true;
    c->last_observation_generation = o->generation;
    c->last_observation_tick = o->now_tick;
    c->last_observation = *o;
    c->last_smoothed_pressure = smoothed;
    c->adaptive_enabled = new_adaptive_enabled;
    c->last_adaptive_transition_tick = new_transition_tick;
    c->last_adaptation = {sizeof(plc_controller_adaptation), applied, smoothed, predicted, budget};
    *out = c->last_adaptation;
    return PLF_OK;
}
plf_status suspend_one(plc_controller* c, plf_string_view module_id) noexcept {
    if (!c || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        const auto it = c->by_id.find(view(module_id));
        if (it == c->by_id.end()) return PLF_NOT_FOUND;
        const size_t root = it->second;
        if (c->modules[root].state == PLM_SUSPENDED) return PLF_OK;
        if (c->modules[root].state != PLM_ACTIVE) return PLF_INVALID_STATE;
        /* REQUIRED reverse dependency closure. An optional consumer can keep
         * running if the optional provider is suspended or revoked. */
        const auto dependency_status = ensure_required_dependents(c);
        if (dependency_status != PLF_OK) return dependency_status;
        const auto& dependents = c->required_dependents;
        std::vector<uint8_t> affected(c->modules.size(), 0);
        std::vector<size_t> pending{root};
        affected[root] = 1;
        while (!pending.empty()) {
            const size_t current = pending.back(); pending.pop_back();
            for (size_t child : dependents[current])
                if (!affected[child]) { affected[child] = 1; pending.push_back(child); }
        }
        /* Validate all callbacks before mutating a single module state. */
        for (size_t index : c->active_order)
            if (affected[index] && c->modules[index].state == PLM_ACTIVE &&
                !c->modules[index].suspend) return PLF_INVALID_STATE;
        auto status = wait_idle(c, false, 0);
        if (status != PLF_OK) return status;
        for (auto it_order = c->active_order.rbegin(); it_order != c->active_order.rend(); ++it_order) {
            const size_t index = *it_order;
            auto& m = c->modules[index];
            if (!affected[index] || m.state != PLM_ACTIVE) continue;
            status = invoke(c, m.suspend, m.user);
            if (status != PLF_OK) return status;
            m.state = PLM_SUSPENDED;
            status = wait_idle(c, false, 0);
            if (status != PLF_OK) return status;
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status resume_one(plc_controller* c, plf_string_view module_id) noexcept {
    if (!c || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    if (c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_STATE;
    try {
        const auto it = c->by_id.find(view(module_id));
        if (it == c->by_id.end()) return PLF_NOT_FOUND;
        if (c->modules[it->second].state == PLM_ACTIVE)
            return postlain::lifecycle::resolve_selected(c->metadata, c->capabilities,
                                                          it->second).status;
        if (c->modules[it->second].state != PLM_SUSPENDED) return PLF_INVALID_STATE;
        const auto plan = postlain::lifecycle::resolve_selected(c->metadata, c->capabilities, it->second);
        if (plan.status != PLF_OK) return plan.status;
        /* Dependencies must already be active or suspended. No implicit cold
         * activation or partial reinitialize is disguised as a resume. */
        for (size_t index : plan.order) {
            const auto& m = c->modules[index];
            if (m.state != PLM_ACTIVE && m.state != PLM_SUSPENDED)
                return PLF_INVALID_STATE;
            if (m.state == PLM_SUSPENDED && !m.resume) return PLF_INVALID_STATE;
        }
        for (size_t index : plan.order) {
            auto& m = c->modules[index];
            if (m.state != PLM_SUSPENDED) continue;
            const auto status = invoke(c, m.resume, m.user);
            if (status != PLF_OK) return status; /* Remaining modules stay suspended. */
            m.state = PLM_ACTIVE;
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status recover_one(plc_controller* c, plf_string_view module_id,
                       const plc_recovery_request* request, plc_recovery_decision* decision) noexcept {
    if (!c || !request || !decision || !valid(module_id) || !module_id.size ||
        c->callback_active || has_pending_cleanup(c)) return PLF_INVALID_ARGUMENT;
    const auto it = c->by_id.find(view(module_id));
    if (it == c->by_id.end()) return PLF_NOT_FOUND;
    if (c->modules[it->second].state != PLM_FAILED) return PLF_INVALID_STATE;
    try {
        const auto plan = postlain::lifecycle::resolve_selected(c->metadata, c->capabilities, it->second);
        plc_recovery_request effective = *request;
        effective.dependencies_ready = (plan.status == PLF_OK && request->dependencies_ready) ? 1U : 0U;
        const auto status = plc_lifecycle_recovery(&effective, decision);
        if (status != PLF_OK || decision->action != PLC_RECOVERY_RETRY) return status;
        return activate_one(c, module_id);
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status snapshot(plc_controller* c, plc_controller_snapshot* out) noexcept {
    if (!c || !out || out->struct_size != sizeof(*out)) return PLF_INVALID_ARGUMENT;
    plf_lifecycle_snapshot foundation{};
    foundation.struct_size = sizeof(foundation);
    const auto status = c->foundation_api->runtime_lifecycle(c->foundation, &foundation);
    if (status != PLF_OK) return status;
    uint32_t active = 0;
    for (size_t index : c->active_order)
        if (c->modules[index].state == PLM_ACTIVE) ++active;
    *out = {sizeof(*out), static_cast<uint32_t>(c->modules.size()),
            active,
            static_cast<uint32_t>(foundation.live_workers), c->capabilities,
            c->generation, foundation.state, 0};
    return PLF_OK;
}
plf_status get_state(plc_controller* c, plf_string_view module_id, plm_module_state* out) noexcept {
    if (!c || !out || !valid(module_id) || !module_id.size) return PLF_INVALID_ARGUMENT;
    const auto it = c->by_id.find(view(module_id));
    if (it == c->by_id.end()) return PLF_NOT_FOUND;
    *out = c->modules[it->second].state;
    return PLF_OK;
}
size_t registered_count(plc_controller* c) noexcept {
    return c ? c->registered_count_snapshot.load(std::memory_order_acquire) : 0;
}
/* Public C entrypoints are safe against simultaneous admission attempts.
 * This is deliberately not a mutex held across callbacks: the failed caller
 * receives INVALID_STATE immediately. Internal compositions call unguarded
 * implementations only while the outer entrypoint owns the gate. */
template <typename Fn, typename... Args>
plf_status guarded_call(plc_controller* c, Fn fn, Args... args) noexcept {
    if (!c) return PLF_INVALID_ARGUMENT;
    if (c->operation_gate.test_and_set(std::memory_order_acquire))
        return PLF_INVALID_STATE;
    const plf_status status = fn(c, args...);
    c->operation_gate.clear(std::memory_order_release);
    return status;
}
plf_status register_module_entry(plc_controller* c, const plm_module_descriptor* m) noexcept {
    return guarded_call(c, register_module, m);
}
plf_status activate_all_entry(plc_controller* c) noexcept { return guarded_call(c, activate_all); }
plf_status stop_all_entry(plc_controller* c) noexcept { return guarded_call(c, stop_all); }
plf_status get_state_entry(plc_controller* c, plf_string_view id, plm_module_state* s) noexcept {
    return guarded_call(c, get_state, id, s);
}
plf_status activate_one_entry(plc_controller* c, plf_string_view id) noexcept {
    return guarded_call(c, activate_one, id);
}
plf_status stop_one_entry(plc_controller* c, plf_string_view id) noexcept {
    return guarded_call(c, stop_one, id);
}
plf_status set_capabilities_entry(plc_controller* c, uint64_t mask) noexcept {
    return guarded_call(c, set_capabilities, mask);
}
plf_status apply_budget_entry(plc_controller* c, const plc_resource_budget_decision* b) noexcept {
    return guarded_call(c, apply_budget, b);
}
plf_status snapshot_entry(plc_controller* c, plc_controller_snapshot* out) noexcept {
    return guarded_call(c, snapshot, out);
}
plf_status stop_all_for_entry(plc_controller* c, uint32_t timeout) noexcept {
    return guarded_call(c, stop_all_for, timeout);
}
plf_status destroy_checked_entry(plc_controller** handle, uint32_t timeout) noexcept {
    if (!handle || !*handle) return PLF_INVALID_ARGUMENT;
    plc_controller* c = *handle;
    if (c->operation_gate.test_and_set(std::memory_order_acquire))
        return PLF_INVALID_STATE;
    const auto status = destroy_checked(handle, timeout);
    if (*handle) c->operation_gate.clear(std::memory_order_release);
    return status; // On success c was deleted, so never touch its gate again.
}
plf_status reconcile_entry(plc_controller* c, const plc_controller_observation* in,
                           plc_controller_adaptation* out) noexcept {
    return guarded_call(c, reconcile, in, out);
}
plf_status suspend_one_entry(plc_controller* c, plf_string_view id) noexcept {
    return guarded_call(c, suspend_one, id);
}
plf_status resume_one_entry(plc_controller* c, plf_string_view id) noexcept {
    return guarded_call(c, resume_one, id);
}
plf_status recover_one_entry(plc_controller* c, plf_string_view id,
                             const plc_recovery_request* in, plc_recovery_decision* out) noexcept {
    return guarded_call(c, recover_one, id, in, out);
}
plf_status ingest_capabilities_entry(plc_controller* c, const plc_capability_snapshot* in) noexcept {
    return guarded_call(c, ingest_capabilities, in);
}
plf_status get_capability_snapshot_entry(plc_controller* c, plc_capability_snapshot* out) noexcept {
    return guarded_call(c, get_capability_snapshot, out);
}
plf_status stop_one_for_entry(plc_controller* c, plf_string_view id, uint32_t timeout) noexcept {
    return guarded_call(c, stop_one_for, id, timeout);
}
plf_status activate_all_parallel_entry(plc_controller* c, uint32_t requested_workers) noexcept {
    return guarded_call(c, activate_all_parallel, requested_workers);
}
plf_status unregister_module_entry(plc_controller* c, plf_string_view id) noexcept {
    return guarded_call(c, unregister_module, id);
}
const plc_api_v1 API{static_cast<uint32_t>(sizeof(plc_api_v1)), PLC_ABI_MAJOR, PLC_ABI_MINOR,
    create, destroy, register_module_entry, activate_all_entry, stop_all_entry, get_state_entry,
    registered_count, activate_one_entry, stop_one_entry, set_capabilities_entry,
    apply_budget_entry, snapshot_entry, stop_all_for_entry, destroy_checked_entry,
    reconcile_entry, suspend_one_entry, resume_one_entry, recover_one_entry,
    ingest_capabilities_entry, get_capability_snapshot_entry, stop_one_for_entry,
    activate_all_parallel_entry, unregister_module_entry};
} // namespace
extern "C" const plc_api_v1* plc_get_api(uint32_t major, uint32_t minimum_minor) {
    return major == PLC_ABI_MAJOR && minimum_minor <= PLC_ABI_MINOR ? &API : nullptr;
}
