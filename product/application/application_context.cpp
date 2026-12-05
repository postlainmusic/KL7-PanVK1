#include "product/application/application_context.hpp"

namespace postlain::product {
ApplicationContext::~ApplicationContext() noexcept {
    if (application_ && api_) (void)api_->destroy_checked(&application_, 0);
}
plf_status ApplicationContext::bootstrap(const plp_adapter_v1& adapter) noexcept {
    if (application_) return PLF_INVALID_STATE;
    api_ = pfa_get_api(PFA_ABI_MAJOR, PFA_ABI_MINOR);
    if (!api_ || api_->struct_size < sizeof(pfa_api_v1)) { api_ = nullptr; return PLF_INCOMPATIBLE_SERVICE; }
    auto status = api_->create(&adapter, &application_);
    if (status != PLF_OK) { api_ = nullptr; return status; }
    status = api_->prepare(application_);
    if (status != PLF_OK) {
        const auto cleanup = api_->destroy_checked(&application_, 0);
        if (cleanup != PLF_OK) return cleanup;
        api_ = nullptr;
        return status;
    }
    prepared_ = true;
    return PLF_OK;
}
plf_status ApplicationContext::snapshot(pfa_snapshot& out) const noexcept {
    if (!api_ || !application_) return PLF_INVALID_STATE;
    pfa_snapshot value{}; value.struct_size = sizeof(value);
    const auto status = api_->snapshot(application_, &value);
    if (status == PLF_OK) out = value;
    return status;
}
plf_status ApplicationContext::enter_foreground() noexcept { return api_ && application_ ? api_->enter_foreground(application_) : PLF_INVALID_STATE; }
plf_status ApplicationContext::enter_standby() noexcept { return api_ && application_ ? api_->enter_standby(application_) : PLF_INVALID_STATE; }
plf_status ApplicationContext::suspend() noexcept { return api_ && application_ ? api_->suspend(application_) : PLF_INVALID_STATE; }
plf_status ApplicationContext::resume() noexcept { return api_ && application_ ? api_->resume(application_) : PLF_INVALID_STATE; }
plf_status ApplicationContext::refresh_capabilities() noexcept { return api_ && application_ ? api_->refresh_capabilities(application_) : PLF_INVALID_STATE; }
plf_status ApplicationContext::device_info(plp_device_info& out) const noexcept {
    if (!api_ || !application_) return PLF_INVALID_STATE;
    plp_device_info value{}; value.struct_size = sizeof(value);
    const auto status = api_->device_info(application_, &value);
    if (status == PLF_OK) out = value;
    return status;
}
plf_status ApplicationContext::shutdown(uint32_t timeout_ms) noexcept {
    if (!application_) { prepared_ = false; api_ = nullptr; return PLF_OK; }
    if (!api_) return PLF_INVALID_STATE;
    const auto status = api_->destroy_checked(&application_, timeout_ms);
    if (status != PLF_OK) return status;
    prepared_ = false; api_ = nullptr; return PLF_OK;
}
} // namespace postlain::product
