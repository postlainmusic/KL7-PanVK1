#include "foundation/abi/postlain_foundation.h"
#include "sdk/cpp/postlain_foundation.hpp"
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <utility>
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s:%d %s\n", __FILE__, __LINE__, #x); std::abort(); } } while(0)
int main() {
    const plf_api_v1* api=plf_get_api(1,6);
    CHECK(api && api->minor==6 && api->struct_size==sizeof(plf_api_v1));
    CHECK(plf_get_api(1,5)->arena_create==nullptr);
    plf_arena* arena=reinterpret_cast<plf_arena*>(uintptr_t{1});
    CHECK(api->arena_create(0,&arena)==PLF_INVALID_ARGUMENT && arena==nullptr);
    CHECK(api->arena_create(std::numeric_limits<size_t>::max(),&arena)==PLF_INVALID_ARGUMENT);
    CHECK(api->arena_create(16384,&arena)==PLF_OK && arena);
    void* p=nullptr;
    CHECK(api->arena_allocate(arena,128,0,&p)==PLF_INVALID_ARGUMENT && !p);
    CHECK(api->arena_allocate(arena,128,3,&p)==PLF_INVALID_ARGUMENT);
    CHECK(api->arena_allocate(arena,128,8192,&p)==PLF_INVALID_ARGUMENT);
    CHECK(api->arena_allocate(arena,128,4096,&p)==PLF_OK && p);
    CHECK(reinterpret_cast<uintptr_t>(p)%4096==0);
    auto* initial=p;
    std::memset(p,0xA5,128);
    for(size_t alignment=1; alignment<=4096; alignment*=2) {
        CHECK(api->arena_allocate(arena,16,alignment,&p)==PLF_OK && p);
        CHECK(reinterpret_cast<uintptr_t>(p)%alignment==0);
    }
    plf_arena_stats stats{sizeof(stats),0,0,0};
    CHECK(api->arena_stats(arena,&stats)==PLF_OK &&
          stats.capacity_bytes==16384 && stats.used_bytes>128);
    CHECK(api->arena_allocate(arena,16385,8,&p)==PLF_OUT_OF_MEMORY && !p);
    CHECK(api->arena_stats(arena,&stats)==PLF_OK &&
          stats.used_bytes<=stats.capacity_bytes);
    CHECK(api->arena_reset(arena)==PLF_OK);
    CHECK(api->arena_stats(arena,&stats)==PLF_OK && stats.used_bytes==0);
    CHECK(api->arena_allocate(arena,128,4096,&p)==PLF_OK && p==initial);
    api->arena_destroy(arena);

    postlain::foundation::Arena wrapped(2048);
    void* ptr=nullptr;
    CHECK(wrapped.allocate(64,32,ptr)==PLF_OK && ptr);
    postlain::foundation::Arena moved(std::move(wrapped));
    CHECK(wrapped.reset()==PLF_INVALID_STATE);
    CHECK(moved.statistics(stats)==PLF_OK && stats.capacity_bytes==2048);
    CHECK(moved.reset()==PLF_OK);
    CHECK(moved.statistics(stats)==PLF_OK && stats.used_bytes==0);
    return 0;
}
