#pragma once
#include "product/application/application_context.hpp"
#include "product/application/host_services.hpp"

namespace postlain::product {
class NativeApplicationHost final {
public:
    NativeApplicationHost() noexcept = default;
    ~NativeApplicationHost() noexcept;
    NativeApplicationHost(const NativeApplicationHost&) = delete;
    NativeApplicationHost& operator=(const NativeApplicationHost&) = delete;

    [[nodiscard]] plf_status bootstrap(const plp_adapter_v1& adapter) noexcept;
    [[nodiscard]] plf_status enter_foreground() noexcept;
    [[nodiscard]] plf_status enter_background() noexcept;
    [[nodiscard]] plf_status suspend() noexcept;
    [[nodiscard]] plf_status resume() noexcept;
    [[nodiscard]] plf_status shutdown(uint32_t timeout_ms) noexcept;
    [[nodiscard]] bool ready() const noexcept { return ready_; }

    [[nodiscard]] ApplicationContext& context() noexcept { return context_; }
    [[nodiscard]] HostServices& services() noexcept { return services_; }

private:
    ApplicationContext context_{};
    HostServices services_{};
    bool ready_ = false;
};
} // namespace postlain::product
