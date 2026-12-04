#ifndef POSTLAIN_ULTIMATE_SDK_HPP
#define POSTLAIN_ULTIMATE_SDK_HPP
#include "platform/ultimate/postlain_ultimate_runtime.h"

namespace postlain::platform {
/* Zero-owning, zero-background-work C++20 facade for the versioned C ABI.
 * The application retains the session and explicitly invokes plu_destroy.
 * No destructor silently loses failure to destroy live owned allocations. */
class UltimateView final {
public:
    explicit UltimateView(plu_session* session) noexcept : session_(session) {}
    [[nodiscard]] bool available() const noexcept {return session_!=nullptr;}
    [[nodiscard]] plf_status observe(const plu_environment& input) const noexcept {
        return session_?plu_observe(session_,&input):PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status lifecycle(uint32_t kind,uint64_t monotonic_ns) const noexcept {
        return session_?plu_event(session_,kind,monotonic_ns):PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status decide(const plu_work& request,
                                   plu_decision& result) const noexcept {
        result.struct_size=sizeof(result);
        return session_?plu_decide(session_,&request,&result):PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status execute(const plu_work& request,
                                     plu_work_callback callback,void* user,
                                     plu_decision& result) const noexcept {
        result.struct_size=sizeof(result);
        return session_?plu_execute(session_,&request,callback,user,&result):
                        PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status execute_buffered(const plu_work& request,
                                               plu_buffered_callback callback,
                                               void* user,plu_decision& result) const noexcept {
        result.struct_size=sizeof(result);
        return session_?plu_execute_buffered(session_,&request,callback,user,&result):
                        PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status snapshot(plu_snapshot& output) const noexcept {
        output.struct_size=sizeof(output);
        return session_?plu_snapshot_state(session_,&output):PLF_INVALID_STATE;
    }
    [[nodiscard]] plf_status last_execution(plu_execution_metrics& output) const noexcept {
        output.struct_size=sizeof(output);
        return session_?plu_last_execution(session_,&output):PLF_INVALID_STATE;
    }
private:
    plu_session* session_;
};
}
#endif
