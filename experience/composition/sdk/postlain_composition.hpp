#pragma once
/* Header-only native C++20 convenience SDK: no independent runtime.
 * Builder methods return plf_status and never assume graphics/OS support.
 * Session is move-only and must be destroyed on its creating owner thread.
 */
#include "experience/composition/abi/postlain_composition.h"
#include <utility>
#include <string_view>
namespace postlain::experience {
class Session final {
 public:
  explicit Session(const pxc_config& options) noexcept {
    api_=pxc_get_api(1,0);
    status_=api_?api_->create(&options,&ctx_):PLF_INCOMPATIBLE_SERVICE;
  }
  ~Session() noexcept {
    if(ctx_ && api_) (void)api_->destroy_checked(&ctx_);
  }
  Session(const Session&)=delete;
  Session& operator=(const Session&)=delete;
  Session(Session&& other) noexcept
    :api_(std::exchange(other.api_,nullptr)),
     ctx_(std::exchange(other.ctx_,nullptr)),status_(other.status_){}
  Session& operator=(Session&&)=delete;
  [[nodiscard]] plf_status status() const noexcept{return status_;}
  [[nodiscard]] pxc_runtime* handle() const noexcept{return ctx_;}
  [[nodiscard]] plf_status button(uint64_t parent,float x,float y,float w,
    float h,std::string_view label,uint64_t& out,uint32_t style=0) const noexcept {
    return component(PXC_COMPONENT_BUTTON,parent,x,y,w,h,label,out,style);
  }
  [[nodiscard]] plf_status card(uint64_t parent,float x,float y,float w,
    float h,uint64_t& out,uint32_t style=0) const noexcept {
    return component(PXC_COMPONENT_CARD,parent,x,y,w,h,{},out,style);
  }
  [[nodiscard]] plf_status label(uint64_t parent,float x,float y,float w,
    float h,std::string_view text,uint64_t& out,uint32_t style=0) const noexcept {
    return component(PXC_COMPONENT_LABEL,parent,x,y,w,h,text,out,style);
  }
  [[nodiscard]] plf_status frame(uint64_t now_ns,pxc_frame& frame) const noexcept {
    if(!ctx_)return PLF_INVALID_STATE;
    auto status=api_->timeline_tick(ctx_,now_ns);
    if(status!=PLF_OK)return status;
    frame.struct_size=sizeof(frame);
    return api_->render(ctx_,&frame);
  }
  [[nodiscard]] plf_status present(uint64_t now_ns) const noexcept {
    return ctx_?api_->present(ctx_,now_ns):PLF_INVALID_STATE;
  }
  [[nodiscard]] plf_status next_action(pxc_action& out) const noexcept {
    if(!ctx_)return PLF_INVALID_STATE;
    out.struct_size=sizeof(out);
    return api_->action_poll(ctx_,&out);
  }
  [[nodiscard]] plf_status haptic(pxc_haptic_cue cue) const noexcept {
    if(!ctx_)return PLF_INVALID_STATE;
    cue.struct_size=sizeof(cue);
    return api_->haptic_schedule(ctx_,&cue);
  }
 private:
  [[nodiscard]] plf_status component(uint32_t kind,uint64_t parent,float x,
    float y,float w,float h,std::string_view label,uint64_t& out,
    uint32_t style) const noexcept {
    if(!ctx_ || label.size()>95 || (label.size()&& !label.data()))
      return PLF_INVALID_ARGUMENT;
    /* ABI text is a null-terminated view, not an arbitrary string_view.
     * Copy into fixed stack storage to avoid allocation and dangling data. */
    char buffer[96]{};
    for(size_t i=0;i<label.size();++i)buffer[i]=label[i];
    const pxc_component item{sizeof(pxc_component),kind,style,0,
                             parent,x,y,w,h,buffer};
    return api_->component_create(ctx_,&item,&out);
  }
  const pxc_api_v1* api_=nullptr;
  pxc_runtime* ctx_=nullptr;
  plf_status status_=PLF_INVALID_STATE;
};
} // namespace postlain::experience
