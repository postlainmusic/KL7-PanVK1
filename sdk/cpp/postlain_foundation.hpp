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
    plf_status wait_idle() const noexcept {
        return api_ ? api_->task_wait_idle(ctx_) : PLF_INVALID_STATE;
    }
private:
    void reset() noexcept { if (api_ && ctx_) api_->context_destroy(ctx_); ctx_ = nullptr; }
    const plf_api_v1* api_ = nullptr;
    plf_context* ctx_ = nullptr;
};
} // namespace postlain::foundation
#endif
