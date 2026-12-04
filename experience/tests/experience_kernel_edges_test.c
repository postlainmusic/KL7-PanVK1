#include "experience/abi/postlain_experience.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if(!(x)){fprintf(stderr,"EE EDGE %s:%d %s\n",__FILE__,__LINE__,#x);abort();} }while(0)
int main(void) {
  const plp_api_v1* platform=plp_get_api(1,0);
  const ple_api_v1* api=ple_get_api(1,1);
  plp_adapter_v1 adapter={0}; adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=NULL; CHECK(platform->create(&adapter,&host)==PLF_OK);
  ple_create_options options={0}; options.struct_size=sizeof(options);
  options.event_capacity=4; options.platform_host=host;
  options.memory_budget_bytes=1;
  ple_engine* engine=NULL;
  CHECK(api->create(&options,&engine)==PLF_OUT_OF_MEMORY && !engine);
  options.memory_budget_bytes=65536;
  CHECK(api->create(&options,&engine)==PLF_OK);
  CHECK(api->prepare(engine)==PLF_OK);
  ple_state_entry state={0}; state.struct_size=sizeof(state);
  for(uint64_t i=1;i<=PLE_MAX_STATE_SLOTS;++i)
    CHECK(api->state_put(engine,i,(int64_t)i,0,&state)==PLF_OK);
  CHECK(api->state_put(engine,10000,7,0,&state)==PLF_OUT_OF_MEMORY);
  ple_kernel_snapshot snapshot={0}; snapshot.struct_size=sizeof(snapshot);
  CHECK(api->kernel_snapshot(engine,&snapshot)==PLF_OK &&
        snapshot.state_count==PLE_MAX_STATE_SLOTS);
  CHECK(api->state_get(engine,1,&state)==PLF_OK && state.value==1);
  CHECK(api->state_remove(engine,1,state.revision)==PLF_OK);
  CHECK(api->state_put(engine,10000,7,0,&state)==PLF_OK);
  ple_route_rule rule={0};rule.struct_size=sizeof(rule);
  rule.kind_mask=1u; rule.priority=1;
  uint64_t ids[PLE_MAX_ROUTES]={0};
  for(unsigned i=0;i<PLE_MAX_ROUTES;++i) {
    rule.code=i; rule.match_code=1;
    CHECK(api->route_add(engine,&rule,&ids[i])==PLF_OK);
  }
  CHECK(api->route_add(engine,&rule,&ids[0])==PLF_QUEUE_FULL);
  CHECK(api->route_remove(engine,ids[3])==PLF_OK);
  rule.match_code=0;rule.code=0;
  uint64_t replacement=0;
  CHECK(api->route_add(engine,&rule,&replacement)==PLF_OK);
  CHECK(replacement>ids[PLE_MAX_ROUTES-1]);
  ple_surface surface={0};surface.struct_size=sizeof(surface);
  surface.native_surface=(void*)(uintptr_t)1;surface.generation=1;
  surface.width=1920;surface.height=1080;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->activate(engine)==PLF_OK);
  ple_event ev={0};ev.struct_size=sizeof(ev);
  ev.kind=PLE_EVENT_KEY;ev.code=100;ev.timestamp_ns=1;ev.surface_generation=1;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  ple_routed_event out={0};out.struct_size=sizeof(out);
  CHECK(api->pop_routed_event(engine,&out)==PLF_OK && out.route_id==replacement);
  CHECK(api->route_remove(engine,replacement)==PLF_OK);
  ev.timestamp_ns=2;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  CHECK(api->pop_routed_event(engine,&out)==PLF_OK && out.route_id==0);
  ple_timeline_snapshot clock={0};clock.struct_size=sizeof(clock);
  CHECK(api->timeline_step(engine,100,&clock)==PLF_OK);
  CHECK(api->timeline_step(engine,101,&clock)==PLF_OK);
  CHECK(api->timeline_step(engine,99,&clock)==PLF_INVALID_ARGUMENT);
  ple_frame_token token={0};token.struct_size=sizeof(token);
  CHECK(api->begin_frame(engine,200,&token)==PLF_OK);
  ple_frame_token fake=token;fake.sequence+=1;
  CHECK(api->cancel_frame(engine,&fake)==PLF_INVALID_STATE);
  CHECK(api->end_frame(engine,&fake,210)==PLF_INVALID_STATE);
  CHECK(api->cancel_frame(engine,&token)==PLF_OK);
  CHECK(api->begin_frame(engine,220,&token)==PLF_OK);
  CHECK(api->end_frame(engine,&token,219)==PLF_INVALID_ARGUMENT);
  CHECK(api->end_frame(engine,&token,225)==PLF_OK);
  CHECK(api->suspend(engine)==PLF_OK);
  CHECK(api->timeline_step(engine,300,&clock)==PLF_OK && clock.paused_ns==75);
  CHECK(api->resume(engine)==PLF_OK);
  CHECK(api->stop(engine)==PLF_OK);
  CHECK(api->kernel_snapshot(engine,&snapshot)==PLF_OK &&
        snapshot.state_count==0 && snapshot.route_count==0);
  CHECK(api->destroy_checked(&engine)==PLF_OK && !engine);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK);
  puts("Experience Kernel exhaustive state/route capacity, fallback and frame errors PASS");
  return 0;
}
