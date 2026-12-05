#pragma once
#include "framework/application/abi/postlain_application.h"

namespace postlain::product {
class ApplicationContext final {
public:
    ApplicationContext() noexcept = default;
    ~ApplicationContext() noexcept;
    ApplicationContext(const ApplicationContext&) = delete;
    ApplicationContext& operator=(const ApplicationContext&) = delete;
    ApplicationContext(ApplicationContext&&) = delete;
    ApplicationContext& operator=(ApplicationContext&&) = delete;

    [[nodiscard]] plf_status bootstrap(const plp_adapter_v1& adapter) noexcept;
    [[nodiscard]] plf_status snapshot(pfa_snapshot& out) const noexcept;\n    [[nodiscard]] plf_status enter_foreground() noexcept;\n    [[nodiscard]] plf_status enter_standby() noexcept;\n    [[nodiscard]] plf_status suspend() noexcept;\n    [[nodiscard]] plf_status resume() noexcept;\n    [[nodiscard]] plf_status refresh_capabilities() noexcept;\n    [[nodiscard]] plf_status device_info(plp_device_info& out) const noexcept;
    [[nodiscard]] plf_status shutdown(uint32_t timeout_ms) noexcept;
    [[nodiscard]] bool prepared() const noexcept { return prepared_; }\n    [[nodiscard]] pfa_application* borrowed_application() const noexcept { return application_; }

private:
    const pfa_api_v1* api_ = nullptr;
    pfa_application* application_ = nullptr;
    bool prepared_ = false;
};
} // namespace postlain::product
