#include "experience/abi/postlain_experience.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <new>
#include <thread>
static std::atomic<uint64_t> heap_calls{0};
void* operator new(std::size_t n) { void* p=std::malloc(n?n:1); if(!p) throw std::bad_alloc(); heap_calls.fetch_add(1); return p; }
void* operator new[](std::size_t n) { void* p=std::malloc(n?n:1); if(!p) throw std::bad_alloc(); heap_calls.fetch_add(1); return p; }
void* operator new(std::size_t n,const std::nothrow_t&) noexcept { void* p=std::malloc(n?n:1); if(p) heap_calls.fetch_add(1); return p; }
void* operator new[](std::size_t n,const std::nothrow_t&) noexcept { void* p=std::malloc(n?n:1); if(p) heap_calls.fetch_add(1); return p; }
void operator delete(void* p) noexcept { std::free(p); }
void operator delete[](void* p) noexcept { std::free(p); }
void operator delete(void* p,std::size_t) noexcept { std::free(p); }
void operator delete[](void* p,std::size_t) noexcept { std::free(p); }
void operator delete(void* p,const std::nothrow_t&) noexcept { std::free(p); }
void operator delete[](void* p,const std::nothrow_t&) noexcept { std::free(p); }
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"KERNEL SOAK FAIL %s:%d %s\n",__FILE__,__LINE__,#x); std::abort(); } } while(0)
int main() {
  const auto* platform=plp_get_api(1,0);
  plp_adapter_v1 adapter{}; adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=nullptr; CHECK(platform->create(&adapter,&host)==PLF_OK);
  const auto* api=ple_get_api(1,1);
  ple_create_options opt{}; opt.struct_size=sizeof(opt);
  opt.event_capacity=8; opt.memory_budget_bytes=16384;
  opt.platform_host=host;
  ple_engine* e=nullptr; CHECK(api->create(&opt,&e)==PLF_OK);
  CHECK(api->prepare(e)==PLF_OK);
  ple_surface surface{}; surface.struct_size=sizeof(surface);
  surface.native_surface=reinterpret_cast<void*>(uintptr_t{1});
  surface.width=320; surface.height=240; surface.generation=1;
  CHECK(api->attach_surface(e,&surface)==PLF_OK);
  CHECK(api->activate(e)==PLF_OK);
  ple_route_rule route{}; route.struct_size=sizeof(route); route.kind_mask=4;
  uint64_t route_id=0; CHECK(api->route_add(e,&route,&route_id)==PLF_OK);
  ple_state_entry state{}; state.struct_size=sizeof(state);
  CHECK(api->state_put(e,1,0,0,&state)==PLF_OK);
  std::atomic<plf_status> offthread{PLF_OK};
  std::thread other([&] {
    ple_timeline_snapshot timeline{}; timeline.struct_size=sizeof(timeline);
    offthread.store(api->timeline_step(e,1,&timeline));
  });
  other.join(); CHECK(offthread.load()==PLF_INVALID_STATE);
  ple_snapshot initial{}; initial.struct_size=sizeof(initial);
  CHECK(api->snapshot(e,&initial)==PLF_OK);
  const uint64_t before=heap_calls.load();
  for(uint64_t i=1;i<=100000;++i) {
    const uint64_t ns=i*1000;
    ple_timeline_snapshot timeline{}; timeline.struct_size=sizeof(timeline);
    CHECK(api->timeline_step(e,ns,&timeline)==PLF_OK);
    ple_frame_token token{}; token.struct_size=sizeof(token);
    CHECK(api->begin_frame(e,ns,&token)==PLF_OK);
    CHECK(api->end_frame(e,&token,ns+100)==PLF_OK);
    ple_event event{}; event.struct_size=sizeof(event);
    event.kind=PLE_EVENT_GAMEPAD; event.surface_generation=1;
    event.timestamp_ns=i; event.code=3;
    CHECK(api->push_event(e,&event)==PLF_OK);
    ple_routed_event routed{}; routed.struct_size=sizeof(routed);
    CHECK(api->pop_routed_event(e,&routed)==PLF_OK && routed.route_id==route_id);
    CHECK(api->state_put(e,1,(int64_t)i,state.revision,&state)==PLF_OK);
    if((i%20000)==0) {
      ple_kernel_snapshot snapshot{}; snapshot.struct_size=sizeof(snapshot);
      CHECK(api->kernel_snapshot(e,&snapshot)==PLF_OK);
      CHECK(snapshot.state_count==1 && snapshot.route_count==1);
    }
  }
  CHECK(heap_calls.load()==before);
  ple_snapshot after{}; after.struct_size=sizeof(after);
  CHECK(api->snapshot(e,&after)==PLF_OK);
  CHECK(after.owned_bytes==initial.owned_bytes &&
        after.owned_bytes<=after.memory_budget_bytes);
  CHECK(after.frames_completed==100000 && after.events_accepted==100000);
  CHECK(api->stop(e)==PLF_OK && api->destroy_checked(&e)==PLF_OK);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK);
  std::puts("Experience Kernel 100000 frame/timeline/state/route cycles, zero hot-path heap PASS");
}
