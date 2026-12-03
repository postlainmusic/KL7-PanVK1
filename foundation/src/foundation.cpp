#include "foundation/abi/postlain_foundation.h"

#include <algorithm>
#include <cmath>
#include <condition_variable>
#include <cstdlib>
#include <deque>
#include <exception>
#include <mutex>
#include <limits>
#include <new>
#include <string>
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
struct Task {
    plf_task_handler handler;
    plf_task_handler_ex handler_ex;
    plf_task_handler_coop handler_coop;
    void* user;
    uint64_t id;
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

struct plf_context {
    std::mutex mutex;
    std::condition_variable has_tasks;
    std::condition_variable idle;
    std::condition_variable task_done;
    std::unordered_map<std::string, std::string> config;
    std::unordered_map<std::string, void*> services;
    std::unordered_map<std::string, ServiceSlot> versioned_services;
    std::unordered_map<uint64_t, std::string> service_loans;
    uint64_t next_service_loan = 1;
    std::unordered_map<std::string, plf_config_value> typed_config;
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
    std::thread worker;
    plf_log_handler logger = nullptr;
    void* logger_user = nullptr;
};

namespace {
thread_local plf_context* current_event_ctx = nullptr;
thread_local uint64_t current_subscription_id = 0;
thread_local plf_context* current_log_ctx = nullptr;
constexpr bool valid_string(plf_string_view text) noexcept {
    return (text.data != nullptr || text.size == 0);
}
std::string string_copy(plf_string_view text) {
    return text.size ? std::string(text.data, text.size) : std::string();
}
void worker_main(plf_context* ctx) noexcept {
    for (;;) {
        Task task{};
        {
            std::unique_lock lock(ctx->mutex);
            ctx->has_tasks.wait(lock, [&] { return ctx->stopping || !ctx->tasks.empty(); });
            if (ctx->tasks.empty() && ctx->stopping) return;
            task = ctx->tasks.front();
            ctx->tasks.pop_front();
            ++ctx->running;
            if (task.id) ctx->task_records.at(task.id).state = PLF_TASK_RUNNING;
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
            if (task.id) {
                auto it = ctx->task_records.find(task.id);
                if (it != ctx->task_records.end()) {
                    it->second.state = result == PLF_OK ? PLF_TASK_DONE :
                        (result == PLF_CANCELLED ? PLF_TASK_CANCELLED : PLF_TASK_ERROR);
                    it->second.result = result;
                    ctx->task_done.notify_all();
                }
            }
            if (result != PLF_OK && result != PLF_CANCELLED) {
                error_logger = ctx->logger;
                error_logger_user = ctx->logger_user;
                if (error_logger) ++ctx->logs_inflight;
            }
        }
        if (error_logger) {
            const plf_log_record record{3, {"foundation.task", 15}, {"task_failed", 11}};
            auto* prior_ctx = current_log_ctx;
            current_log_ctx = ctx;
            try { error_logger(error_logger_user, &record); } catch (...) {}
            current_log_ctx = prior_ctx;
            std::lock_guard lock(ctx->mutex);
            --ctx->logs_inflight;
            ctx->log_quiesced.notify_all();
        }
        {
            std::lock_guard lock(ctx->mutex);
            --ctx->running;
            if (ctx->tasks.empty() && ctx->running == 0) ctx->idle.notify_all();
        }
    }
}
plf_status context_create(plf_context** out) noexcept {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    try {
        auto* ctx = new plf_context();
        try { ctx->worker = std::thread(worker_main, ctx); }
        catch (...) { delete ctx; throw; }
        *out = ctx;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
void context_destroy(plf_context* ctx) noexcept {
    if (!ctx) return;
    // External ownership must exclude concurrent API calls and worker callback destruction.
    {
        std::lock_guard lock(ctx->mutex);
        ctx->stopping = true;
    }
    ctx->has_tasks.notify_one();
    if (ctx->worker.joinable()) {
        if (ctx->worker.get_id() == std::this_thread::get_id()) std::terminate();
        ctx->worker.join();
    }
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
        auto k = string_copy(key);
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
        auto k = string_copy(key);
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
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->versioned_services.contains(k)) return PLF_INCOMPATIBLE_SERVICE;
        return ctx->services.erase(k) ? PLF_OK : PLF_NOT_FOUND;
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
        std::vector<Subscription> handlers;
        {
            std::lock_guard lock(ctx->mutex);
            if (ctx->stopping) return PLF_SHUTTING_DOWN;
            for (const auto& s : ctx->subscriptions) if (s.type == event->type) handlers.push_back(s);
            size_t reserved = 0;
            try {
                for (const auto& s : handlers) {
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
        for (const auto& s : handlers) {
            if (outcome == PLF_OK) {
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
            if (ctx->tasks.size() >= PLF_MAX_PENDING_TASKS) return PLF_QUEUE_FULL;
            ctx->tasks.push_back({handler, nullptr, nullptr, user, 0});
        }
        ctx->has_tasks.notify_one();
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
plf_status task_wait_idle(plf_context* ctx) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    if (ctx->worker.get_id() == std::this_thread::get_id()) return PLF_INVALID_STATE;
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
        if (ctx->tasks.size() >= PLF_MAX_PENDING_TASKS) return PLF_QUEUE_FULL;
        if (ctx->task_records.size() >= PLF_MAX_TRACKED_TASKS) return PLF_QUEUE_FULL;
        if (ctx->next_task_id == 0) return PLF_INVALID_STATE;
        const auto id = ctx->next_task_id;
        ctx->task_records.emplace(id, TaskRecord{PLF_TASK_PENDING, PLF_OK, false, false});
        try { ctx->tasks.push_back({nullptr, handler, nullptr, user, id}); }
        catch (...) { ctx->task_records.erase(id); throw; }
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
    if (ctx->worker.get_id() == std::this_thread::get_id()) return PLF_INVALID_STATE;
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
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        const auto removed = ctx->config.erase(k) + ctx->typed_config.erase(k);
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
        auto k = string_copy(key);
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
        auto k = string_copy(key);
        std::lock_guard lock(ctx->mutex);
        if (ctx->stopping) return PLF_SHUTTING_DOWN;
        auto it = ctx->versioned_services.find(k);
        if (it == ctx->versioned_services.end())
            return ctx->services.contains(k) ? PLF_INCOMPATIBLE_SERVICE : PLF_NOT_FOUND;
        if (it->second.major != major || it->second.minor < min_minor)
            return PLF_INCOMPATIBLE_SERVICE;
        if (ctx->next_service_loan == 0) return PLF_INVALID_STATE;
        const auto id = ctx->next_service_loan;
        ctx->service_loans.emplace(id, k);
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
        auto k = string_copy(key);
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
        if (ctx->tasks.size() >= PLF_MAX_PENDING_TASKS ||
            ctx->task_records.size() >= PLF_MAX_TRACKED_TASKS) return PLF_QUEUE_FULL;
        if (ctx->next_task_id == 0) return PLF_INVALID_STATE;
        const auto next = ctx->next_task_id;
        ctx->task_records.emplace(next, TaskRecord{PLF_TASK_PENDING, PLF_OK, false, true});
        try { ctx->tasks.push_back({nullptr, nullptr, handler, user, next}); }
        catch (...) { ctx->task_records.erase(next); throw; }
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
    if (current_event_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    const auto it = std::find_if(ctx->subscriptions.begin(), ctx->subscriptions.end(),
                                 [id](const Subscription& s) { return s.id == id; });
    if (it == ctx->subscriptions.end()) return PLF_NOT_FOUND;
    ctx->subscriptions.erase(it);
    ctx->event_quiesced.wait(lock, [&] { return !ctx->event_inflight.contains(id); });
    return PLF_OK;
}
plf_status logger_clear_wait(plf_context* ctx) noexcept {
    if (!ctx) return PLF_INVALID_ARGUMENT;
    if (current_log_ctx == ctx) return PLF_INVALID_STATE;
    std::unique_lock lock(ctx->mutex);
    ctx->logger = nullptr;
    ctx->logger_user = nullptr;
    ctx->log_quiesced.wait(lock, [&] { return ctx->logs_inflight == 0; });
    return PLF_OK;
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
    task_cancel_request, task_cancel_requested, event_unsubscribe_wait, logger_clear_wait
};
} // namespace

/* Preserve legacy ABI 1.0 strict struct_size checks as well as field offsets.
 * The v1.0 view is provider-owned and never advertises appended pointers.
 */
namespace {
const plf_api_v1 API_1_1 = [] {
    auto table = API;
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
    return min_minor == 0 ? &API_1_0 : (min_minor == 1 ? &API_1_1 : &API);
}
