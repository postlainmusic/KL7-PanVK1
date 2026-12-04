#ifndef POSTLAIN_PLATFORM_SDK_HPP
#define POSTLAIN_PLATFORM_SDK_HPP
#include "platform/abi/postlain_platform.h"

namespace postlain::platform {
/* Zero-owning C++20 convenience facade. Destruction is intentionally explicit
 * through the ABI's checked destroy; no destructor hides a failed shutdown. */
class HostView final {
public:
    explicit HostView(plp_host* host) noexcept : host_(host) {}
    [[nodiscard]] bool available() const noexcept {
        return host_ != nullptr && plp_get_api(PLP_ABI_MAJOR, PLP_ABI_MINOR) != nullptr;
    }
    [[nodiscard]] plf_status snapshot(plp_runtime_snapshot& value) const noexcept {
        const auto* api = plp_get_api(PLP_ABI_MAJOR, PLP_ABI_MINOR);
        value.struct_size = sizeof(value);
        return api && host_ ? api->snapshot(host_, &value) : PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status assess(uint64_t requirements,
                                     plp_feature_result& result) const noexcept {
        const auto* api = plp_get_api(PLP_ABI_MAJOR, PLP_ABI_MINOR);
        result.struct_size = sizeof(result);
        return api && host_ ? api->assess(host_, requirements, &result) : PLF_INVALID_STATE;
    }
private:
    plp_host* host_;
};
} // namespace postlain::platform
#endif
