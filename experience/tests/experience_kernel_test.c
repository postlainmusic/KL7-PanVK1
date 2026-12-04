#include "experience/abi/postlain_experience.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr,"KERNEL FAIL %s:%d %s\n",__FILE__,__LINE__,#x); abort(); } } while(0)
int main(void) {
  const ple_api_v1* api=ple_get_api(1,1);
  CHECK(api && api->minor>=1 && api->struct_size==sizeof(*api));
  CHECK(ple_get_api(1,0)==api && !ple_get_api(1,2));
  CHECK(offsetof(ple_api_v1,cancel_frame)>offsetof(ple_api_v1,snapshot));
  const plp_api_v1* platform=plp_get_api(1,0);
  plp_adapter_v1 adapter={0}; adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=NULL;
  CHECK(platform->create(&adapter,&host)==PLF_OK);
  ple_create_options opts={0}; opts.struct_size=sizeof(opts);
  opts.platform_host=host; opts.event_capacity=4; opts.memory_budget_bytes=16384;
  opts.frame_budget_ns=100;
  ple_engine* engine=NULL;
  CHECK(api->create(&opts,&engine)==PLF_OK);
  ple_timeline_snapshot clock={0}; clock.struct_size=sizeof(clock);
  CHECK(api->timeline_step(engine,10,&clock)==PLF_INVALID_STATE);
  CHECK(api->prepare(engine)==PLF_OK);
  CHECK(api->timeline_step(engine,100,&clock)==PLF_OK && clock.now_ns==100);
  CHECK(api->timeline_step(engine,99,&clock)==PLF_INVALID_ARGUMENT);
  CHECK(api->timeline_step(engine,110,&clock)==PLF_OK && clock.idle_ns==10);
  ple_surface surface={0}; surface.struct_size=sizeof(surface);
  surface.native_surface=(void*)(uintptr_t)1; surface.width=640; surface.height=480;
  surface.generation=1;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->activate(engine)==PLF_OK);
  CHECK(api->timeline_step(engine,140,&clock)==PLF_OK && clock.active_ns==30);
  CHECK(api->suspend(engine)==PLF_OK);
  CHECK(api->timeline_step(engine,170,&clock)==PLF_OK && clock.paused_ns==30);
  CHECK(api->resume(engine)==PLF_OK);
  CHECK(api->timeline_step(engine,190,&clock)==PLF_OK && clock.active_ns==50);
  CHECK(api->timeline_snapshot(engine,&clock)==PLF_OK && clock.now_ns==190);
  ple_state_entry state={0}; state.struct_size=sizeof(state);
  CHECK(api->state_put(engine,42,100,0,&state)==PLF_OK && state.revision>0);
  const uint64_t old_revision=state.revision;
  CHECK(api->state_put(engine,42,101,0,&state)==PLF_INVALID_STATE);
  CHECK(api->state_put(engine,42,101,old_revision,&state)==PLF_OK &&
        state.revision>old_revision);
  CHECK(api->state_get(engine,42,&state)==PLF_OK && state.value==101);
  CHECK(api->state_remove(engine,42,old_revision)==PLF_INVALID_STATE);
  CHECK(api->state_remove(engine,42,state.revision)==PLF_OK);
  CHECK(api->state_get(engine,42,&state)==PLF_NOT_FOUND);
  CHECK(api->state_put(engine,42,102,0,&state)==PLF_OK);
  ple_route_rule general={0}; general.struct_size=sizeof(general);
  general.kind_mask=1u<<(PLE_EVENT_KEY-1); general.priority=1;
  ple_route_rule specific=general;
  specific.match_code=1; specific.code=77; specific.priority=8;
  uint64_t first=0, second=0;
  CHECK(api->route_add(engine,&general,&first)==PLF_OK && first>0);
  CHECK(api->route_add(engine,&specific,&second)==PLF_OK && second>first);
  ple_event ev={0}; ev.struct_size=sizeof(ev);
  ev.kind=PLE_EVENT_KEY; ev.surface_generation=1; ev.timestamp_ns=1; ev.code=77;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  ev.code=11; ev.timestamp_ns=2;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  ple_routed_event routed={0}; routed.struct_size=sizeof(routed);
  CHECK(api->pop_routed_event(engine,&routed)==PLF_OK &&
        routed.route_id==second && routed.event.code==77);
  CHECK(api->pop_routed_event(engine,&routed)==PLF_OK &&
        routed.route_id==first && routed.event.code==11);
  CHECK(api->pop_routed_event(engine,&routed)==PLF_NOT_FOUND);
  ev.code=77; ev.timestamp_ns=3;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  CHECK(api->route_remove(engine,second)==PLF_OK);
  CHECK(api->pop_routed_event(engine,&routed)==PLF_NOT_FOUND);
  CHECK(api->route_remove(engine,second)==PLF_NOT_FOUND);
  ev.timestamp_ns=4;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  CHECK(api->pop_routed_event(engine,&routed)==PLF_OK && routed.route_id==first);
  ple_frame_token frame={0}; frame.struct_size=sizeof(frame);
  CHECK(api->begin_frame(engine,200,&frame)==PLF_OK);
  CHECK(api->cancel_frame(engine,&frame)==PLF_OK);
  CHECK(api->cancel_frame(engine,&frame)==PLF_INVALID_STATE);
  CHECK(api->begin_frame(engine,220,&frame)==PLF_OK);
  CHECK(api->end_frame(engine,&frame,250)==PLF_OK);
  CHECK(api->timeline_snapshot(engine,&clock)==PLF_OK &&
        clock.active_ns==110 && clock.paused_ns==30 && clock.idle_ns==10);
  ple_kernel_snapshot snap={0}; snap.struct_size=sizeof(snap);
  CHECK(api->kernel_snapshot(engine,&snap)==PLF_OK);
  CHECK(snap.state_count==1 && snap.route_count==1 && snap.purged_events==1);
  CHECK(snap.lifecycle_revision>0 && snap.session_generation==1);
  CHECK(api->report_fault(engine)==PLF_OK);
  CHECK(api->state_get(engine,42,&state)==PLF_OK && state.value==102);
  CHECK(api->recover(engine)==PLF_OK);
  CHECK(api->activate(engine)==PLF_INVALID_STATE);
  surface.generation=2;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->activate(engine)==PLF_OK);
  CHECK(api->stop(engine)==PLF_OK);
  CHECK(api->kernel_snapshot(engine,&snap)==PLF_OK &&
        snap.state_count==0 && snap.route_count==0);
  CHECK(api->prepare(engine)==PLF_OK);
  CHECK(api->kernel_snapshot(engine,&snap)==PLF_OK &&
        snap.session_generation==2 && snap.timeline.active_ns==0);
  CHECK(api->stop(engine)==PLF_OK);
  CHECK(api->destroy_checked(&engine)==PLF_OK && !engine);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK && !host);
  puts("Experience Kernel C99: timeline state routing frame and lifecycle PASS");
  return 0;
}
