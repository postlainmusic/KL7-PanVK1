#pragma once
/* Native C++20 authoring facade. Header-only, no runtime singleton. */
#include "framework/developer/abi/postlain_developer.h"
#include "framework/information/abi/postlain_information.h"
#include "framework/resource/abi/postlain_resource.h"
#include "framework/navigation/abi/postlain_navigation.h"
#include <utility>
#include <string_view>
namespace postlain::framework {
class Metrics final {
 const pfdv_api_v1* api_=pfdv_get_api(1,0);
 pfdv_metrics* metrics_=nullptr;
 public:
 Metrics() noexcept { if(api_)(void)api_->metrics_create(&metrics_); }
 Metrics(const Metrics&)=delete;
 Metrics& operator=(const Metrics&)=delete;
 ~Metrics() noexcept { if(api_&&metrics_)(void)api_->metrics_destroy(&metrics_); }
 [[nodiscard]] plf_status record(uint32_t subsystem,uint64_t from,
    uint64_t to,uint64_t bytes,bool failure=false) const noexcept {
  if(!metrics_||!api_)return PLF_INVALID_STATE;
  pfdv_sample sample{sizeof(pfdv_sample),subsystem,failure?1u:0u,0,from,to,bytes};
  return api_->sample(metrics_,&sample);
 }
 [[nodiscard]] plf_status snapshot(pfdv_stats& stats) const noexcept {
  if(!metrics_||!api_)return PLF_INVALID_STATE;
  stats.struct_size=sizeof(stats);
  return api_->metrics_snapshot(metrics_,&stats);
 }
};
class UiBuilder final {
 const pfdv_api_v1* api_=pfdv_get_api(1,0);
 pfdv_builder* builder_=nullptr;
 public:
 UiBuilder() noexcept {if(api_)(void)api_->builder_create(&builder_);}
 ~UiBuilder() noexcept {if(api_&&builder_)(void)api_->builder_destroy(&builder_);}
 UiBuilder(const UiBuilder&)=delete;
 UiBuilder& operator=(const UiBuilder&)=delete;
 [[nodiscard]] plf_status add(uint64_t key,uint64_t parent,uint32_t kind,
                              float x,float y,float w,float h,
                              std::string_view label={}) const noexcept {
  if(!api_||!builder_||label.size()>95)return PLF_INVALID_STATE;
  pfu_element e{};
  e.struct_size=sizeof(e);e.key=key;e.parent_key=parent;e.kind=kind;
  e.x=x;e.y=y;e.width=w;e.height=h;
  e.label={label.data(),label.size()};
  return api_->builder_add(builder_,&e);
 }
 [[nodiscard]] plf_status apply(pfu_session* ui) const noexcept {
  return builder_&&api_?api_->builder_apply(builder_,ui):static_cast<plf_status>(PLF_INVALID_STATE);
 }
 [[nodiscard]] plf_status clear() const noexcept {
  return builder_&&api_?api_->builder_clear(builder_):static_cast<plf_status>(PLF_INVALID_STATE);
 }
};
} // namespace postlain::framework
