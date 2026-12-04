#include "experience/composition/src/composition_internal.hpp"
namespace composition {
plf_status preferences_set(Runtime& r,const pxc_preferences* value){
  if(!value||value->struct_size!=sizeof(*value)||
     value->target_fps<24||value->target_fps>240||
     value->profile>PXC_PREFERENCE_QUALITY||
     value->reduce_motion>1||value->quality_lock>1||
     value->high_contrast>1||value->sound_enabled>1||
     value->haptic_enabled>1)return PLF_INVALID_ARGUMENT;
  const bool was_reduced=r.prefs.reduce_motion!=0;
  r.prefs=*value;
  if(!r.prefs.quality_lock && r.prefs.profile==PXC_PREFERENCE_FPS &&
     r.quality>2u)r.quality=2u;
  if(r.prefs.reduce_motion && !was_reduced){
    bool changed=false;
    for(uint32_t i=0;i<r.max_motions;++i){
      auto& motion=r.motions[i];
      if(!motion.live)continue;
      auto* n=lookup(r,motion.config.node);
      if(n){
        float* dst=nullptr;
        switch(motion.config.property){
          case PXC_PROPERTY_X:dst=&n->desc.x;break;
          case PXC_PROPERTY_Y:dst=&n->desc.y;break;
          case PXC_PROPERTY_OPACITY:dst=&n->desc.opacity;break;
          case PXC_PROPERTY_WIDTH:dst=&n->desc.width;break;
          case PXC_PROPERTY_HEIGHT:dst=&n->desc.height;break;
          default:break;
        }
        if(dst){*dst=motion.config.destination;changed=true;}
      }
      motion.live=false;
    }
    if(changed){++r.scene_revision;r.frame.composed=false;}
  }
  if(r.prefs.quality_lock){
    r.quality=r.prefs.profile==PXC_PREFERENCE_QUALITY?3u:
              r.prefs.profile==PXC_PREFERENCE_FPS?1u:2u;
  }
  return PLF_OK;
}
plf_status telemetry_feed(Runtime& r,const pxc_telemetry* sample){
  if(!sample||sample->struct_size!=sizeof(*sample)||
     sample->reserved||sample->reserved2[0]||sample->reserved2[1]||
     sample->thermal_pressure>1000||sample->energy_pressure>1000||
     sample->gpu_valid>1||sample->power_save>1||
     sample->frame_ns==0 || sample->frame_ns>60000000000ull ||
     (sample->gpu_valid && (!sample->gpu_ns ||
        sample->gpu_ns>60000000000ull)))return PLF_INVALID_ARGUMENT;
  if(sample->sampled_at_ns<r.last_telemetry_time)return PLF_INVALID_ARGUMENT;
  r.last_telemetry_time=sample->sampled_at_ns;
  const uint32_t i=r.sample_cursor;
  r.frame_samples[i]=sample->frame_ns;
  r.cpu_samples[i]=sample->cpu_ns;
  r.gpu_samples[i]=sample->gpu_valid?sample->gpu_ns:0;
  if(sample->gpu_valid && r.gpu_count<PXC_MAX_FRAME_SAMPLES)++r.gpu_count;
  r.sample_cursor=(i+1)%PXC_MAX_FRAME_SAMPLES;
  if(r.sample_count<PXC_MAX_FRAME_SAMPLES)++r.sample_count;
  r.thermal_pressure=sample->thermal_pressure;
  r.energy_pressure=sample->energy_pressure;
  const uint64_t budget=1000000000ull/r.prefs.target_fps;
  const uint64_t previous=r.previous_frame_ns;
  r.previous_frame_ns=sample->frame_ns;
  if(!r.smoothed_frame_ns)r.smoothed_frame_ns=sample->frame_ns;
  else r.smoothed_frame_ns=(r.smoothed_frame_ns*7u+sample->frame_ns)/8u;
  if(sample->gpu_valid){
    if(!r.smoothed_gpu_ns)r.smoothed_gpu_ns=sample->gpu_ns;
    else r.smoothed_gpu_ns=(r.smoothed_gpu_ns*7u+sample->gpu_ns)/8u;
  }
  const uint64_t rising=previous && sample->frame_ns>previous?
     (sample->frame_ns-previous)/2u:0u;
  const uint64_t prediction=r.smoothed_frame_ns+
    std::min<uint64_t>(rising,budget*2u);
  if(sample->frame_ns>budget)++r.frames_over_budget;
  /* Hysteresis: bounded reaction to measured frame overruns and supplied
   * normalized thermal/energy signals. No proprietary OS/GPU controls. */
  const bool pressure=sample->frame_ns>budget+budget/10||
    (r.sample_count>=4 && prediction>budget+budget/10)||
    (sample->gpu_valid && r.smoothed_gpu_ns>budget*9/10)||
    sample->thermal_pressure>=730||
    sample->energy_pressure>=850||sample->power_save;
  const bool stable=r.smoothed_frame_ns<budget*8/10 &&
    (!sample->gpu_valid || r.smoothed_gpu_ns<budget*7/10) &&
    sample->thermal_pressure<500&&sample->energy_pressure<650 &&
    !sample->power_save;
  if(!r.prefs.quality_lock){
    if(pressure){
      r.degrade_streak=std::min<uint32_t>(4u,r.degrade_streak+1u);
      r.recover_streak=0;
    }
    else if(stable){
      r.recover_streak=std::min<uint32_t>(90u,r.recover_streak+1u);
      r.degrade_streak=0;
    }
    else{r.degrade_streak=0;r.recover_streak=0;}
    uint32_t new_quality=r.quality;
    if(r.degrade_streak>=4 && r.quality>0){
      --new_quality;r.degrade_streak=0;
    }else if(r.recover_streak>=90 && r.quality<3){
      ++new_quality;r.recover_streak=0;
    }
    if(sample->thermal_pressure>=930)new_quality=0;
    if(new_quality!=r.quality){
      r.quality=new_quality;
      ++r.scene_revision;
      r.frame.composed=false;
    }
  }
  return PLF_OK;
}
} // namespace composition
