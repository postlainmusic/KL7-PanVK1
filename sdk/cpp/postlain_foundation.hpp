#ifndef POSTLAIN_FOUNDATION_CPP_SDK_HPP
#define POSTLAIN_FOUNDATION_CPP_SDK_HPP

#include "foundation/abi/postlain_foundation.h"
#include <stdexcept>
#include <cstddef>
#include <string_view>
#include <utility>

namespace postlain::foundation {
inline plf_string_view view(std::string_view s) noexcept { return {s.data(), s.size()}; }

/* Small RAII facade; exceptions exist only within the C++ SDK, never across C ABI. */
class Context final {
public:
    Context() : api_(plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR)) {
        if (!api_ || api_->context_create(&ctx_) != PLF_OK) throw std::runtime_error("POSTLAIN Foundation context unavailable");
    }
    explicit Context(const plf_context_options& options)
        : api_(plf_get_api(PLF_ABI_MAJOR, PLF_ABI_MINOR)) {
        if (!supports_minor3() || api_->context_create_ex(&options, &ctx_) != PLF_OK)
            throw std::runtime_error("POSTLAIN configured Foundation context unavailable");
    }
    ~Context() { reset(); }
    Context(const Context&) = delete;
    Context& operator=(const Context&) = delete;
    Context(Context&& other) noexcept : api_(std::exchange(other.api_, nullptr)), ctx_(std::exchange(other.ctx_, nullptr)) {}
    Context& operator=(Context&& other) noexcept {
        if (this != &other) { reset(); api_ = std::exchange(other.api_, nullptr); ctx_ = std::exchange(other.ctx_, nullptr); }
        return *this;
    }
    plf_context* native_handle() const noexcept { return ctx_; }
    const plf_api_v1* api() const noexcept { return api_; }
    plf_status set(std::string_view key, std::string_view value) const noexcept {
        return api_ ? api_->config_set(ctx_, view(key), view(value)) : PLF_INVALID_STATE;
    }
    plf_status erase(std::string_view key) const noexcept {
        return supports_minor1() ? api_->config_erase(ctx_, view(key)) : PLF_INVALID_STATE;
    }
    plf_status submit(plf_task_handler_ex handler, void* user, uint64_t& id) const noexcept {
        return supports_minor1() ? api_->task_submit_ex(ctx_, handler, user, &id) : PLF_INVALID_STATE;
    }
    plf_status wait(uint64_t id, plf_status& result) const noexcept {
        return supports_minor1() ? api_->task_wait(ctx_, id, &result) : PLF_INVALID_STATE;
    }
    plf_status cancel(uint64_t id) const noexcept {
        return supports_minor1() ? api_->task_cancel(ctx_, id) : PLF_INVALID_STATE;
    }
    plf_status release(uint64_t id) const noexcept {
        return supports_minor1() ? api_->task_release(ctx_, id) : PLF_INVALID_STATE;
    }
    bool supports_minor1() const noexcept {
        return api_ && api_->minor >= 1 &&
            api_->struct_size >= offsetof(plf_api_v1, config_erase) + sizeof(api_->config_erase);
    }
    bool supports_minor2() const noexcept {
        return api_ && api_->minor >= 2 &&
            api_->struct_size >= offsetof(plf_api_v1, logger_clear_wait) + sizeof(api_->logger_clear_wait);
    }
    plf_status set_bool(std::string_view key, bool value) const noexcept {
        if (!supports_minor2()) return PLF_INVALID_STATE;
        plf_config_value v{};
        v.kind = PLF_CONFIG_BOOL;
        v.data.boolean = value ? 1u : 0u;
        return api_->config_set_typed(ctx_, view(key), &v);
    }
    plf_status set_f64(std::string_view key, double value) const noexcept {
        if (!supports_minor2()) return PLF_INVALID_STATE;
        plf_config_value v{};
        v.kind = PLF_CONFIG_F64;
        v.data.f64 = value;
        return api_->config_set_typed(ctx_, view(key), &v);
    }
    plf_status set_i64(std::string_view key, int64_t value) const noexcept {
        if (!supports_minor2()) return PLF_INVALID_STATE;
        plf_config_value v{};
        v.kind = PLF_CONFIG_I64;
        v.data.i64 = value;
        return api_->config_set_typed(ctx_, view(key), &v);
    }
    plf_status get_typed(std::string_view key, plf_config_value& value) const noexcept {
        return supports_minor2() ? api_->config_get_typed(ctx_, view(key), &value) : PLF_INVALID_STATE;
    }
    plf_status request_cancel(uint64_t id) const noexcept {
        return supports_minor2() ? api_->task_cancel_request(ctx_, id) : PLF_INVALID_STATE;
    }
    plf_status submit_cooperative(plf_task_handler_coop handler, void* user, uint64_t& id) const noexcept {
        return supports_minor2() ? api_->task_submit_cooperative(ctx_, handler, user, &id) : PLF_INVALID_STATE;
    }
    plf_status unsubscribe_wait(uint64_t subscription) const noexcept {
        return supports_minor2() ? api_->event_unsubscribe_wait(ctx_, subscription) : PLF_INVALID_STATE;
    }
    plf_status clear_logger_wait() const noexcept {
        return supports_minor2() ? api_->logger_clear_wait(ctx_) : PLF_INVALID_STATE;
    }
    bool supports_minor3() const noexcept {
        return api_ && api_->minor >= 3 &&
            api_->struct_size >= offsetof(plf_api_v1, runtime_stats) + sizeof(api_->runtime_stats);
    }
    plf_status submit_priority(plf_task_handler_ex handler, void* user,
                               uint32_t priority, uint64_t& id) const noexcept {
        return supports_minor3() ? api_->task_submit_priority(ctx_, handler, user,
                                                             priority, &id) : PLF_INVALID_STATE;
    }
    plf_status wait_for(uint64_t id, uint32_t timeout_ms, plf_status& result) const noexcept {
        return supports_minor3() ? api_->task_wait_for(ctx_, id, timeout_ms, &result)
                                 : PLF_INVALID_STATE;
    }
    plf_status wait_idle_for(uint32_t timeout_ms) const noexcept {
        return supports_minor3() ? api_->task_wait_idle_for(ctx_, timeout_ms)
                                 : PLF_INVALID_STATE;
    }
    plf_status statistics(plf_runtime_stats& out) const noexcept {
        if (!supports_minor3()) return PLF_INVALID_STATE;
        out.struct_size = sizeof(out);
        return api_->runtime_stats(ctx_, &out);
    }
    bool supports_minor4() const noexcept {
        return api_ && api_->minor >= 4 &&
            api_->struct_size >= offsetof(plf_api_v1, runtime_metrics) + sizeof(api_->runtime_metrics);
    }
    plf_status apply_policy(const plf_runtime_policy& policy) const noexcept {
        return supports_minor4() ? api_->runtime_policy_apply(ctx_, &policy) : PLF_INVALID_STATE;
    }
    plf_status metrics(plf_runtime_metrics& out) const noexcept {
        if (!supports_minor4()) return PLF_INVALID_STATE;
        out.struct_size = sizeof(out);
        return api_->runtime_metrics(ctx_, &out);
    }
    bool supports_minor5() const noexcept {
        return api_ && api_->minor >= 5 &&
            api_->struct_size >= offsetof(plf_api_v1, runtime_trim) + sizeof(api_->runtime_trim);
    }
    plf_status lifecycle(plf_lifecycle_snapshot& out) const noexcept {
        if (!supports_minor5()) return PLF_INVALID_STATE;
        out.struct_size = sizeof(out);
        return api_->runtime_lifecycle(ctx_, &out);
    }
    plf_status trim(uint32_t flags = PLF_TRIM_ALL) const noexcept {
        return supports_minor5() ? api_->runtime_trim(ctx_, flags) : PLF_INVALID_STATE;
    }
    plf_status wait_idle() const noexcept {
        return api_ ? api_->task_wait_idle(ctx_) : PLF_INVALID_STATE;
    }
private:
    void reset() noexcept { if (api_ && ctx_) api_->context_destroy(ctx_); ctx_ = nullptr; }
    const plf_api_v1* api_ = nullptr;
    plf_context* ctx_ = nullptr;
};
/* A scratch arena is independent from Context, never a global cache.
 * Its returned pointers remain valid only until reset or destruction. */
