#include "product/application/application_context.hpp"
#include "product/application/host_services.hpp"
#include "product/application/native_application_host.hpp"
#include "product/application/experience_session.hpp"
#include "platform/adapters/android/postlain_android_adapter.h"
#include <cstdio>

using namespace postlain::product;
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr, "FAIL %s line %d\n", #x, __LINE__); return 1; } } while (false)

int main() {
    plp_android_state android_state{};
    CHECK(plp_android_state_initialize(&android_state) == PLF_OK);
    plp_adapter_v1 adapter{};
    adapter.struct_size = sizeof(adapter);
    CHECK(plp_android_adapter_make(&android_state, &adapter) == PLF_OK);

    ApplicationContext context;
    CHECK(!context.prepared());
    pfa_snapshot snap{};
    CHECK(context.snapshot(snap) == PLF_INVALID_STATE);
    CHECK(context.bootstrap(adapter) == PLF_OK);
    CHECK(context.prepared());
    plp_device_info device{};
    CHECK(context.device_info(device) == PLF_OK);
    CHECK(device.struct_size == sizeof(device));
    CHECK(context.enter_foreground() == PLF_OK);
    CHECK(context.enter_standby() == PLF_OK);
    CHECK(context.suspend() == PLF_OK);
    CHECK(context.resume() == PLF_OK);
    CHECK(context.shutdown(50) == PLF_OK);

    plp_adapter_v1 invalid{};
    CHECK(context.bootstrap(invalid) == PLF_INVALID_ARGUMENT);
    CHECK(context.shutdown(50) == PLF_OK);

    NativeApplicationHost host;
    CHECK(!host.ready());
    CHECK(host.bootstrap(adapter) == PLF_OK);
    CHECK(host.ready());
    CHECK(host.services().initialize_essential_modules() == PLF_OK);

    // Native session is a real Application Framework 1.2 client.
    ExperienceSession session;
    pfa_experience_config config{};
    config.struct_size = sizeof(config);
    config.event_capacity = 16;
    config.width = 320;
    config.height = 180;
    config.max_nodes = 8;
    config.max_motions = 4;
    config.max_voices = 1;
    config.sample_rate = 48000;
    config.frame_budget_ns = 16666667;
    config.memory_budget_bytes = 2 * 1024 * 1024;
    CHECK(session.create(host.context().borrowed_application(), config) == PLF_OK);
    CHECK(session.valid());
    CHECK(host.shutdown(50) == PLF_INVALID_STATE); // parent cannot outlive child
    ple_surface surface{};
    surface.struct_size = sizeof(surface);
    surface.native_surface = &android_state; // opaque borrowed test token, no GPU access
    surface.width = 320;
    surface.height = 180;
    surface.generation = 1;
    CHECK(session.attach(surface) == PLF_OK);
    CHECK(session.attached());
    pfa_experience_snapshot experience_snapshot{};
    CHECK(session.snapshot(experience_snapshot) == PLF_OK);
    CHECK(experience_snapshot.kernel.has_surface == 1);
    CHECK(session.detach() == PLF_OK);
    CHECK(!session.attached());
    CHECK(session.attach(surface) != PLF_OK); // stale generation is rejected
    surface.generation = 2;
    CHECK(session.attach(surface) == PLF_OK);
    CHECK(session.generation() == 2);
    CHECK(session.detach() == PLF_OK);
    CHECK(session.destroy() == PLF_OK);
    CHECK(!session.valid());
    CHECK(host.shutdown(50) == PLF_OK);
    CHECK(!host.ready());

    CHECK(host.bootstrap(adapter) == PLF_OK);
    CHECK(host.enter_foreground() == PLF_OK);
    CHECK(host.enter_background() == PLF_OK);
    CHECK(host.suspend() == PLF_OK);
    CHECK(host.resume() == PLF_OK);
    CHECK(host.shutdown(50) == PLF_OK);
    std::puts("POSTLAIN Product native host and surface lifecycle PASS");
    return 0;
}
