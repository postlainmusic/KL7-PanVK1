#include "experience/abi/postlain_experience.h"
#include "platform/adapters/host/postlain_host_adapter.h"
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <new>
#include <thread>
static std::atomic<uint64_t> alloc_calls{0};
void* operator new(std::size_t n) {
  void* p=std::malloc(n?n:1);
  if (!p) throw std::bad_alloc();
  alloc_calls.fetch_add(1,std::memory_order_relaxed); return p;
}
void* operator new[](std::size_t n) {
  void* p=std::malloc(n?n:1);
  if (!p) throw std::bad_alloc();
  alloc_calls.fetch_add(1,std::memory_order_relaxed); return p;
}
void* operator new(std::size_t n, const std::nothrow_t&) noexcept {
  void* p=std::malloc(n?n:1);
  if (p) alloc_calls.fetch_add(1,std::memory_order_relaxed);
  return p;
}
void* operator new[](std::size_t n, const std::nothrow_t&) noexcept {
  void* p=std::malloc(n?n:1);
  if (p) alloc_calls.fetch_add(1,std::memory_order_relaxed);
  return p;
}
void operator delete(void* p, const std::nothrow_t&) noexcept { std::free(p); }
void operator delete[](void* p, const std::nothrow_t&) noexcept { std::free(p); }
void operator delete(void* p) noexcept { std::free(p); }
void operator delete[](void* p) noexcept { std::free(p); }
void operator delete(void* p,std::size_t) noexcept { std::free(p); }
void operator delete[](void* p,std::size_t) noexcept { std::free(p); }
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"FAIL %s:%d %s\n",__FILE__,__LINE__,#x);std::abort(); } } while(0)
int main() {
  const auto* platform=plp_get_api(1,0);
  plp_adapter_v1 adapter{}; adapter.struct_size=sizeof(adapter);
  CHECK(plp_host_adapter_make(&adapter)==PLF_OK);
  plp_host* host=nullptr;
  CHECK(platform->create(&adapter,&host)==PLF_OK);
  const auto* api=ple_get_api(1,0);
  ple_create_options options{};
  options.struct_size=sizeof(options); options.event_capacity=8;
  options.memory_budget_bytes=32768; options.frame_budget_ns=16666667;
  options.platform_host=host;
  ple_engine* e=nullptr;
  CHECK(api->create(&options,&e)==PLF_OK);
  CHECK(api->prepare(e)==PLF_OK);
  ple_surface s{}; s.struct_size=sizeof(s); s.width=800; s.height=600;
  s.generation=1; s.native_surface=reinterpret_cast<void*>(uintptr_t{1});
  CHECK(api->attach_surface(e,&s)==PLF_OK && api->activate(e)==PLF_OK);
  std::atomic<plf_status> offthread{PLF_OK};
  std::thread other([&]{offthread.store(api->suspend(e));});
  other.join(); CHECK(offthread.load()==PLF_INVALID_STATE);
  ple_snapshot before{}; before.struct_size=sizeof(before);
  CHECK(api->snapshot(e,&before)==PLF_OK);
  const uint64_t alloc_before=alloc_calls.load(std::memory_order_relaxed);
  const auto start=std::chrono::steady_clock::now();
  for (uint64_t i=1;i<=100000;++i) {
    ple_frame_token token{}; token.struct_size=sizeof(token);
    const uint64_t now=i*20000;
    CHECK(api->begin_frame(e,now,&token)==PLF_OK);
    CHECK(api->end_frame(e,&token,now+14000)==PLF_OK);
    ple_event ev{}; ev.struct_size=sizeof(ev);
    ev.kind=PLE_EVENT_GAMEPAD; ev.surface_generation=1;
    ev.timestamp_ns=i; ev.code=1;
    CHECK(api->push_event(e,&ev)==PLF_OK);
    ple_event consumed{}; consumed.struct_size=sizeof(consumed);
    CHECK(api->pop_event(e,&consumed)==PLF_OK && consumed.timestamp_ns==i);
  }
  const auto elapsed=std::chrono::steady_clock::now()-start;
  CHECK(alloc_calls.load(std::memory_order_relaxed)==alloc_before);
  ple_snapshot after{}; after.struct_size=sizeof(after);
  CHECK(api->snapshot(e,&after)==PLF_OK);
  CHECK(after.frames_completed==100000 && after.frames_started==100000);
  CHECK(after.frames_aborted==0 && after.frame_deadline_misses==0);
  CHECK(after.events_accepted==100000 && after.queued_events==0);
  CHECK(after.owned_bytes==before.owned_bytes && after.owned_bytes<=after.memory_budget_bytes);
  CHECK(api->stop(e)==PLF_OK && api->destroy_checked(&e)==PLF_OK);
  CHECK(platform->destroy_checked(&host,1000)==PLF_OK);
  const double ns=static_cast<double>(std::chrono::duration_cast<std::chrono::nanoseconds>(elapsed).count())/100000.0;
  std::printf("EE: 100000 owner-thread frame/input cycles, 0 hot-path C++ heap allocations, %.1f ns/iteration host-only\n",ns);
}
