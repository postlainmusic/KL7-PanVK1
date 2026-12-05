#include "product/application/native_application_host.hpp"
#include "platform/adapters/android/postlain_android_adapter.h"
#include <cstdio>

using postlain::product::NativeApplicationHost;
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"FAIL %s line %d\n",#x,__LINE__); return 1; } } while(false)

int main() {
    plp_android_state state{};
    CHECK(plp_android_state_initialize(&state) == PLF_OK);
    plp_adapter_v1 adapter{};
    adapter.struct_size = sizeof(adapter);
    CHECK(plp_android_adapter_make(&state,&adapter) == PLF_OK);

    NativeApplicationHost host;
    CHECK(!host.ready());
    CHECK(host.bootstrap(adapter) == PLF_OK);
    CHECK(host.ready());
    CHECK(host.create_experience(pfa_experience_config{}) == PLF_INVALID_ARGUMENT);
    pfa_experience_config config{};
    config.struct_size = sizeof(config);
    config.event_capacity = 16; config.width = 320; config.height = 180;
    config.max_nodes = 8; config.max_motions = 4; config.max_voices = 1;
    config.sample_rate = 48000;
    config.frame_budget_ns = 16666667;
    config.memory_budget_bytes = 2*1024*1024;
    CHECK(host.create_experience(config) == PLF_OK);
    ple_surface surface{};
    surface.struct_size = sizeof(surface);
    surface.width = 320; surface.height = 180;
    surface.generation = 1;
    surface.native_surface = &state;
    CHECK(host.surface_created(surface) == PLF_OK);
    CHECK(host.experience().attached());
    CHECK(host.surface_destroyed() == PLF_OK);
    CHECK(host.surface_destroyed() == PLF_OK);
    CHECK(host.surface_created(surface) != PLF_OK);
    surface.generation = 2;
    CHECK(host.surface_created(surface) == PLF_OK);
    CHECK(host.enter_foreground() == PLF_OK);
    CHECK(host.enter_background() == PLF_OK);
    CHECK(host.suspend() == PLF_OK);
    CHECK(host.resume() == PLF_OK);
    CHECK(host.shutdown(50) == PLF_OK);
    CHECK(!host.experience().valid());
    CHECK(!host.ready());
    CHECK(host.bootstrap(adapter) == PLF_OK);
    CHECK(host.shutdown(50) == PLF_OK);
    std::puts("POSTLAIN native host surface ownership PASS");
    return 0;
}
