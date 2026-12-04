#include "experience/abi/postlain_experience.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr,"FAIL %s:%d %s\n",__FILE__,__LINE__,#x); abort(); } } while(0)
int main(void) {
  const ple_api_v1* api=ple_get_api(1,0);
  CHECK(api && api->struct_size==sizeof(*api) && api->major==1 && api->minor==0);
  CHECK(!ple_get_api(2,0) && !ple_get_api(1,1));
  const plp_api_v1* platform=plp_get_api(1,0);
  CHECK(platform);
  plp_adapter_v1 adapter={0}; adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=NULL;
  CHECK(platform->create(&adapter,&host)==PLF_OK && host);
  ple_create_options options={0}; options.struct_size=sizeof(options);
  options.event_capacity=2; options.memory_budget_bytes=16384;
  options.frame_budget_ns=1000; options.platform_host=host;
  ple_engine* engine=NULL;
  CHECK(api->create(&options,&engine)==PLF_OK && engine);
  CHECK(api->activate(engine)==PLF_INVALID_STATE);
  CHECK(api->prepare(engine)==PLF_OK);
  CHECK(api->activate(engine)==PLF_INVALID_STATE);
  ple_surface surface={0}; surface.struct_size=sizeof(surface);
  surface.width=1280; surface.height=720; surface.generation=1;
  surface.native_surface=(void*)(uintptr_t)1;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->attach_surface(engine,&surface)==PLF_INVALID_STATE);
  CHECK(api->activate(engine)==PLF_OK);
  ple_frame_token token={0}; token.struct_size=sizeof(token);
  CHECK(api->begin_frame(engine,100,&token)==PLF_OK && token.sequence==1);
  CHECK(api->begin_frame(engine,101,&token)==PLF_INVALID_STATE);
  CHECK(api->suspend(engine)==PLF_INVALID_STATE);
  CHECK(api->end_frame(engine,&token,1101)==PLF_OK);
  CHECK(api->end_frame(engine,&token,1102)==PLF_INVALID_STATE);
  ple_event ev={0}; ev.struct_size=sizeof(ev);
  ev.kind=PLE_EVENT_KEY; ev.surface_generation=1; ev.timestamp_ns=1; ev.code=99;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  ev.timestamp_ns=2; ev.code=100;
  CHECK(api->push_event(engine,&ev)==PLF_OK);
  CHECK(api->push_event(engine,&ev)==PLF_QUEUE_FULL);
  ple_event out={0}; out.struct_size=sizeof(out);
  CHECK(api->pop_event(engine,&out)==PLF_OK && out.code==99);
  CHECK(api->pop_event(engine,&out)==PLF_OK && out.code==100);
  CHECK(api->pop_event(engine,&out)==PLF_NOT_FOUND);
  CHECK(api->begin_frame(engine,2000,&token)==PLF_OK);
  CHECK(api->detach_surface(engine)==PLF_OK);
  CHECK(api->end_frame(engine,&token,2100)==PLF_INVALID_STATE);
  CHECK(api->resume(engine)==PLF_INVALID_STATE);
  surface.generation=2;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->resume(engine)==PLF_OK);
  CHECK(api->report_fault(engine)==PLF_OK);
  CHECK(api->recover(engine)==PLF_OK);
  CHECK(api->activate(engine)==PLF_INVALID_STATE);
  surface.generation=3;
  CHECK(api->attach_surface(engine,&surface)==PLF_OK);
  CHECK(api->activate(engine)==PLF_OK);
  ple_snapshot snap={0}; snap.struct_size=sizeof(snap);
  CHECK(api->snapshot(engine,&snap)==PLF_OK);
  CHECK(snap.frames_started==2 && snap.frames_completed==1);
  CHECK(snap.frames_aborted==1 && snap.frame_deadline_misses==1);
  CHECK(snap.events_accepted==2 && snap.events_rejected==1 && snap.faults==1);
  CHECK(snap.owned_bytes<=snap.memory_budget_bytes);
  CHECK(api->destroy_checked(&engine)==PLF_INVALID_STATE && engine);
  CHECK(api->stop(engine)==PLF_OK && api->stop(engine)==PLF_OK);
  CHECK(api->destroy_checked(&engine)==PLF_OK && engine==NULL);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK && !host);
  options.platform_host=NULL;
  CHECK(api->create(&options,&engine)==PLF_INVALID_ARGUMENT && engine==NULL);
  puts("Experience Engine C ABI and lifecycle contract PASS");
}
