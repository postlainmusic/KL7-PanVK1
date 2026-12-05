#pragma once
#include "framework/module/abi/postlain_module_framework.h"
#include "framework/activity/abi/postlain_activity.h"

namespace postlain::product {
class HostServices final {
public:
    HostServices() noexcept = default;
    ~HostServices() noexcept;
    HostServices(const HostServices&) = delete;
    HostServices& operator=(const HostServices&) = delete;

    [[nodiscard]] plf_status create(pfa_application* app) noexcept;
    [[nodiscard]] plf_status register_module(const pfm_manifest& manifest) noexcept;
    [[nodiscard]] plf_status initialize_essential_modules() noexcept;
    [[nodiscard]] plf_status register_activity(const pft_activity& activity) noexcept;
    [[nodiscard]] plf_status enter_activity(uint64_t id) noexcept;
    [[nodiscard]] plf_status foreground() noexcept;
    [[nodiscard]] plf_status background() noexcept;
    [[nodiscard]] plf_status checkpoint() noexcept;
    [[nodiscard]] plf_status restore() noexcept;
    [[nodiscard]] plf_status shutdown() noexcept;
    [[nodiscard]] pfm_registry* modules() const noexcept { return modules_; }
    [[nodiscard]] pft_session* activities() const noexcept { return activities_; }

private:
    const pfm_api_v1* module_api_ = nullptr;
    const pft_api_v1* activity_api_ = nullptr;
    pfm_registry* modules_ = nullptr;
    pft_session* activities_ = nullptr;
};
} // namespace postlain::product