class Arena final {
public:
    explicit Arena(size_t capacity)
        : api_(plf_get_api(PLF_ABI_MAJOR, 6)) {
        if (!api_ || !api_->arena_create ||
            api_->arena_create(capacity, &arena_) != PLF_OK)
            throw std::runtime_error("POSTLAIN scratch arena unavailable");
    }
    ~Arena() { close(); }
    Arena(const Arena&) = delete;
    Arena& operator=(const Arena&) = delete;
    Arena(Arena&& other) noexcept
        : api_(std::exchange(other.api_, nullptr)),
          arena_(std::exchange(other.arena_, nullptr)) {}
    Arena& operator=(Arena&& other) noexcept {
        if (this != &other) {
            close();
            api_ = std::exchange(other.api_, nullptr);
            arena_ = std::exchange(other.arena_, nullptr);
        }
        return *this;
    }
    plf_status allocate(size_t bytes, size_t alignment, void*& out) const noexcept {
        if (!api_ || !arena_) { out = nullptr; return PLF_INVALID_STATE; }
        return api_->arena_allocate(arena_, bytes, alignment, &out);
    }
    plf_status reset() const noexcept {
        return api_ && arena_ ? api_->arena_reset(arena_) : PLF_INVALID_STATE;
    }
    plf_status statistics(plf_arena_stats& out) const noexcept {
        if (!api_ || !arena_) return PLF_INVALID_STATE;
        out.struct_size = sizeof(out);
        return api_->arena_stats(arena_, &out);
    }
private:
    void close() noexcept {
        if (api_ && arena_) api_->arena_destroy(arena_);
        arena_ = nullptr;
    }
    const plf_api_v1* api_ = nullptr;
    plf_arena* arena_ = nullptr;
};
} // namespace postlain::foundation
#endif
