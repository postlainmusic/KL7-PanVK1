#include "experience/bridge/abi/postlain_technology_bridge.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do { if(!(x)){fprintf(stderr,"BRIDGE FAIL %s:%d: %s\n",__FILE__,__LINE__,#x);abort();} }while(0)
int main(void){
  const plt_api_v1* api=plt_get_api(1,0);
  CHECK(api && api->major==1 && api->minor==3 &&
        api->struct_size==sizeof(*api));
  CHECK(!plt_get_api(2,0) && !plt_get_api(1,4));
  const plp_api_v1* platform=plp_get_api(1,0);
  plp_adapter_v1 adapter={0};adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=NULL;CHECK(platform->create(&adapter,&host)==PLF_OK);
  const ple_api_v1* ee=ple_get_api(1,1);
  ple_create_options opts={0};opts.struct_size=sizeof(opts);
  opts.platform_host=host;opts.event_capacity=4;opts.memory_budget_bytes=65536;
  ple_engine* engine=NULL;CHECK(ee->create(&opts,&engine)==PLF_OK);
  plt_config config={0};config.struct_size=sizeof(config);
  config.experience=engine;config.present_policy=PLT_PRESENT_LOW_LATENCY;
  plt_bridge* bridge=NULL;
  CHECK(api->create(&config,&bridge)==PLF_OK && bridge);
  CHECK(api->destroy_checked(NULL)==PLF_INVALID_ARGUMENT);
  plt_snapshot snapshot={0};snapshot.struct_size=sizeof(snapshot);
  CHECK(api->snapshot(bridge,&snapshot)==PLF_OK);
  CHECK(snapshot.gpu_backend==PLT_GPU_NONE && snapshot.surface_attached==0);
  CHECK(snapshot.present_policy==PLT_PRESENT_LOW_LATENCY);
  CHECK(api->attach_window(bridge,NULL,1)==PLF_INVALID_ARGUMENT);
  CHECK(api->attach_window(bridge,(void*)(uintptr_t)1,0)==PLF_INVALID_ARGUMENT);
  CHECK(api->attach_window(bridge,(void*)(uintptr_t)1,1)==PLF_NOT_FOUND);
  CHECK(api->detach_window(bridge)==PLF_NOT_FOUND);
  plt_color_frame frame={0};frame.struct_size=sizeof(frame);frame.now_ns=123;
  frame.rgba[0]=0.25f;frame.rgba[3]=1.0f;
  CHECK(api->present_clear(bridge,&frame)==PLF_NOT_FOUND);
  frame.rgba[0]=2.0f;
  CHECK(api->present_clear(bridge,&frame)==PLF_INVALID_ARGUMENT);
  plt_audio_config audio={0};audio.struct_size=sizeof(audio);
  audio.sample_rate=48000;audio.channels=2;audio.ring_frames=1024;
  CHECK(api->audio_start(bridge,&audio)==PLF_NOT_FOUND);
  audio.channels=0;
  CHECK(api->audio_start(bridge,&audio)==PLF_INVALID_ARGUMENT);
  int16_t pcm[16]={0};
  CHECK(api->audio_write(bridge,pcm,8)==PLF_NOT_FOUND);
  CHECK(api->audio_stop(bridge)==PLF_NOT_FOUND);
  CHECK(api->input_dispatch(bridge,(void*)(uintptr_t)1)==PLF_NOT_FOUND);
  CHECK(api->snapshot(bridge,&snapshot)==PLF_OK &&
        snapshot.frames_presented==0 && snapshot.input_events==0);
  CHECK(api->destroy_checked(&bridge)==PLF_OK && bridge==NULL);
  CHECK(ee->destroy_checked(&engine)==PLF_OK && engine==NULL);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK);
  puts("Technology Bridge C99 ABI, ownership, validation and unsupported-host behavior PASS");
  return 0;
}
