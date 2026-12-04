#include "experience/composition/src/composition_internal.hpp"
namespace composition {
namespace {
float* property(Node& node,uint32_t kind){
  switch(kind){
    case PXC_PROPERTY_X:return &node.desc.x;
    case PXC_PROPERTY_Y:return &node.desc.y;
    case PXC_PROPERTY_OPACITY:return &node.desc.opacity;
    case PXC_PROPERTY_WIDTH:return &node.desc.width;
    case PXC_PROPERTY_HEIGHT:return &node.desc.height;
    default:return nullptr;
  }
}
bool valid_destination(uint32_t kind,float v){
  if(!finite(v))return false;
  if(kind==PXC_PROPERTY_OPACITY)return v>=0.f&&v<=1.f;
  if(kind==PXC_PROPERTY_WIDTH||kind==PXC_PROPERTY_HEIGHT)return v>=0.f;
  return true;
}
}
plf_status motion_start(Runtime& r,pxc_motion* desc){
  if(!desc || desc->struct_size!=sizeof(*desc)||desc->reserved||
     desc->property<PXC_PROPERTY_X||desc->property>PXC_PROPERTY_HEIGHT||
     !desc->duration_ns || desc->duration_ns>120ull*1000000000ull ||
     !valid_destination(desc->property,desc->destination) ||
     !finite(desc->stiffness)||!finite(desc->damping)||
     desc->easing>PXC_EASE_SPRING||
     desc->stiffness<0||desc->stiffness>1000||
     desc->damping<0||desc->damping>1000)return PLF_INVALID_ARGUMENT;
  auto* node=lookup(r,desc->node);
  if(!node)return PLF_NOT_FOUND;
  float* current=property(*node,desc->property);
  if(!current)return PLF_INVALID_ARGUMENT;
  if(r.prefs.reduce_motion){
    *current=desc->destination;
    ++r.scene_revision;r.frame.composed=false;
    desc->id=0;return PLF_OK;
  }
  /* One writer per node/property. Interrupt an existing animation in-place,
   * carrying the value already displayed into its new trajectory. */
  Motion* slot=nullptr;
  for(uint32_t i=0;i<r.max_motions;++i)if(r.motions[i].live &&
     r.motions[i].config.node==desc->node &&
     r.motions[i].config.property==desc->property){
    slot=&r.motions[i];break;
  }
  if(!slot)for(uint32_t i=0;i<r.max_motions;++i)
    if(!r.motions[i].live){slot=&r.motions[i];break;}
  if(!slot)return PLF_QUEUE_FULL;
  if(r.next_motion==UINT64_MAX)return PLF_INVALID_STATE;
  *slot={};slot->live=true;slot->id=++r.next_motion;
  slot->config=*desc;slot->config.id=slot->id;
  slot->initial=*current;slot->last_ns=0;slot->active_start=0;
  slot->begun=false;desc->id=slot->id;
  return PLF_OK;
}
plf_status motion_cancel(Runtime& r,uint64_t id){
  if(!id)return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<r.max_motions;++i){
    auto& m=r.motions[i];
    if(m.live && m.id==id){m.live=false;return PLF_OK;}
  }
  return PLF_NOT_FOUND;
}
plf_status tick(Runtime& r,uint64_t now){
  if(now<r.now_ns)return PLF_INVALID_ARGUMENT;
  ple_timeline_snapshot time{};
  time.struct_size=sizeof(time);
  auto status=r.ee->timeline_step(r.experience,now,&time);
  if(status!=PLF_OK)return status;
  r.now_ns=now;
  ple_snapshot engine{};engine.struct_size=sizeof(engine);
  status=r.ee->snapshot(r.experience,&engine);
  if(status!=PLF_OK)return status;
  if(engine.state!=PLE_ACTIVE)return PLF_OK; /* suspend freezes animation */
  bool dirty=false;
  /* Focused animations take precedence under pressure. Other slots are
   * serviced round-robin, so low quality does not starve old animations. */
  const uint32_t allowance=r.quality==0?16u:
    r.quality==1?32u:r.quality==2?64u:r.max_motions;
  uint32_t updated=0;
  for(uint32_t i=0;i<r.max_motions;++i){
    const uint32_t index=(r.motion_cursor+i)%r.max_motions;
    auto& m=r.motions[index];
    if(updated>=allowance && m.config.node!=r.focus)continue;
    if(!m.live || now<m.config.start_ns)continue;
    ++updated;
    auto* node=lookup(r,m.config.node);
    if(!node){m.live=false;continue;}
    float* out=property(*node,m.config.property);
    if(!out){m.live=false;continue;}
    if(!m.begun){
      m.begun=true;m.active_start=time.active_ns;
      m.last_ns=time.active_ns;
    }
    const uint64_t elapsed=time.active_ns-m.active_start;
    const float t=clamp(static_cast<float>(
      static_cast<double>(elapsed)/static_cast<double>(m.config.duration_ns)),
      0.f,1.f);
    float value=*out;
    if(m.config.easing==PXC_EASE_SPRING){
      /* Semi-implicit stable integration with substeps capped to 1/120 s.
       * Host catch-up is clamped to avoid unbounded work on resume. */
      uint64_t pending=time.active_ns>=m.last_ns?time.active_ns-m.last_ns:0;
      pending=std::min<uint64_t>(pending,250000000ull);
      const float stiffness=m.config.stiffness>0?m.config.stiffness:180.f;
      const float damping=m.config.damping>0?m.config.damping:26.f;
      while(pending){
        const uint64_t slice=std::min<uint64_t>(pending,8333333ull);
        const float dt=static_cast<float>(slice)/1000000000.f;
        m.velocity+=(m.config.destination-value)*stiffness*dt;
        m.velocity-=m.velocity*clamp(damping*dt,0.f,1.f);
        value+=m.velocity*dt;
        pending-=slice;
      }
      m.last_ns=time.active_ns;
      if(t>=1.f && std::fabs(value-m.config.destination)<0.002f &&
         std::fabs(m.velocity)<0.002f){
        value=m.config.destination;m.live=false;
      }
      /* Physical motion must still have a deterministic terminal bound. */
      if(elapsed>m.config.duration_ns+300000000ull){
        value=m.config.destination;m.live=false;
      }
    }else{
      const float ease=m.config.easing==PXC_EASE_CUBIC ?
                       t*t*(3.f-2.f*t):t;
      value=m.initial+(m.config.destination-m.initial)*ease;
      if(t>=1.f){value=m.config.destination;m.live=false;}
    }
    if(m.config.property==PXC_PROPERTY_OPACITY)value=clamp(value,0.f,1.f);
    if(m.config.property==PXC_PROPERTY_WIDTH||
       m.config.property==PXC_PROPERTY_HEIGHT)value=std::max(0.f,value);
    if(!finite(value)){value=m.config.destination;m.live=false;}
    if(*out!=value){*out=value;dirty=true;}
  }
  r.motion_cursor=(r.motion_cursor+std::min<uint32_t>(allowance,r.max_motions))%r.max_motions;
  if(dirty){++r.scene_revision;r.frame.composed=false;}
  return PLF_OK;
}
} // namespace composition
