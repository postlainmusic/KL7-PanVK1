#include "experience/composition/src/composition_internal.hpp"
namespace composition {
plf_status visual_profile_set(Runtime& r,const pxc_visual_profile* p){
  if(!p||p->struct_size!=sizeof(*p)||p->reserved[0]||p->reserved[1]||
     !finite(p->exposure_stops)||p->exposure_stops<-2.f||
     p->exposure_stops>2.f||
     !finite(p->contrast)||p->contrast<0.25f||p->contrast>2.f||
     !finite(p->saturation)||p->saturation<0.f||p->saturation>2.f||
     !finite(p->grain)||p->grain<0||p->grain>0.2f||
     !finite(p->chromatic_shift)||p->chromatic_shift<0||
     p->chromatic_shift>0.1f)
    return PLF_INVALID_ARGUMENT;
  r.visual=*p;
  ++r.scene_revision;r.frame.composed=false;
  return PLF_OK;
}
void visual_transform(const Runtime& r,uint32_t x,uint32_t y,
                      float& red,float& green,float& blue){
  const auto& p=r.visual;
  if(p.exposure_stops==0.f && p.contrast==1.f &&
     p.saturation==1.f && p.grain==0.f &&
     p.chromatic_shift==0.f)return;
  const float lum=red*0.2126f+green*0.7152f+blue*0.0722f;
  const float exposure=std::exp2(p.exposure_stops);
  red=clamp((lum+(red-lum)*p.saturation)*exposure,0.f,1.f);
  green=clamp((lum+(green-lum)*p.saturation)*exposure,0.f,1.f);
  blue=clamp((lum+(blue-lum)*p.saturation)*exposure,0.f,1.f);
  red=clamp((red-0.5f)*p.contrast+0.5f,0.f,1.f);
  green=clamp((green-0.5f)*p.contrast+0.5f,0.f,1.f);
  blue=clamp((blue-0.5f)*p.contrast+0.5f,0.f,1.f);
  if(r.quality<2)return;
  const float relative=static_cast<float>(x)/std::max(1.f,static_cast<float>(r.width))-0.5f;
  red=clamp(red+p.chromatic_shift*relative,0.f,1.f);
  blue=clamp(blue-p.chromatic_shift*relative,0.f,1.f);
  if(r.quality<3||p.grain==0)return;
  /* Deterministic local procedural grain, independent of RNG/global state.
   * Frame serial is part of the seed; bounded work per output pixel. */
  uint32_t seed=x*0x9e3779b9u+y*0x85ebca6bu+
                static_cast<uint32_t>(r.frame.serial)*0xc2b2ae35u;
  seed^=seed>>16;seed*=0x7feb352du;
  seed^=seed>>15;seed*=0x846ca68bu;seed^=seed>>16;
  const float amount=(static_cast<float>(seed&65535u)/65535.f-0.5f)*p.grain;
  red=clamp(red+amount,0.f,1.f);
  green=clamp(green+amount,0.f,1.f);
  blue=clamp(blue+amount,0.f,1.f);
}
} // namespace composition
