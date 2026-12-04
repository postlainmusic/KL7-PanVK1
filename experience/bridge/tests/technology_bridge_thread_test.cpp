#include "experience/bridge/abi/postlain_technology_bridge.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <thread>
#define CHECK(x) do{if(!(x)){std::fprintf(stderr,"BRIDGE THREAD FAIL %d: %s\n",__LINE__,#x);std::abort();}}while(0)
int main(){
  const auto* platform=plp_get_api(1,0);
  plp_adapter_v1 adapter{};adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=nullptr;CHECK(platform->create(&adapter,&host)==PLF_OK);
  const auto* ee=ple_get_api(1,1);
  ple_create_options opts{};opts.struct_size=sizeof(opts);
  opts.platform_host=host;opts.event_capacity=8;opts.memory_budget_bytes=65536;
  ple_engine* engine=nullptr;CHECK(ee->create(&opts,&engine)==PLF_OK);
  const auto* api=plt_get_api(1,0);
  plt_config cfg{};cfg.struct_size=sizeof(cfg);cfg.experience=engine;
  plt_bridge* bridge=nullptr;CHECK(api->create(&cfg,&bridge)==PLF_OK);
  std::atomic<plf_status> status{PLF_OK};
  std::thread foreign([&]{
    plt_snapshot snap{};snap.struct_size=sizeof(snap);
    status.store(api->snapshot(bridge,&snap));
  });
  foreign.join();CHECK(status.load()==PLF_INVALID_STATE);
  plt_snapshot snap{};snap.struct_size=sizeof(snap);
  CHECK(api->snapshot(bridge,&snap)==PLF_OK);
  CHECK(api->destroy_checked(&bridge)==PLF_OK);
  CHECK(ee->destroy_checked(&engine)==PLF_OK);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK);
  std::puts("Technology Bridge owner thread admission PASS");
}
