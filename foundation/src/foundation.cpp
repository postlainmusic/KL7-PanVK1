#include "foundation/abi/postlain_foundation.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <memory>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <cstdlib>
#include <deque>
#include <exception>
#include <mutex>
#include <limits>
#include <new>
#include <string>
#include <string_view>
#include <functional>
#include <thread>
#include <unordered_map>
#include <utility>
#include <vector>

namespace {
struct Subscription {
    uint64_t id;
    uint64_t type;
    plf_event_handler handler;
    void* user;
};
// Small synchronous publishes need no heap allocation for handler snapshots.
struct HandlerSnapshot {
    std::array<Subscription, 4> inline_handlers{};
    std::vector<Subscription> overflow;
    size_t count = 0;
    void push_back(const Subscription& value) {
        if (count < inline_handlers.size()) inline_handlers[count] = value;
        else overflow.push_back(value);
        ++count;
    }
    size_t size() const noexcept { return count; }
    const Subscription& operator[](size_t i) const noexcept {
        return i < inline_handlers.size() ? inline_handlers[i] :
               overflow[i - inline_handlers.size()];
    }
};
struct TransparentKeyHash {
    using is_transparent = void;
    size_t operator()(std::string_view text) const noexcept {
        return std::hash<std::string_view>{}(text);
    }
};
template<typename V>
using KeyMap = std::unordered_map<std::string, V, TransparentKeyHash, std::equal_to<>>;
struct Task {
    plf_task_handler handler;
    plf_task_handler_ex handler_ex;
    plf_task_handler_coop handler_coop;
    void* user;
    uint64_t id;
    uint32_t priority = 0;
};
struct TaskRecord {
    plf_task_state state;
    plf_status result;
    bool cancel_requested = false;
    bool cooperative = false;
};
struct ServiceSlot { void* instance; uint32_t major; uint32_t minor; size_t loans = 0; };
struct EventSchema {
    uint32_t major;
    uint32_t minor;
    size_t payload_size;
};
} // namespace

struct WorkerSlot {
    std::thread thread;
    bool retired = false; // Set under ctx->mutex.
    std::atomic<bool> join_safe{false}; // Published after ctx->mutex unlock.
};

struct plf_arena {
    size_t capacity;
    size_t used;
    unsigned char* aligned_base;
};

