#include "product/application/application_context.hpp"
#include "product/application/host_services.hpp"\n#include "product/application/native_application_host.hpp"
#include "platform/adapters/android/postlain_android_adapter.h"
#include <cstdio>

using postlain::product::ApplicationContext;
using postlain::product::HostServices;
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"FAIL: %s line %d\n",#x,__LINE__); return 1; } } while(false)

int main() {
    ApplicationContext context;
    CHECK(!context.prepared());
    pfa_snapshot snapshot{};
    CHECK(context.snapshot(snapshot) == PLF_INVALID_STATE);
    CHECK(context.shutdown(1) == PLF_OK);

    plp_android_state android_state{};
    CHECK(plp_android_state_initialize(&android_state) == PLF_OK);
    plp_adapter_v1 adapter{}; adapter.struct_size = sizeof(adapter);
    CHECK(plp_android_adapter_make(&android_state, &adapter) == PLF_OK);
    CHECK(context.bootstrap(adapter) == PLF_OK);
    CHECK(context.prepared());
    plp_device_info device{};\n    CHECK(context.device_info(device) == PLF_OK);\n    CHECK(device.struct_size == sizeof(device));
    CHECK(context.enter_foreground() == PLF_OK);
    CHECK(context.enter_standby() == PLF_OK);
    CHECK(context.suspend() == PLF_OK);
    CHECK(context.resume() == PLF_OK);

    HostServices services;
    CHECK(services.create(context.borrowed_application()) == PLF_OK);
    CHECK(services.initialize_essential_modules() == PLF_OK);
    CHECK(services.checkpoint() == PLF_OK);
    CHECK(services.restore() == PLF_OK);
    CHECK(services.shutdown() == PLF_OK);
    CHECK(context.shutdown(10) == PLF_OK);
    CHECK(!context.prepared());

    plp_adapter_v1 invalid{};
    CHECK(context.bootstrap(invalid) == PLF_INVALID_ARGUMENT);
    CHECK(context.shutdown(1) == PLF_OK);
    postlain::product::NativeApplicationHost host;\n    CHECK(host.bootstrap(adapter) == PLF_OK);\n    CHECK(host.ready());\n    CHECK(host.enter_foreground() == PLF_OK);\n    CHECK(host.enter_background() == PLF_OK);\n    CHECK(host.suspend() == PLF_OK);\n    CHECK(host.resume() == PLF_OK);\n    CHECK(host.shutdown(10) == PLF_OK);\n    CHECK(!host.ready());\n\n    std::puts("POSTLAIN product host bootstrap/lifecycle PASS");
    return 0;
}
