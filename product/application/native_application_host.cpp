#include "product/application/native_application_host.hpp"

namespace postlain::product {
NativeApplicationHost::~NativeApplicationHost() noexcept { (void)shutdown(0); }

plf_status NativeApplicationHost::bootstrap(const plp_adapter_v1& adapter) noexcept {
    if (ready_ || context_.prepared()) return PLF_INVALID_STATE;
    auto status = context_.bootstrap(adapter);
    if (status != PLF_OK) return status;

    status = services_.create(context_.borrowed_application());
    if (status != PLF_OK) {
        const auto rollback = context_.shutdown(0);
        return rollback == PLF_OK ? status : rollback;
    }
    ready_ = true;
    return PLF_OK;
}

plf_status NativeApplicationHost::enter_foreground() noexcept {
    if (!ready_) return PLF_INVALID_STATE;
    auto status = context_.enter_foreground();
    if (status != PLF_OK) return status;
    status = services_.foreground();
    if (status != PLF_OK) {
        (void)context_.enter_standby();
        return status;
    }
    return PLF_OK;
}

plf_status NativeApplicationHost::enter_background() noexcept {
    if (!ready_) return PLF_INVALID_STATE;
    auto status = services_.background();
    if (status != PLF_OK) return status;
    return context_.enter_standby();
}

plf_status NativeApplicationHost::suspend() noexcept {
    if (!ready_) return PLF_INVALID_STATE;
    auto status = services_.background();
    if (status != PLF_OK) return status;
    return context_.suspend();
}

plf_status NativeApplicationHost::resume() noexcept {
    if (!ready_) return PLF_INVALID_STATE;
    auto status = context_.resume();
    if (status != PLF_OK) return status;
    return services_.foreground();
}

plf_status NativeApplicationHost::shutdown(uint32_t timeout_ms) noexcept {
    if (!ready_ && !context_.prepared()) return PLF_OK;
    auto status = services_.shutdown();
    if (status != PLF_OK) return status;
    status = context_.shutdown(timeout_ms);
    if (status == PLF_OK) ready_ = false;
    return status;
}
} // namespace postlain::product