struct plf_context {
    std::mutex mutex;
    std::condition_variable has_tasks;
    std::condition_variable idle;
    std::condition_variable task_done;
    KeyMap<std::string> config;
    KeyMap<void*> services;
    KeyMap<ServiceSlot> versioned_services;
    std::unordered_map<uint64_t, std::string> service_loans;
    uint64_t next_service_loan = 1;
    KeyMap<plf_config_value> typed_config;
    std::vector<Subscription> subscriptions;
    std::unordered_map<uint64_t, size_t> event_inflight;
    std::condition_variable event_quiesced;
    std::condition_variable log_quiesced;
    size_t logs_inflight = 0;
    uint64_t next_subscription = 1;
    std::deque<Task> tasks;
    std::unordered_map<uint64_t, TaskRecord> task_records;
    uint64_t next_task_id = 1;
    std::unordered_map<uint64_t, EventSchema> event_schemas;
    size_t running = 0;
    bool stopping = false;
    size_t max_pending_tasks = PLF_MAX_PENDING_TASKS;
    size_t max_tracked_tasks = PLF_MAX_TRACKED_TASKS;
    size_t max_workers = 1;
    size_t worker_limit = 1;
    size_t live_workers = 0;
    std::unique_ptr<WorkerSlot[]> workers; // Lazy allocation; no idle pool footprint.
    uint32_t idle_min_ms = 750;
    uint32_t idle_max_ms = 750;
    uint32_t idle_delay_ms = 750;
    uint32_t fairness_quantum = 0;
    uint32_t high_priority_streak = 0;
    size_t recent_peak_pending = 0;
    size_t initial_pending_limit = PLF_MAX_PENDING_TASKS;
    size_t initial_tracked_limit = PLF_MAX_TRACKED_TASKS;
    plf_runtime_metrics metrics{sizeof(plf_runtime_metrics), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
    bool metrics_enabled = false;
    plf_log_handler logger = nullptr;
    void* logger_user = nullptr;
};

namespace {
thread_local plf_context* current_task_ctx = nullptr;
thread_local plf_context* current_event_ctx = nullptr;
thread_local uint64_t current_subscription_id = 0;
thread_local plf_context* current_log_ctx = nullptr;
constexpr bool valid_string(plf_string_view text) noexcept {
    return (text.data != nullptr || text.size == 0);
}
std::string string_copy(plf_string_view text) {
    return text.size ? std::string(text.data, text.size) : std::string();
}
// Preserve strict priority unless an ABI 1.4 caller opts into starvation protection.
Task dequeue_locked(plf_context* ctx) {
    // Strict priority is already encoded in queue order. Default behavior
    // avoids fairness scans/bookkeeping entirely.
    if (!ctx->fairness_quantum) {
        Task task = ctx->tasks.front();
        ctx->tasks.pop_front();
        return task;
    }
    Task task{};
    const bool lower_waiting = ctx->tasks.size() > 1 &&
        ctx->tasks.front().priority > ctx->tasks.back().priority;
    if (ctx->fairness_quantum && lower_waiting &&
        ctx->high_priority_streak >= ctx->fairness_quantum) {
        const auto lowest = ctx->tasks.back().priority;
        const auto pos = std::find_if(ctx->tasks.begin(), ctx->tasks.end(),
            [lowest](const Task& t) { return t.priority == lowest; });
        task = *pos;
        ctx->tasks.erase(pos);
        ctx->high_priority_streak = 0;
    } else {
        task = ctx->tasks.front();
        ctx->tasks.pop_front();
        ctx->high_priority_streak = lower_waiting ? ctx->high_priority_streak + 1 : 0;
    }
    return task;
}
uint32_t idle_delay_locked(plf_context* ctx) noexcept {
    if (ctx->idle_min_ms == ctx->idle_max_ms) return ctx->idle_min_ms;
    const auto load = std::min(ctx->recent_peak_pending, ctx->worker_limit);
    return ctx->idle_min_ms + static_cast<uint32_t>(
        static_cast<uint64_t>(ctx->idle_max_ms - ctx->idle_min_ms) *
        load / std::max<size_t>(1, ctx->worker_limit));
}
// Called with ctx->mutex held. Keep both success and diagnostic paths
// consistent: idle is observable only after the final callback returns.
// Opportunistically reclaim only empty hash-table buckets when the final
// worker retires. This runs once per idle transition, not per task and needs
// no separate maintenance thread. Unreleased results/loans are preserved.
inline void reclaim_empty_metadata_locked(plf_context* ctx) noexcept {
    try {
        if (ctx->task_records.empty()) {
            decltype(ctx->task_records) empty;
            ctx->task_records.swap(empty);
        }
        if (ctx->event_inflight.empty()) {
            decltype(ctx->event_inflight) empty;
            ctx->event_inflight.swap(empty);
        }
        if (ctx->service_loans.empty()) {
            decltype(ctx->service_loans) empty;
            ctx->service_loans.swap(empty);
        }
    } catch (...) {
        // Reclamation is a best-effort optimization, never a task failure.
    }
}
inline void settle_running_locked(plf_context* ctx) noexcept {
    --ctx->running;
    if (ctx->tasks.empty() && ctx->running == 0) {
        if (ctx->idle_min_ms != ctx->idle_max_ms)
            ctx->idle_delay_ms = idle_delay_locked(ctx);
        ctx->idle.notify_all();
    }
}
void worker_main(plf_context* ctx, size_t slot) noexcept {
    current_task_ctx = ctx;
    for (;;) {
        Task task{};
        bool retiring = false;
        {
            std::unique_lock lock(ctx->mutex);
            if (ctx->tasks.empty()) {
                if (ctx->live_workers > ctx->worker_limit) {
                    retiring = true;
                } else {
                    const bool ready = ctx->has_tasks.wait_for(
                        lock, std::chrono::milliseconds(ctx->idle_delay_ms),
                        [&] { return ctx->stopping || !ctx->tasks.empty() ||
                                       ctx->live_workers > ctx->worker_limit; });
                    retiring = !ready || (ctx->tasks.empty() &&
                        (ctx->stopping || ctx->live_workers > ctx->worker_limit));
                }
            }
            if (retiring) {
                --ctx->live_workers;
                if (ctx->metrics_enabled) ++ctx->metrics.workers_retired;
                if (!ctx->live_workers) {
                    ctx->recent_peak_pending = 0;
                    reclaim_empty_metadata_locked(ctx);
                }
                ctx->workers[slot].retired = true;
            } else {
                task = dequeue_locked(ctx);
                ++ctx->running;
                if (ctx->metrics_enabled)
                    ctx->metrics.peak_running_tasks =
                        std::max<uint64_t>(ctx->metrics.peak_running_tasks, ctx->running);
                if (task.id) ctx->task_records.at(task.id).state = PLF_TASK_RUNNING;
            }
        }
        if (retiring) {
            // Critical: signal AFTER unlocking. Joining a retired worker while
            // holding ctx->mutex cannot deadlock on its destructor unlock.
            ctx->workers[slot].join_safe.store(true, std::memory_order_release);
            ctx->workers[slot].join_safe.notify_all();
            return;
        }
        plf_status result = PLF_OK;
        try {
            if (task.handler_ex) result = task.handler_ex(task.user);
            else if (task.handler_coop) result = task.handler_coop(task.user, ctx, task.id);
            else task.handler(task.user);
        } catch (...) { result = PLF_TASK_FAILED; }
        plf_log_handler error_logger = nullptr;
        void* error_logger_user = nullptr;
        {
            std::lock_guard lock(ctx->mutex);
            if (ctx->metrics_enabled) {
                ++ctx->metrics.completed_tasks;
                if (result == PLF_CANCELLED) ++ctx->metrics.cancelled_tasks;
                else if (result != PLF_OK) ++ctx->metrics.failed_tasks;
            }
            if (task.id) {
                auto it = ctx->task_records.find(task.id);
                if (it != ctx->task_records.end()) {
                    it->second.state = result == PLF_OK ? PLF_TASK_DONE :
                        (result == PLF_CANCELLED ? PLF_TASK_CANCELLED : PLF_TASK_ERROR);
                    it->second.result = result;
                    // Different callers may await different task IDs.
                    ctx->task_done.notify_all();
                }
            }
            if (result != PLF_OK && result != PLF_CANCELLED) {
                error_logger = ctx->logger;
                error_logger_user = ctx->logger_user;
                if (error_logger) ++ctx->logs_inflight;
            }
            // The common successful task path now completes under this lock;
            // previously it acquired the context mutex a second time.
            if (!error_logger) settle_running_locked(ctx);
        }
        if (error_logger) {
            const plf_log_record record{3, {"foundation.task", 15}, {"task_failed", 11}};
            auto* prior_ctx = current_log_ctx;
            current_log_ctx = ctx;
            try { error_logger(error_logger_user, &record); } catch (...) {}
            current_log_ctx = prior_ctx;
            // Keep error callbacks inside the running-task lifetime. The
            // corresponding quiescence and idle notifications are atomic.
            std::lock_guard lock(ctx->mutex);
            --ctx->logs_inflight;
            ctx->log_quiesced.notify_all();
            settle_running_locked(ctx);
        }
    }
}
// Invoked under ctx->mutex, after enqueuing. If extra worker creation
// fails, existing workers still drain the queue. With no workers, the
// caller must roll back the newly queued task and report an error.
bool activate_workers_locked(plf_context* ctx) noexcept {
    if (ctx->live_workers == ctx->worker_limit) return true;
    const auto desired = std::min(ctx->worker_limit, ctx->running + ctx->tasks.size());
    if (ctx->live_workers >= desired) return ctx->live_workers != 0;
    try {
        if (!ctx->workers)
            ctx->workers = std::make_unique<WorkerSlot[]>(ctx->max_workers);
        while (ctx->live_workers < desired) {
            size_t free_slot = ctx->max_workers;
            for (size_t i = 0; i < ctx->max_workers; ++i) {
                auto& slot = ctx->workers[i];
                if (slot.retired) {
                    slot.join_safe.wait(false, std::memory_order_acquire);
                    if (slot.thread.joinable()) slot.thread.join();
                    slot.retired = false;
                    slot.join_safe.store(false, std::memory_order_relaxed);
                }
                if (!slot.thread.joinable()) { free_slot = i; break; }
            }
            if (free_slot == ctx->max_workers) break;
            ctx->workers[free_slot].thread = std::thread(worker_main, ctx, free_slot);
            ++ctx->live_workers;
            if (ctx->metrics_enabled) ++ctx->metrics.workers_started;
        }
        return ctx->live_workers != 0;
    } catch (...) { return ctx->live_workers != 0; }
}
plf_status create_with_limits(uint32_t workers, uint32_t pending_limit,
                              uint32_t tracked_limit, plf_context** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    try {
        auto* ctx = new plf_context();
        ctx->max_pending_tasks = pending_limit;
        ctx->max_tracked_tasks = tracked_limit;
        ctx->max_workers = workers;
        ctx->worker_limit = workers;
        ctx->initial_pending_limit = pending_limit;
        ctx->initial_tracked_limit = tracked_limit;
        // Zero worker threads at creation: configuration only.
        *out = ctx;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status context_create(plf_context** out) noexcept {
    return create_with_limits(1, PLF_MAX_PENDING_TASKS, PLF_MAX_TRACKED_TASKS, out);
}
plf_status context_create_ex(const plf_context_options* options, plf_context** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    if (!options || options->struct_size < sizeof(plf_context_options) ||
        options->worker_count == 0 || options->worker_count > PLF_MAX_WORKERS ||
        options->max_pending_tasks == 0 ||
        options->max_pending_tasks > PLF_MAX_CONFIGURED_PENDING_TASKS ||
        options->max_tracked_tasks == 0 ||
        options->max_tracked_tasks > PLF_MAX_CONFIGURED_TRACKED_TASKS)
        return PLF_INVALID_ARGUMENT;
    return create_with_limits(options->worker_count, options->max_pending_tasks,
                              options->max_tracked_tasks, out);
}
void context_destroy(plf_context* ctx) noexcept {
    if (!ctx) return;
    if (current_task_ctx == ctx) std::terminate();
    {
        std::lock_guard lock(ctx->mutex);
        ctx->stopping = true;
    }
    ctx->has_tasks.notify_all();
    if (ctx->workers)
        for (size_t i = 0; i < ctx->max_workers; ++i)
            if (ctx->workers[i].thread.joinable()) ctx->workers[i].thread.join();
    delete ctx;
}
plf_status buffer_allocate(size_t bytes, void** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = std::malloc(bytes ? bytes : 1);
    return *out ? PLF_OK : PLF_OUT_OF_MEMORY;
}
void buffer_release(void* ptr) noexcept { std::free(ptr); }
plf_status config_set(plf_context* ctx, plf_string_view key, plf_string_view value) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !valid_string(value)) return PLF_INVALID_ARGUMENT;
    try {
        auto k = string_copy(key);
        auto v = string_copy(value);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        // Commit the replacement before removing the previous typed value.
        ctx->config.insert_or_assign(k, std::move(v));
        ctx->typed_config.erase(k);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status config_get(plf_context* ctx, plf_string_view key, char* out, size_t capacity, size_t* required) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !required || (capacity && !out)) return PLF_INVALID_ARGUMENT;
    *required = 0;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        const auto it = ctx->config.find(k);
        if (it == ctx->config.end()) return ctx->typed_config.contains(k) ? PLF_INCOMPATIBLE_TYPE : PLF_NOT_FOUND;
        if (it->second.size() == std::numeric_limits<size_t>::max()) return PLF_INVALID_STATE;
        *required = it->second.size() + 1; // includes NUL
        if (capacity < *required) return PLF_BUFFER_TOO_SMALL;
        std::copy(it->second.begin(), it->second.end(), out);
        out[it->second.size()] = '\0';
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_register(plf_context* ctx, plf_string_view key, void* instance) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !instance) return PLF_INVALID_ARGUMENT;
    try {
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->versioned_services.contains(k)) return PLF_ALREADY_EXISTS;
        return ctx->services.emplace(std::move(k), instance).second ? PLF_OK : PLF_ALREADY_EXISTS;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_lookup(plf_context* ctx, plf_string_view key, void** out) noexcept {
    if (!ctx || !out || !valid_string(key) || !key.size) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        auto it = ctx->services.find(k);
        if (it == ctx->services.end()) return ctx->versioned_services.contains(k) ? PLF_INCOMPATIBLE_SERVICE : PLF_NOT_FOUND;
        *out = it->second;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_unregister(plf_context* ctx, plf_string_view key) noexcept {
    if (!ctx || !valid_string(key) || !key.size) return PLF_INVALID_ARGUMENT;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        if (ctx->versioned_services.contains(k)) return PLF_INCOMPATIBLE_SERVICE;
        const auto it = ctx->services.find(k);
        if (it == ctx->services.end()) return PLF_NOT_FOUND;
        ctx->services.erase(it);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status event_subscribe(plf_context* ctx, uint64_t type, plf_event_handler handler, void* user, uint64_t* id) noexcept {
    if (!ctx || !handler || !id) return PLF_INVALID_ARGUMENT;
    *id = 0;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->next_subscription == 0) return PLF_INVALID_STATE; // monotonic id exhausted
        const auto next = ctx->next_subscription;
        ctx->subscriptions.push_back({next, type, handler, user});
        ++ctx->next_subscription;
        *id = next;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status event_unsubscribe(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    auto it = std::find_if(ctx->subscriptions.begin(), ctx->subscriptions.end(), [&](const Subscription& s) { return s.id == id; });
    if (it == ctx->subscriptions.end()) return PLF_NOT_FOUND;
    ctx->subscriptions.erase(it);
    return PLF_OK;
}
plf_status event_publish(plf_context* ctx, const plf_event* event) noexcept {
    if (!ctx || !event || (event->size && !event->data)) return PLF_INVALID_ARGUMENT;
    try {
        HandlerSnapshot handlers;
        {
            std::lock_guard lock(ctx->mutex);
            if (ctx->stopping) return PLF_SHUTTING_DOWN;
            for (const auto& s : ctx->subscriptions) if (s.type == event->type) handlers.push_back(s);
            size_t reserved = 0;
            try {
                for (size_t index = 0; index < handlers.size(); ++index) {
                    const auto& s = handlers[index];
                    ++ctx->event_inflight[s.id];
                    ++reserved;
                }
            } catch (...) {
                for (size_t i = 0; i < reserved; ++i) {
                    auto it = ctx->event_inflight.find(handlers[i].id);
                    if (it != ctx->event_inflight.end() && --it->second == 0) {
                        ctx->event_inflight.erase(it);
                        ctx->event_quiesced.notify_all();
                    }
                }
                throw;
            }
        }
        // Dispatch synchronous without holding lock: callbacks may reenter Foundation.
        // Concurrent unsubscribe does not cancel callbacks already snapshotted.
        plf_status outcome = PLF_OK;
        for (size_t index = 0; index < handlers.size(); ++index) {
            const auto& s = handlers[index];
            {
                auto* prior_ctx = current_event_ctx;
                auto prior_subscription = current_subscription_id;
                current_event_ctx = ctx;
                current_subscription_id = s.id;
                try { s.handler(s.user, event); } catch (...) { outcome = PLF_INTERNAL_ERROR; }
                current_event_ctx = prior_ctx;
                current_subscription_id = prior_subscription;
            }
            std::lock_guard lock(ctx->mutex);
            auto it = ctx->event_inflight.find(s.id);
            if (it != ctx->event_inflight.end() && --it->second == 0) {
                ctx->event_inflight.erase(it);
                ctx->event_quiesced.notify_all();
            }
        }
        return outcome;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_submit(plf_context* ctx, plf_task_handler handler, void* user) noexcept {
    if (!ctx || !handler) return PLF_INVALID_ARGUMENT;
    try {
        {
            std::lock_guard lock(ctx->mutex);
            if (ctx->stopping) return PLF_SHUTTING_DOWN;
            if (ctx->tasks.size() >= ctx->max_pending_tasks) {
                if (ctx->metrics_enabled) ++ctx->metrics.rejected_tasks;
                return PLF_QUEUE_FULL;
            }
            ctx->tasks.push_back({handler, nullptr, nullptr, user, 0});
            if (ctx->metrics_enabled) ++ctx->metrics.submitted_tasks;
            if (ctx->idle_min_ms != ctx->idle_max_ms)
                ctx->recent_peak_pending = std::max(ctx->recent_peak_pending, ctx->tasks.size());
            if (ctx->metrics_enabled)
            ctx->metrics.peak_pending_tasks = std::max<uint64_t>(
                ctx->metrics.peak_pending_tasks, ctx->tasks.size());
            if (!activate_workers_locked(ctx)) {
                ctx->tasks.pop_back();
                if (ctx->metrics_enabled) --ctx->metrics.submitted_tasks;
                return PLF_INTERNAL_ERROR;
            }
        }
        ctx->has_tasks.notify_one();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_wait_idle(plf_context* ctx) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    if (current_task_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    ctx->idle.wait(lock, [&] { return ctx->tasks.empty() && ctx->running == 0; });
    return PLF_OK;
}
plf_status logger_set(plf_context* ctx, plf_log_handler handler, void* user) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    if (ctx->stopping) return PLF_SHUTTING_DOWN;
    ctx->logger = handler;
    ctx->logger_user = user;
    return PLF_OK;
}
plf_status log_emit(plf_context* ctx, const plf_log_record* record) noexcept {
    if (!ctx || !record || !valid_string(record->category) || !valid_string(record->message)) return PLF_INVALID_ARGUMENT;
    plf_log_handler handler;
    void* user;
    {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        handler = ctx->logger;
        user = ctx->logger_user;
        if (handler) ++ctx->logs_inflight;
    }
    if (!handler) return PLF_OK;
    auto* prior_ctx = current_log_ctx;
    current_log_ctx = ctx;
    plf_status result = PLF_OK;
    try { handler(user, record); } catch (...) { result = PLF_INTERNAL_ERROR; }
    current_log_ctx = prior_ctx;
    {
        std::lock_guard lock(ctx->mutex);
        --ctx->logs_inflight;
        ctx->log_quiesced.notify_all();
    }
    return result;
}

/* ABI 1.1: bounded observable tasks, no ID reuse and no forced interruption. */
plf_status task_submit_ex(plf_context* ctx, plf_task_handler_ex handler, void* user,
                          uint64_t* out) noexcept {
    if (!ctx || !handler || !out) return PLF_INVALID_ARGUMENT;
    *out = 0;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->tasks.size() >= ctx->max_pending_tasks ||
            ctx->task_records.size() >= ctx->max_tracked_tasks) {
            if (ctx->metrics_enabled) ++ctx->metrics.rejected_tasks;
            return PLF_QUEUE_FULL;
        }
        if (ctx->next_task_id == 0) return PLF_INVALID_STATE;
        const auto id = ctx->next_task_id;
        ctx->task_records.emplace(id, TaskRecord{PLF_TASK_PENDING, PLF_OK, false, false});
        try {
            ctx->tasks.push_back({nullptr, handler, nullptr, user, id});
        } catch (...) { ctx->task_records.erase(id); throw; }
        if (ctx->metrics_enabled) ++ctx->metrics.submitted_tasks;
            if (ctx->idle_min_ms != ctx->idle_max_ms)
                ctx->recent_peak_pending = std::max(ctx->recent_peak_pending, ctx->tasks.size());
            if (ctx->metrics_enabled)
            ctx->metrics.peak_pending_tasks = std::max<uint64_t>(
                ctx->metrics.peak_pending_tasks, ctx->tasks.size());
            if (!activate_workers_locked(ctx)) {
            ctx->tasks.pop_back();
            ctx->task_records.erase(id);
            if (ctx->metrics_enabled) --ctx->metrics.submitted_tasks;
            return PLF_INTERNAL_ERROR;
        }
        ++ctx->next_task_id;
        *out = id;
        ctx->has_tasks.notify_one();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_cancel(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    const auto record = ctx->task_records.find(id);
    if (record == ctx->task_records.end()) return PLF_NOT_FOUND;
    if (record->second.state != PLF_TASK_PENDING) return PLF_INVALID_STATE;
    const auto pending = std::find_if(ctx->tasks.begin(), ctx->tasks.end(),
                                     [id](const Task& task) { return task.id == id; });
    if (pending == ctx->tasks.end()) return PLF_INVALID_STATE;
    ctx->tasks.erase(pending);
    record->second = {PLF_TASK_CANCELLED, PLF_CANCELLED, false, false};
    if (ctx->metrics_enabled) ++ctx->metrics.cancelled_tasks;
    ctx->task_done.notify_all();
    if (ctx->tasks.empty() && ctx->running == 0) ctx->idle.notify_all();
    return PLF_OK;
}
plf_status task_get(plf_context* ctx, uint64_t id, plf_task_state* state,
                    plf_status* result) noexcept {
    if (!ctx || !id || !state || !result) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    const auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    *state = it->second.state;
    *result = it->second.result;
    return PLF_OK;
}
plf_status task_wait(plf_context* ctx, uint64_t id, plf_status* result) noexcept {
    if (!ctx || !id || !result) return PLF_INVALID_ARGUMENT;
    if (current_task_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    if (!ctx->task_records.contains(id)) return PLF_NOT_FOUND;
    ctx->task_done.wait(lock, [&] {
        const auto it = ctx->task_records.find(id);
        return it == ctx->task_records.end() ||
               (it->second.state != PLF_TASK_PENDING && it->second.state != PLF_TASK_RUNNING);
    });
    const auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    *result = it->second.result;
    return PLF_OK;
}
plf_status task_release(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    const auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    if (it->second.state == PLF_TASK_RUNNING || it->second.state == PLF_TASK_PENDING)
        return PLF_INVALID_STATE;
    ctx->task_records.erase(it);
    ctx->task_done.notify_all();
    return PLF_OK;
}
plf_status event_schema_register(plf_context* ctx, uint64_t type, uint32_t major,
                                 uint32_t minor, size_t payload_size) noexcept {
    if (!ctx || !major) return PLF_INVALID_ARGUMENT;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        return ctx->event_schemas.emplace(type, EventSchema{major, minor, payload_size}).second
            ? PLF_OK : PLF_ALREADY_EXISTS;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status event_publish_typed(plf_context* ctx, const plf_typed_event* event) noexcept {
    if (!ctx || !event || (event->size && !event->data)) return PLF_INVALID_ARGUMENT;
    {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        const auto it = ctx->event_schemas.find(event->type);
        if (it == ctx->event_schemas.end()) return PLF_NOT_FOUND;
        const auto& s = it->second;
        if (s.major != event->schema_major || event->schema_minor > s.minor ||
            s.payload_size != event->size) return PLF_INCOMPATIBLE_SCHEMA;
    }
    const plf_event raw{event->type, event->data, event->size};
    return event_publish(ctx, &raw);
}
plf_status config_erase(plf_context* ctx, plf_string_view key) noexcept {
    if (!ctx || !valid_string(key) || !key.size) return PLF_INVALID_ARGUMENT;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        size_t removed = 0;
        if (auto it = ctx->config.find(k); it != ctx->config.end()) {
            ctx->config.erase(it);
            ++removed;
        }
        if (auto it = ctx->typed_config.find(k); it != ctx->typed_config.end()) {
            ctx->typed_config.erase(it);
            ++removed;
        }
        return removed ? PLF_OK : PLF_NOT_FOUND;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}


/* ABI 1.2: typed scalar config remains in-memory, no persistence. */
plf_status config_set_typed(plf_context* ctx, plf_string_view key,
                            const plf_config_value* value) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !value || value->reserved ||
        (value->kind != PLF_CONFIG_BOOL && value->kind != PLF_CONFIG_I64 &&
         value->kind != PLF_CONFIG_F64) ||
        (value->kind == PLF_CONFIG_BOOL && value->data.boolean > 1) ||
        (value->kind == PLF_CONFIG_F64 && !std::isfinite(value->data.f64)))
        return PLF_INVALID_ARGUMENT;
    try {
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        ctx->typed_config.insert_or_assign(k, *value);
        ctx->config.erase(k);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status config_get_typed(plf_context* ctx, plf_string_view key,
                            plf_config_value* out) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !out) return PLF_INVALID_ARGUMENT;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        auto it = ctx->typed_config.find(k);
        if (it == ctx->typed_config.end())
            return ctx->config.contains(k) ? PLF_INCOMPATIBLE_TYPE : PLF_NOT_FOUND;
        *out = it->second;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_register_versioned(plf_context* ctx, plf_string_view key, void* instance,
                                       uint32_t major, uint32_t minor) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !instance || !major)
        return PLF_INVALID_ARGUMENT;
    try {
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->services.contains(k)) return PLF_ALREADY_EXISTS;
        return ctx->versioned_services.emplace(std::move(k), ServiceSlot{instance, major, minor, 0}).second
            ? PLF_OK : PLF_ALREADY_EXISTS;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_acquire(plf_context* ctx, plf_string_view key, uint32_t major,
                           uint32_t min_minor, void** instance, uint64_t* loan_id) noexcept {
    if (!ctx || !valid_string(key) || !key.size || !major || !instance || !loan_id)
        return PLF_INVALID_ARGUMENT;
    *instance = nullptr;
    *loan_id = 0;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        auto it = ctx->versioned_services.find(k);
        if (it == ctx->versioned_services.end())
            return ctx->services.contains(k) ? PLF_INCOMPATIBLE_SERVICE : PLF_NOT_FOUND;
        if (it->second.major != major || it->second.minor < min_minor)
            return PLF_INCOMPATIBLE_SERVICE;
        if (ctx->next_service_loan == 0) return PLF_INVALID_STATE;
        const auto id = ctx->next_service_loan;
        ctx->service_loans.emplace(id, it->first);
        ++it->second.loans;
        ++ctx->next_service_loan;
        *instance = it->second.instance;
        *loan_id = id;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status service_release(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    const auto it = ctx->service_loans.find(id);
    if (it == ctx->service_loans.end()) return PLF_NOT_FOUND;
    const auto slot = ctx->versioned_services.find(it->second);
    if (slot != ctx->versioned_services.end()) --slot->second.loans;
    ctx->service_loans.erase(it);
    return PLF_OK;
}
plf_status service_unregister_versioned(plf_context* ctx, plf_string_view key) noexcept {
    if (!ctx || !valid_string(key) || !key.size) return PLF_INVALID_ARGUMENT;
    try {
        const auto k = std::string_view(key.data, key.size);
        std::lock_guard lock(ctx->mutex);
        auto it = ctx->versioned_services.find(k);
        if (it == ctx->versioned_services.end())
            return ctx->services.contains(k) ? PLF_INCOMPATIBLE_SERVICE : PLF_NOT_FOUND;
        if (it->second.loans) return PLF_INVALID_STATE;
        ctx->versioned_services.erase(it);
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_submit_cooperative(plf_context* ctx, plf_task_handler_coop handler,
                                    void* user, uint64_t* id) noexcept {
    if (!ctx || !handler || !id) return PLF_INVALID_ARGUMENT;
    *id = 0;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->tasks.size() >= ctx->max_pending_tasks ||
            ctx->task_records.size() >= ctx->max_tracked_tasks) {
            if (ctx->metrics_enabled) ++ctx->metrics.rejected_tasks;
            return PLF_QUEUE_FULL;
        }
        if (ctx->next_task_id == 0) return PLF_INVALID_STATE;
        const auto next = ctx->next_task_id;
        ctx->task_records.emplace(next, TaskRecord{PLF_TASK_PENDING, PLF_OK, false, true});
        try {
            ctx->tasks.push_back({nullptr, nullptr, handler, user, next});
        } catch (...) { ctx->task_records.erase(next); throw; }
        if (ctx->metrics_enabled) ++ctx->metrics.submitted_tasks;
            if (ctx->idle_min_ms != ctx->idle_max_ms)
                ctx->recent_peak_pending = std::max(ctx->recent_peak_pending, ctx->tasks.size());
            if (ctx->metrics_enabled)
            ctx->metrics.peak_pending_tasks = std::max<uint64_t>(
                ctx->metrics.peak_pending_tasks, ctx->tasks.size());
            if (!activate_workers_locked(ctx)) {
            ctx->tasks.pop_back();
            ctx->task_records.erase(next);
            if (ctx->metrics_enabled) --ctx->metrics.submitted_tasks;
            return PLF_INTERNAL_ERROR;
        }
        ++ctx->next_task_id;
        *id = next;
        ctx->has_tasks.notify_one();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_cancel_request(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    if (it->second.state == PLF_TASK_PENDING) {
        const auto pending = std::find_if(ctx->tasks.begin(), ctx->tasks.end(),
                                          [id](const Task& t) { return t.id == id; });
        if (pending == ctx->tasks.end()) return PLF_INVALID_STATE;
        ctx->tasks.erase(pending);
        it->second.state = PLF_TASK_CANCELLED;
        it->second.result = PLF_CANCELLED;
        if (ctx->metrics_enabled) ++ctx->metrics.cancelled_tasks;
        ctx->task_done.notify_all();
        if (ctx->tasks.empty() && ctx->running == 0) ctx->idle.notify_all();
        return PLF_OK;
    }
    if (it->second.state != PLF_TASK_RUNNING || !it->second.cooperative)
        return PLF_INVALID_STATE;
    it->second.cancel_requested = true;
    return PLF_OK;
}
plf_status task_cancel_requested(plf_context* ctx, uint64_t id, uint32_t* requested) noexcept {
    if (!ctx || !id || !requested) return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    const auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    if (!it->second.cooperative) return PLF_INVALID_STATE;
    *requested = it->second.cancel_requested ? 1u : 0u;
    return PLF_OK;
}
plf_status event_unsubscribe_wait(plf_context* ctx, uint64_t id) noexcept {
    if (!ctx || !id) return PLF_INVALID_ARGUMENT;
    // Quiescent waits from any nested callback can deadlock across contexts.
    if (current_event_ctx || current_log_ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    const auto it = std::find_if(ctx->subscriptions.begin(), ctx->subscriptions.end(),
                                 [id](const Subscription& s) { return s.id == id; });
    if (it == ctx->subscriptions.end() && !ctx->event_inflight.contains(id))
        return PLF_NOT_FOUND;
    if (it != ctx->subscriptions.end()) ctx->subscriptions.erase(it);
    ctx->event_quiesced.wait(lock, [&] { return !ctx->event_inflight.contains(id); });
    return PLF_OK;
}
plf_status logger_clear_wait(plf_context* ctx) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    if (current_event_ctx || current_log_ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    ctx->logger = nullptr;
    ctx->logger_user = nullptr;
    ctx->log_quiesced.wait(lock, [&] { return ctx->logs_inflight == 0; });
    return PLF_OK;
}

/* ABI 1.3: stable highest-priority-first queue, no preemption. */
plf_status task_submit_priority(plf_context* ctx, plf_task_handler_ex handler,
                                void* user, uint32_t priority, uint64_t* out) noexcept {
    if (!ctx || !handler || !out || priority > 3) return PLF_INVALID_ARGUMENT;
    *out = 0;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (ctx->tasks.size() >= ctx->max_pending_tasks ||
            ctx->task_records.size() >= ctx->max_tracked_tasks) {
            if (ctx->metrics_enabled) ++ctx->metrics.rejected_tasks;
            return PLF_QUEUE_FULL;
        }
        if (ctx->next_task_id == 0) return PLF_INVALID_STATE;
        const auto id = ctx->next_task_id;
        ctx->task_records.emplace(id, TaskRecord{PLF_TASK_PENDING, PLF_OK, false, false});
        try {
            const auto pos = priority == 0 ? ctx->tasks.end() :
                std::find_if(ctx->tasks.begin(), ctx->tasks.end(),
                    [priority](const Task& task) { return task.priority < priority; });
            const auto inserted = ctx->tasks.insert(
                pos, Task{nullptr, handler, nullptr, user, id, priority});
            if (ctx->metrics_enabled) ++ctx->metrics.submitted_tasks;
            if (ctx->idle_min_ms != ctx->idle_max_ms)
                ctx->recent_peak_pending = std::max(ctx->recent_peak_pending, ctx->tasks.size());
            if (ctx->metrics_enabled)
            ctx->metrics.peak_pending_tasks = std::max<uint64_t>(
                ctx->metrics.peak_pending_tasks, ctx->tasks.size());
            if (!activate_workers_locked(ctx)) {
                ctx->tasks.erase(inserted);
                ctx->task_records.erase(id);
                if (ctx->metrics_enabled) --ctx->metrics.submitted_tasks;
                return PLF_INTERNAL_ERROR;
            }
        } catch (...) {
            ctx->task_records.erase(id);
            throw;
        }
        ++ctx->next_task_id;
        *out = id;
        ctx->has_tasks.notify_one();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_wait_for(plf_context* ctx, uint64_t id, uint32_t timeout_ms,
                         plf_status* result) noexcept {
    if (!ctx || !id || !result) return PLF_INVALID_ARGUMENT;
    if (current_task_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    if (!ctx->task_records.contains(id)) return PLF_NOT_FOUND;
    if (!ctx->task_done.wait_for(lock, std::chrono::milliseconds(timeout_ms), [&] {
        auto it = ctx->task_records.find(id);
        return it == ctx->task_records.end() ||
            (it->second.state != PLF_TASK_PENDING && it->second.state != PLF_TASK_RUNNING);
    })) return PLF_TIMEOUT;
    auto it = ctx->task_records.find(id);
    if (it == ctx->task_records.end()) return PLF_NOT_FOUND;
    *result = it->second.result;
    return PLF_OK;
}
plf_status task_wait_idle_for(plf_context* ctx, uint32_t timeout_ms) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    if (current_task_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    return ctx->idle.wait_for(lock, std::chrono::milliseconds(timeout_ms), [&] {
        return ctx->tasks.empty() && ctx->running == 0;
    }) ? PLF_OK : PLF_TIMEOUT;
}
plf_status runtime_stats(plf_context* ctx, plf_runtime_stats* out) noexcept {
    if (!ctx || !out || out->struct_size < sizeof(plf_runtime_stats))
        return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    size_t events = 0;
    for (const auto& entry : ctx->event_inflight) events += entry.second;
    *out = plf_runtime_stats{
        static_cast<uint32_t>(sizeof(plf_runtime_stats)),
        static_cast<uint32_t>(ctx->live_workers),
        static_cast<uint64_t>(ctx->tasks.size()),
        static_cast<uint64_t>(ctx->running),
        static_cast<uint64_t>(ctx->task_records.size()),
        static_cast<uint64_t>(ctx->subscriptions.size()),
        static_cast<uint64_t>(events),
        static_cast<uint64_t>(ctx->logs_inflight)
    };
    return PLF_OK;
}

/* ABI 1.4: policy is optional and never exceeds creation-time resource caps. */
plf_status runtime_policy_apply(plf_context* ctx, const plf_runtime_policy* p) noexcept {
    if (!ctx || !p || p->struct_size < sizeof(plf_runtime_policy) ||
        (p->flags & ~PLF_RUNTIME_METRICS_ENABLE) ||
        !p->worker_limit || !p->max_pending_tasks || !p->max_tracked_tasks ||
        p->idle_min_ms > p->idle_max_ms || p->idle_max_ms > 60000 ||
        p->fairness_quantum > 64) return PLF_INVALID_ARGUMENT;
    {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (p->worker_limit > ctx->max_workers ||
            p->max_pending_tasks > ctx->initial_pending_limit ||
            p->max_tracked_tasks > ctx->initial_tracked_limit)
            return PLF_INVALID_ARGUMENT;
        const bool enable_metrics = (p->flags & PLF_RUNTIME_METRICS_ENABLE) != 0;
        if (enable_metrics && !ctx->metrics_enabled)
            ctx->metrics = plf_runtime_metrics{sizeof(plf_runtime_metrics), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        ctx->metrics_enabled = enable_metrics;
        ctx->worker_limit = p->worker_limit;
        ctx->max_pending_tasks = p->max_pending_tasks;
        ctx->max_tracked_tasks = p->max_tracked_tasks;
        ctx->idle_min_ms = p->idle_min_ms;
        ctx->idle_max_ms = p->idle_max_ms;
        ctx->idle_delay_ms = idle_delay_locked(ctx);
        ctx->fairness_quantum = p->fairness_quantum;
        ctx->high_priority_streak = 0;
    }
    ctx->has_tasks.notify_all();
    return PLF_OK;
}
plf_status runtime_metrics(plf_context* ctx, plf_runtime_metrics* out) noexcept {
    if (!ctx || !out || out->struct_size < sizeof(plf_runtime_metrics))
        return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    *out = ctx->metrics;
    return PLF_OK;
}

/* ABI 1.5: lifecycle state is derived under the context lock.
 * Purely a snapshot: it never schedules work or creates a monitoring thread. */
plf_status runtime_lifecycle(plf_context* ctx, plf_lifecycle_snapshot* out) noexcept {
    if (!ctx || !out || out->struct_size < sizeof(plf_lifecycle_snapshot))
        return PLF_INVALID_ARGUMENT;
    std::lock_guard lock(ctx->mutex);
    plf_lifecycle_state phase = PLF_LIFECYCLE_DORMANT;
    if (ctx->stopping) phase = PLF_LIFECYCLE_STOPPING;
    else if (!ctx->tasks.empty() || ctx->running ||
             !ctx->event_inflight.empty() || ctx->logs_inflight)
        phase = PLF_LIFECYCLE_ACTIVE;
    else if (ctx->live_workers) phase = PLF_LIFECYCLE_COOLDOWN;
    else if (ctx->workers) phase = PLF_LIFECYCLE_QUIESCENT;
    *out = plf_lifecycle_snapshot{
        static_cast<uint32_t>(sizeof(plf_lifecycle_snapshot)),
        phase, ctx->workers ? 1u : 0u, 0u,
        static_cast<uint64_t>(ctx->live_workers)
    };
    return PLF_OK;
}
plf_status runtime_trim(plf_context* ctx, uint32_t flags) noexcept {
    if (!ctx || !flags || (flags & ~PLF_TRIM_ALL))
        return PLF_INVALID_ARGUMENT;
    if (current_task_ctx == ctx || current_event_ctx || current_log_ctx)
        return PLF_INVALID_STATE;
    try {
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        if (!ctx->tasks.empty() || ctx->running || ctx->live_workers ||
            !ctx->event_inflight.empty() || ctx->logs_inflight)
            return PLF_INVALID_STATE;
        // Construction of an empty deque can allocate. This C ABI is noexcept:
        // propagate allocation failure as a status, never std::terminate().
        // A failure after an earlier trim operation may leave fewer resources
        // allocated; caller-owned task results and service state stay intact.
        if ((flags & PLF_TRIM_WORKERS) && ctx->workers) {
            for (size_t i = 0; i < ctx->max_workers; ++i) {
                auto& slot = ctx->workers[i];
                if (slot.thread.joinable()) {
                    slot.join_safe.wait(false, std::memory_order_acquire);
                    slot.thread.join();
                }
            }
            ctx->workers.reset();
        }
        if (flags & PLF_TRIM_TASK_QUEUE) {
            std::deque<Task> fresh;
            ctx->tasks.swap(fresh);
            ctx->high_priority_streak = 0;
            ctx->recent_peak_pending = 0;
        }
        if (flags & PLF_TRIM_EMPTY_MAPS) {
            if (ctx->task_records.empty()) {
                decltype(ctx->task_records) fresh;
                ctx->task_records.swap(fresh);
            }
            if (ctx->event_inflight.empty()) {
                decltype(ctx->event_inflight) fresh;
                ctx->event_inflight.swap(fresh);
            }
            if (ctx->service_loans.empty()) {
                decltype(ctx->service_loans) fresh;
                ctx->service_loans.swap(fresh);
            }
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}

/* ABI 1.6: fixed-capacity scratch reuse, one malloc, no hidden global pool.
 * Callers serialize arena operations and own every returned pointer lifetime. */
plf_status arena_create(size_t capacity, plf_arena** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    constexpr size_t max_alignment = 4096;
    constexpr size_t padding = max_alignment - 1;
    if (!capacity || capacity > std::numeric_limits<size_t>::max() -
            sizeof(plf_arena) - padding) return PLF_INVALID_ARGUMENT;
    void* block = std::malloc(sizeof(plf_arena) + capacity + padding);
    if (!block) return PLF_OUT_OF_MEMORY;
    void* candidate = static_cast<unsigned char*>(block) + sizeof(plf_arena);
    size_t space = capacity + padding;
    void* aligned = std::align(max_alignment, capacity, candidate, space);
    if (!aligned) {
        std::free(block);
        return PLF_INTERNAL_ERROR;
    }
    *out = new (block) plf_arena{capacity, 0, static_cast<unsigned char*>(aligned)};
    return PLF_OK;
}
plf_status arena_allocate(plf_arena* arena, size_t bytes,
                          size_t alignment, void** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    if (!arena || !alignment || alignment > 4096 ||
        (alignment & (alignment - 1))) return PLF_INVALID_ARGUMENT;
    const auto needed = bytes ? bytes : 1u;
    const auto rounded = (arena->used + alignment - 1) & ~(alignment - 1);
    if (rounded > arena->capacity || needed > arena->capacity - rounded)
        return PLF_OUT_OF_MEMORY;
    *out = arena->aligned_base + rounded;
    arena->used = rounded + needed;
    return PLF_OK;
}
plf_status arena_reset(plf_arena* arena) noexcept {
    if (!arena) return PLF_INVALID_ARGUMENT;
    arena->used = 0;
    return PLF_OK;
}
plf_status arena_stats(plf_arena* arena, plf_arena_stats* out) noexcept {
    if (!arena || !out || out->struct_size < sizeof(plf_arena_stats))
        return PLF_INVALID_ARGUMENT;
    *out = plf_arena_stats{static_cast<uint32_t>(sizeof(plf_arena_stats)), 0,
                           static_cast<uint64_t>(arena->capacity),
                           static_cast<uint64_t>(arena->used)};
    return PLF_OK;
}
void arena_destroy(plf_arena* arena) noexcept {
    std::free(arena);
}

const char* status_name(plf_status status) noexcept {
    switch (status) {
        case PLF_OK: return "ok";
        case PLF_INVALID_ARGUMENT: return "invalid_argument";
        case PLF_OUT_OF_MEMORY: return "out_of_memory";
        case PLF_NOT_FOUND: return "not_found";
        case PLF_ALREADY_EXISTS: return "already_exists";
        case PLF_BUFFER_TOO_SMALL: return "buffer_too_small";
        case PLF_SHUTTING_DOWN: return "shutting_down";
        case PLF_QUEUE_FULL: return "queue_full";
        case PLF_INVALID_STATE: return "invalid_state";
        case PLF_INTERNAL_ERROR: return "internal_error";
        case PLF_CANCELLED: return "cancelled";
        case PLF_TASK_FAILED: return "task_failed";
        case PLF_INCOMPATIBLE_SCHEMA: return "incompatible_schema";
        case PLF_INCOMPATIBLE_SERVICE: return "incompatible_service";
        case PLF_INCOMPATIBLE_TYPE: return "incompatible_type";
        case PLF_TIMEOUT: return "timeout";
        default: return "unknown";
    }
}
const plf_api_v1 API = {
    static_cast<uint32_t>(sizeof(plf_api_v1)), PLF_ABI_MAJOR, PLF_ABI_MINOR,
    context_create, context_destroy, buffer_allocate, buffer_release, config_set, config_get,
    service_register, service_lookup, service_unregister, event_subscribe, event_unsubscribe,
    event_publish, task_submit, task_wait_idle, logger_set, log_emit, status_name,
    task_submit_ex, task_cancel, task_get, task_wait, task_release,
    event_schema_register, event_publish_typed, config_erase,
    config_set_typed, config_get_typed, service_register_versioned, service_acquire,
    service_release, service_unregister_versioned, task_submit_cooperative,
    task_cancel_request, task_cancel_requested, event_unsubscribe_wait, logger_clear_wait,
    context_create_ex, task_submit_priority, task_wait_for, task_wait_idle_for, runtime_stats,
    runtime_policy_apply, runtime_metrics, runtime_lifecycle, runtime_trim,
    arena_create, arena_allocate, arena_reset, arena_stats, arena_destroy
};
} // namespace

/* Preserve legacy ABI 1.0 strict struct_size checks as well as field offsets.
 * The v1.0 view is provider-owned and never advertises appended pointers.
 */
namespace {
const plf_api_v1 API_1_5 = [] {
    auto table = API;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, arena_create));
    table.minor = 5;
    table.arena_create = nullptr;
    table.arena_allocate = nullptr;
    table.arena_reset = nullptr;
    table.arena_stats = nullptr;
    table.arena_destroy = nullptr;
    return table;
}();
const plf_api_v1 API_1_4 = [] {
    auto table = API_1_5;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, runtime_lifecycle));
    table.minor = 4;
    table.runtime_lifecycle = nullptr;
    table.runtime_trim = nullptr;
    return table;
}();
const plf_api_v1 API_1_3 = [] {
    auto table = API_1_4;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, runtime_policy_apply));
    table.minor = 3;
    table.runtime_policy_apply = nullptr;
    table.runtime_metrics = nullptr;
    return table;
}();
const plf_api_v1 API_1_2 = [] {
    auto table = API_1_3;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, context_create_ex));
    table.minor = 2;
    table.context_create_ex = nullptr;
    table.task_submit_priority = nullptr;
    table.task_wait_for = nullptr;
    table.task_wait_idle_for = nullptr;
    table.runtime_stats = nullptr;
    return table;
}();
const plf_api_v1 API_1_1 = [] {
    auto table = API_1_2;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, config_set_typed));
    table.minor = 1;
    table.config_set_typed = nullptr;
    table.config_get_typed = nullptr;
    table.service_register_versioned = nullptr;
    table.service_acquire = nullptr;
    table.service_release = nullptr;
    table.service_unregister_versioned = nullptr;
    table.task_submit_cooperative = nullptr;
    table.task_cancel_request = nullptr;
    table.task_cancel_requested = nullptr;
    table.event_unsubscribe_wait = nullptr;
    table.logger_clear_wait = nullptr;
    return table;
}();
const plf_api_v1 API_1_0 = [] {
    auto table = API_1_1;
    table.struct_size = static_cast<uint32_t>(offsetof(plf_api_v1, task_submit_ex));
    table.minor = 0;
    table.task_submit_ex = nullptr;
    table.task_cancel = nullptr;
    table.task_get = nullptr;
    table.task_wait = nullptr;
    table.task_release = nullptr;
    table.event_schema_register = nullptr;
    table.event_publish_typed = nullptr;
    table.config_erase = nullptr;
    return table;
}();
}
extern "C" PLF_PUBLIC const plf_api_v1* plf_get_api(uint32_t major, uint32_t min_minor) {
    if (major != PLF_ABI_MAJOR || min_minor > PLF_ABI_MINOR) return nullptr;
    return min_minor == 0 ? &API_1_0 :
        (min_minor == 1 ? &API_1_1 :
         (min_minor == 2 ? &API_1_2 :
          (min_minor == 3 ? &API_1_3 :
           (min_minor == 4 ? &API_1_4 :
            (min_minor == 5 ? &API_1_5 : &API)))));
}
