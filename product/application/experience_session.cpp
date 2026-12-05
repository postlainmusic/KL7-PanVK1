#include "product/application/experience_session.hpp"
#include <cstdlib>

namespace postlain::product {
ExperienceSession::~ExperienceSession() noexcept {
    if (session_ && destroy() != PLF_OK) std::abort();
}
plf_status ExperienceSession::create(pfa_application* app, const pfa_experience_config& config) noexcept {
    if (session_) return PLF_INVALID_STATE;
    if (!app) return PLF_INVALID_ARGUMENT;
    const auto* api = pfa_get_api(PFA_ABI_MAJOR, PFA_ABI_MINOR);
    if (!api || api->struct_size < sizeof(pfa_api_v1)) return PLF_INCOMPATIBLE_SERVICE;
    const auto result = api->experience_create(app, &config, &session_);
    if (result == PLF_OK) api_ = api;
    return result;
}
plf_status ExperienceSession::attach(const ple_surface& surface) noexcept {
    if (!session_ || attached_) return PLF_INVALID_STATE;
    if (!surface.native_surface || !surface.generation || surface.generation <= generation_ ||
        !surface.width || !surface.height || surface.reserved ||
        surface.struct_size != sizeof(ple_surface)) return PLF_INVALID_ARGUMENT;
    const auto result = api_->experience_attach(session_, &surface);
    if (result != PLF_OK) return result;
    attached_ = true;
    generation_ = surface.generation;
    // The Experience Kernel owns the READY/ACTIVE/SUSPENDED state. Do not
    // synthesize a successful rendering state when the Kernel rejects activation.
    const auto state = api_->experience_snapshot;
    pfa_experience_snapshot observed{};
    observed.struct_size = sizeof(observed);
    auto status = state(session_, &observed);
    if (status != PLF_OK) return status;
    if (observed.kernel.state == PLE_READY) status = api_->experience_activate(session_);
    else if (observed.kernel.state == PLE_SUSPENDED) status = api_->experience_resume(session_);
    return status;
}
plf_status ExperienceSession::detach() noexcept {
    if (!session_ || !attached_) return PLF_INVALID_STATE;
    const auto result = api_->experience_detach(session_);
    if (result == PLF_OK) attached_ = false;
    return result;
}
plf_status ExperienceSession::snapshot(pfa_experience_snapshot& out) const noexcept {
    if (!session_) return PLF_INVALID_STATE;
    pfa_experience_snapshot observed{};
    observed.struct_size = sizeof(observed);
    const auto result = api_->experience_snapshot(session_, &observed);
    if (result == PLF_OK) out = observed;
    return result;
}
plf_status ExperienceSession::render(uint64_t now_ns, pxc_frame& out) noexcept {
    if (!session_ || !attached_) return PLF_INVALID_STATE;
    pxc_frame value{}; value.struct_size = sizeof(value);
    const auto result = api_->experience_render(session_, now_ns, &value);
    if (result == PLF_OK) out = value;
    return result;
}
plf_status ExperienceSession::present(uint64_t now_ns) noexcept {
    return session_ && attached_ ? api_->experience_present(session_, now_ns) : static_cast<plf_status>(PLF_INVALID_STATE);
}
plf_status ExperienceSession::destroy() noexcept {
    if (!session_) return PLF_OK;
    const auto result = api_->experience_destroy(&session_);
    if (result == PLF_OK) { api_ = nullptr; attached_ = false; generation_ = 0; }
    return result;
}
} // namespace postlain::product
