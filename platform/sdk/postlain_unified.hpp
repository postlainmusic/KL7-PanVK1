#ifndef POSTLAIN_PLATFORM_UNIFIED_SDK_HPP
#define POSTLAIN_PLATFORM_UNIFIED_SDK_HPP
#include "platform/ultimate/postlain_unified_coordinator.h"
namespace postlain::platform {
/* No ownership, daemon, implicit cross-thread work, or hidden metrics. The
 * application supplies every resource signal and the tasks it explicitly owns.
 * Checked native destruction remains explicit. */
class UnifiedView final {
public:
    explicit UnifiedView(plu_coordinator* coordinator) noexcept:owner_(coordinator){}
    [[nodiscard]] bool available() const noexcept{return owner_!=nullptr;}
    [[nodiscard]] plf_status tick(const plu_coord_signal& observation,
                                  const plu_coord_job* jobs,uint32_t count,
                                  plu_coord_result* results,
                                  uint32_t capacity) const noexcept {
        return owner_?plu_coord_tick(owner_,&observation,jobs,count,results,capacity):
                      PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status snapshot(plu_coord_snapshot& out) const noexcept {
        out.struct_size=sizeof(out);
        return owner_?plu_coord_snapshot_state(owner_,&out):PLF_INVALID_STATE;
    }
private:
    plu_coordinator* owner_;
};
} // namespace postlain::platform
#endif
