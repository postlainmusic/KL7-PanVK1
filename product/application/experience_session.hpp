#pragma once
#include "framework/application/abi/postlain_application.h"

namespace postlain::product {
// Owner-thread session. The native surface is borrowed, never released by Product.
// Destroy this session before the parent Application Framework context.
class ExperienceSession final {
public:
    ExperienceSession() noexcept = default;
    ~ExperienceSession() noexcept;
    ExperienceSession(const ExperienceSession&) = delete;
    ExperienceSession& operator=(const ExperienceSession&) = delete;
    [[nodiscard]] plf_status create(pfa_application* app, const pfa_experience_config& config) noexcept;
    [[nodiscard]] plf_status attach(const ple_surface& surface) noexcept;
    [[nodiscard]] plf_status detach() noexcept;
    [[nodiscard]] plf_status snapshot(pfa_experience_snapshot& out) const noexcept;
    [[nodiscard]] plf_status render(uint64_t now_ns, pxc_frame& out) noexcept;
    [[nodiscard]] plf_status present(uint64_t now_ns) noexcept;
    [[nodiscard]] plf_status destroy() noexcept;
    [[nodiscard]] bool valid() const noexcept { return session_ != nullptr; }
    [[nodiscard]] bool attached() const noexcept { return attached_; }
    [[nodiscard]] uint64_t generation() const noexcept { return generation_; }
private:
    const pfa_api_v1* api_ = nullptr;
    pfa_experience* session_ = nullptr;
    uint64_t generation_ = 0;
    bool attached_ = false;
};
} // namespace postlain::product
