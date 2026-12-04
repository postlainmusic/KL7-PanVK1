#include "experience/composition/src/composition_internal.hpp"
namespace composition {
namespace {
void unpack(uint32_t rgba,float* rgba4){
  rgba4[0]=static_cast<float>((rgba>>24)&255u)/255.f;
  rgba4[1]=static_cast<float>((rgba>>16)&255u)/255.f;
  rgba4[2]=static_cast<float>((rgba>>8)&255u)/255.f;
  rgba4[3]=static_cast<float>(rgba&255u)/255.f;
}
bool has_identity_profile(const pxc_visual_profile& v){
  return v.exposure_stops==0 && v.contrast==1 && v.saturation==1 &&
         v.grain==0 && v.chromatic_shift==0;
}
}
plf_status render_mode_set(Runtime& r,uint32_t mode){
  if(mode>PXC_RENDER_GPU_REQUIRED)return PLF_INVALID_ARGUMENT;
  if(r.render_mode==mode)return PLF_OK;
  r.render_mode=mode;r.frame.cached_revision=UINT64_MAX;
  r.frame.composed=false;
  return PLF_OK;
}
plf_status prepare_gpu_scene(Runtime& r,uint32_t count){
  if(!r.bridge || !has_identity_profile(r.visual))return PLF_NOT_FOUND;
  uint32_t available=0;
  const auto rc=r.tech->scene_supported(r.bridge,&available);
  if(rc!=PLF_OK || !available)return PLF_NOT_FOUND;
  if(count>PXC_MAX_NODES)return PLF_INVALID_ARGUMENT;
  /* GPU scene only if complete visual parity for every visible item.
   * No fake bitmap font, shadows, image sampler or HDR implementation. */
  for(uint32_t i=0;i<count;++i){
    const auto& n=r.nodes[r.order[i]];
    if(n.desc.kind!=PXC_NODE_PANEL && n.desc.kind!=PXC_NODE_BUTTON)
      return PLF_NOT_FOUND;
    if(n.desc.texture_id || n.text[0]!='\0')return PLF_NOT_FOUND;
    if(n.desc.style_id && r.style_used[n.desc.style_id-1] &&
       r.styles[n.desc.style_id-1].shadow>0.f)return PLF_NOT_FOUND;
  }
  for(uint32_t i=0;i<count;++i){
    const auto& n=r.nodes[r.order[i]];
    auto& shape=r.gpu_instances[i];
    shape={};
    shape.rect[0]=n.world.x;shape.rect[1]=n.world.y;
    shape.rect[2]=n.world.w;shape.rect[3]=n.world.h;
    shape.clip[0]=n.clip.x;shape.clip[1]=n.clip.y;
    shape.clip[2]=n.clip.w;shape.clip[3]=n.clip.h;
    const pxc_style* style=nullptr;
    if(n.desc.style_id && r.style_used[n.desc.style_id-1])
      style=&r.styles[n.desc.style_id-1];
    unpack(style?style->color_start:n.desc.rgba,shape.color_start);
    unpack(style?style->color_end:n.desc.rgba,shape.color_end);
    shape.effects[0]=std::max(n.desc.corner_radius,
                              style?style->corner_radius:0.f);
    shape.effects[1]=n.effective_opacity;
    shape.effects[2]=style?style->gradient_angle:0.f;
    shape.effects[3]=style?style->highlight:0.f;
  }
  r.gpu_instance_count=count;
  return PLF_OK;
}
} // namespace composition
