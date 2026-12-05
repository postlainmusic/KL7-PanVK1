#include "product/application/application_context.hpp"
#include <cstdio>

using postlain::product::ApplicationContext;
#define CHECK(x) do { if (!(x)) { std::fprintf(stderr,"FAIL: %s line %d\n",#x,__LINE__); return 1; } } while(false)

int main() {
    ApplicationContext context;
    CHECK(!context.prepared());
    pfa_snapshot snapshot{};
    CHECK(context.snapshot(snapshot) == PLF_INVALID_STATE);
    CHECK(context.shutdown(1) == PLF_OK);
    plp_adapter_v1 invalid{};
    CHECK(context.bootstrap(invalid) == PLF_INVALID_ARGUMENT);
    CHECK(!context.prepared());
    CHECK(context.shutdown(1) == PLF_OK);
    CHECK(context.bootstrap(invalid) == PLF_INVALID_ARGUMENT);
    CHECK(!context.prepared());
    std::puts("P01.01 bootstrap negative-path PASS");
    return 0;
}
