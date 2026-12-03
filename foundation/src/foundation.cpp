#include "foundation/abi/postlain_foundation.h"

#include <algorithm>
#include <condition_variable>
#include <cstdlib>
#include <deque>
#include <exception>
#include <mutex>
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
    void* user;
};
} // namespace

struct plf_context {
    std::mutex mutex;
    std::condition_variable has_tasks;
    std::condition_variable idle;
    std::unordered_map<std::string, std::string> config;
    std::unordered_map<std::string, void*> services;
    std::vector<Subscription> subscriptions;
    uint64_t next_subscription = 1;
    std::deque<Task> tasks;
    size_t running = 0;
    bool stopping = false;
    std::thread worker;
    plf_log_handler logger = nullptr;
    void* logger_user = nullptr;
};

namespace {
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
        }
        try { task.handler(task.user); } catch (...) { /* never let client exceptions kill worker */ }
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
        ctx->config.insert_or_assign(std::move(k), std::move(v));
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
        if (it == ctx->config.end()) return PLF_NOT_FOUND;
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
        if (it == ctx->services.end()) return PLF_NOT_FOUND;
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
        }
        // Dispatch synchronous without holding lock: callbacks may reenter Foundation.
        // Concurrent unsubscribe does not cancel callbacks already snapshotted.
        for (const auto& s : handlers) { try { s.handler(s.user, event); } catch (...) { return PLF_INTERNAL_ERROR; } }
        return PLF_OK;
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
            ctx->tasks.push_back({handler, user});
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
    }
    if (!handler) return PLF_OK;
    try { handler(user, record); return PLF_OK; } catch (...) { return PLF_INTERNAL_ERROR; }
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
        default: return "unknown";
    }
}
const plf_api_v1 API = {
    static_cast<uint32_t>(sizeof(plf_api_v1)), PLF_ABI_MAJOR, PLF_ABI_MINOR,
    context_create, context_destroy, buffer_allocate, buffer_release, config_set, config_get,
    service_register, service_lookup, service_unregister, event_subscribe, event_unsubscribe,
    event_publish, task_submit, task_wait_idle, logger_set, log_emit, status_name
};
} // namespace

extern "C" PLF_PUBLIC const plf_api_v1* plf_get_api(uint32_t major, uint32_t min_minor) {
    return (major == PLF_ABI_MAJOR && min_minor <= PLF_ABI_MINOR) ? &API : nullptr;
}
