#include "experience/composition/src/composition_internal.hpp"
namespace composition {
namespace {
plf_status action(Runtime& r,uint32_t kind,uint64_t node,uint32_t code,
                  float x,float y,uint64_t ns){
  if(r.action_count==r.actions.size()){++r.action_drops;return PLF_QUEUE_FULL;}
  pxc_action out{};out.struct_size=sizeof(out);
  out.kind=kind;out.node=node;out.code=code;out.x=x;out.y=y;
  out.timestamp_ns=ns;
  r.actions[(r.action_head+r.action_count)%r.actions.size()].event=out;
  ++r.action_count;return PLF_OK;
}
bool focusable(const Node& n){
  return n.live && n.effective_visible &&
         (n.desc.flags&PXC_FOCUSABLE) && n.effective_opacity>0.f;
}
plf_status select(Runtime& r,uint64_t id,uint64_t ns){
  if(id && !lookup(r,id))return PLF_NOT_FOUND;
  if(id && !focusable(*lookup(r,id)))return PLF_INVALID_STATE;
  if(r.focus==id)return PLF_OK;
  const auto emitted=action(r,PXC_ACTION_FOCUS,id,0,0,0,ns);
  if(emitted!=PLF_OK)return emitted;
  r.focus=id;++r.scene_revision;r.frame.composed=false;
  return PLF_OK;
}
uint32_t mapped(const Runtime& r,uint32_t code){
  for(uint32_t i=0;i<r.remap_count;++i)
    if(r.remap_from[i]==code)return r.remap_to[i];
  return code;
}
uint64_t hit(Runtime& r,float x,float y){
  uint64_t chosen=0;
  float top=-std::numeric_limits<float>::infinity();
  uint32_t depth=0;
  for(uint32_t i=0;i<r.max_nodes;++i){
    const auto& node=r.nodes[i];
    if(!focusable(node)||!inside(node.world,x,y)||!inside(node.clip,x,y))
      continue;
    if(!chosen||node.desc.z>top||
       (node.desc.z==top&&node.depth>=depth)){
      chosen=node.desc.id;top=node.desc.z;depth=node.depth;
    }
  }
  return chosen;
}
}
plf_status focus_set(Runtime& r,uint64_t id){
  const auto status=layout(r);
  if(status!=PLF_OK)return status;
  return select(r,id,r.now_ns);
}
plf_status focus_move(Runtime& r,uint32_t direction,uint64_t* out){
  if(!out || direction<PXC_FOCUS_LEFT || direction>PXC_FOCUS_DOWN)
    return PLF_INVALID_ARGUMENT;
  const auto laid=layout(r);
  if(laid!=PLF_OK)return laid;
  auto* current=lookup(r,r.focus);
  const float cx=current?current->world.x+current->world.w*0.5f:0.f;
  const float cy=current?current->world.y+current->world.h*0.5f:0.f;
  float best=std::numeric_limits<float>::infinity();
  uint64_t id=0;
  for(uint32_t i=0;i<r.max_nodes;++i){
    const auto& node=r.nodes[i];
    if(!focusable(node)||node.desc.id==r.focus)continue;
    const float x=node.world.x+node.world.w*0.5f;
    const float y=node.world.y+node.world.h*0.5f;
    const float dx=x-cx,dy=y-cy;
    const bool valid=!current ||
      (direction==PXC_FOCUS_LEFT&&dx<0)||
      (direction==PXC_FOCUS_RIGHT&&dx>0)||
      (direction==PXC_FOCUS_UP&&dy<0)||
      (direction==PXC_FOCUS_DOWN&&dy>0);
    if(!valid)continue;
    const float major=(direction==PXC_FOCUS_LEFT||direction==PXC_FOCUS_RIGHT)?
                       std::fabs(dx):std::fabs(dy);
    const float cross=(direction==PXC_FOCUS_LEFT||direction==PXC_FOCUS_RIGHT)?
                       std::fabs(dy):std::fabs(dx);
    const float distance=current?major+cross*2.f:x+y;
    if(distance<best || (distance==best && node.desc.id<id)){
      best=distance;id=node.desc.id;
    }
  }
  if(!id){
    *out=r.focus;
    return r.focus?PLF_NOT_FOUND:PLF_INVALID_STATE;
  }
  const auto selected=select(r,id,r.now_ns);
  if(selected==PLF_OK)*out=r.focus;
  return selected;
}
plf_status remap_set(Runtime& r,const pxc_remap* entry){
  if(!entry||entry->struct_size!=sizeof(*entry)||entry->reserved||
     !entry->source_code)return PLF_INVALID_ARGUMENT;
  for(uint32_t i=0;i<r.remap_count;++i)if(r.remap_from[i]==entry->source_code){
    if(entry->mapped_code){
      r.remap_to[i]=entry->mapped_code;
    }else{
      for(uint32_t j=i+1;j<r.remap_count;++j){
        r.remap_from[j-1]=r.remap_from[j];r.remap_to[j-1]=r.remap_to[j];
      }
      --r.remap_count;
    }
    return PLF_OK;
  }
  if(!entry->mapped_code)return PLF_NOT_FOUND;
  if(r.remap_count==r.remap_from.size())return PLF_QUEUE_FULL;
  const uint32_t index=r.remap_count++;
  r.remap_from[index]=entry->source_code;r.remap_to[index]=entry->mapped_code;
  return PLF_OK;
}
plf_status input(Runtime& r,const pxc_input* value){
  if(!value || value->struct_size!=sizeof(*value) ||
     value->kind<PLE_EVENT_KEY||value->kind>PLE_EVENT_SYSTEM ||
     !finite(value->x)||!finite(value->y) ||
     value->action<PXC_INPUT_DOWN||value->action>PXC_INPUT_MOVE ||
     value->timestamp_ns<r.last_input_time)return PLF_INVALID_ARGUMENT;
  const uint32_t key=mapped(r,value->code);
  const auto status=layout(r);
  if(status!=PLF_OK)return status;
  r.last_input_time=value->timestamp_ns;
  ++r.inputs;
  if(value->kind==PLE_EVENT_POINTER){
    const uint64_t target=hit(r,value->x,value->y);
    if(value->action==PXC_INPUT_DOWN && target){
      if(r.action_count+2>r.actions.size())return PLF_QUEUE_FULL;
      const auto focused=select(r,target,value->timestamp_ns);
      if(focused!=PLF_OK)return focused;
      return action(r,PXC_ACTION_POINTER,target,key,value->x,value->y,
                    value->timestamp_ns);
    }
    if(value->action==PXC_INPUT_MOVE && target && target!=r.focus)
      return select(r,target,value->timestamp_ns);
    if(value->action==PXC_INPUT_UP && target)
      return action(r,PXC_ACTION_ACTIVATE,target,key,value->x,value->y,
                    value->timestamp_ns);
    return PLF_OK;
  }
  uint32_t direction=0;
  if(value->kind==PLE_EVENT_GAMEPAD && value->action==PXC_INPUT_MOVE){
    if(value->x<-0.55f)direction=PXC_FOCUS_LEFT;
    else if(value->x>0.55f)direction=PXC_FOCUS_RIGHT;
    else if(value->y<-0.55f)direction=PXC_FOCUS_UP;
    else if(value->y>0.55f)direction=PXC_FOCUS_DOWN;
    if(!direction)return PLF_OK;
  }
  if(value->action!=PXC_INPUT_DOWN && !direction)return PLF_OK;
  if(key==21)direction=PXC_FOCUS_LEFT;
  else if(key==22)direction=PXC_FOCUS_RIGHT;
  else if(key==19)direction=PXC_FOCUS_UP;
  else if(key==20)direction=PXC_FOCUS_DOWN;
  if(direction){
    uint64_t result=0;
    const auto moved=focus_move(r,direction,&result);
    return moved==PLF_NOT_FOUND?static_cast<plf_status>(PLF_OK):moved;
  }
  if(key==66||key==96||key==23||key==62){
    if(!r.focus)return PLF_NOT_FOUND;
    return action(r,PXC_ACTION_ACTIVATE,r.focus,key,0,0,value->timestamp_ns);
  }
  if(key==4||key==97||key==111)
    return action(r,PXC_ACTION_BACK,r.focus,key,0,0,value->timestamp_ns);
  return PLF_OK;
}
plf_status input_drain(Runtime& r,uint32_t maximum,uint32_t* out){
  if(!out || !maximum || maximum>4096)return PLF_INVALID_ARGUMENT;
  *out=0;
  for(uint32_t i=0;i<maximum;++i){
    ple_routed_event routed{};routed.struct_size=sizeof(routed);
    const auto status=r.ee->pop_routed_event(r.experience,&routed);
    if(status==PLF_NOT_FOUND)return PLF_OK;
    if(status!=PLF_OK)return status;
    pxc_input in{};in.struct_size=sizeof(in);
    in.kind=routed.event.kind;in.code=routed.event.code;
    in.timestamp_ns=routed.event.timestamp_ns;
    if(in.kind==PLE_EVENT_POINTER){
      const uint64_t packed=static_cast<uint64_t>(routed.event.value);
      const int32_t x=static_cast<int32_t>(packed>>32);
      const int32_t y=static_cast<int32_t>(packed&0xffffffffu);
      in.x=static_cast<float>(x)/1000.f;
      in.y=static_cast<float>(y)/1000.f;
      const uint32_t event_action=in.code&255u;
      in.action=(event_action==1||event_action==6)?PXC_INPUT_UP:
                event_action==2?PXC_INPUT_MOVE:PXC_INPUT_DOWN;
    }else if(in.kind==PLE_EVENT_GAMEPAD && in.code==2){
      const uint64_t packed=static_cast<uint64_t>(routed.event.value);
      const int32_t x=static_cast<int32_t>(packed>>32);
      const int32_t y=static_cast<int32_t>(packed&0xffffffffu);
      in.x=static_cast<float>(x)/32767.f;
      in.y=static_cast<float>(y)/32767.f;
      in.action=PXC_INPUT_MOVE;
    }else{
      /* Android AKeyEvent action 0=DOWN, 1=UP */
      in.action=routed.event.value==1?PXC_INPUT_UP:PXC_INPUT_DOWN;
    }
    const auto accepted=input(r,&in);
    if(accepted!=PLF_OK && accepted!=PLF_NOT_FOUND)return accepted;
    ++*out;
  }
  return PLF_OK;
}
plf_status action_poll(Runtime& r,pxc_action* out){
  if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  if(!r.action_count)return PLF_NOT_FOUND;
  *out=r.actions[r.action_head].event;
  r.action_head=(r.action_head+1)%r.actions.size();
  --r.action_count;return PLF_OK;
}
} // namespace composition
