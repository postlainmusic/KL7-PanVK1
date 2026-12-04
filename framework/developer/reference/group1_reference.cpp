#include "framework/application/abi/postlain_application.h"
#include "framework/information/abi/postlain_information.h"
#include "framework/resource/abi/postlain_resource.h"
#include "framework/navigation/abi/postlain_navigation.h"
#include "framework/developer/abi/postlain_developer.h"
#include "framework/developer/sdk/postlain_framework.hpp"
#include <cstdint>
/* Reference CONSUMER, not a qualification test or product Launcher.
 * Demonstrates several native group-one contracts without device privilege,
 * external resources, background threads or fake timings.
 * Called only by an explicit host, never by a CI source phase.
 */
extern "C" plf_status postlain_group1_reference_consumer(void) {
    const auto* data=pfi_get_api(1,1);
    const auto* nav=pfn_get_api(1,1);
    const auto* resource=pfr_get_api(1,1);
    const auto* tools=pfdv_get_api(1,0);
    if(!data||!nav||!resource||!tools)return PLF_INCOMPATIBLE_SERVICE;
    pfi_store* store=nullptr;
    auto status=data->create(16,&store);
    if(status!=PLF_OK)return status;
    pfi_patch patch{};
    patch.struct_size=sizeof(patch);
    patch.key={"ui.current",10};
    patch.expected_revision=UINT64_MAX;
    patch.value.struct_size=sizeof(patch.value);
    patch.value.kind=PFI_I64;
    patch.value.data.i64=1;
    status=data->apply(store,&patch,1,nullptr);
    pfi_entry entry{};entry.struct_size=sizeof(entry);
    if(status==PLF_OK)status=data->get(store,patch.key,&entry);
    const auto released=data->destroy_checked(&store);
    if(status!=PLF_OK)return status;
    if(released!=PLF_OK)return released;
    pfn_navigation* route=nullptr;
    status=nav->create(4,8,&route);
    if(status!=PLF_OK)return status;
    pfn_route root{};root.struct_size=sizeof(root);
    root.id=1;root.link={"home",4};
    status=nav->define(route,&root);
    if(status==PLF_OK)status=nav->enter_root(route,1);
    const auto nav_released=nav->destroy_checked(&route);
    if(status!=PLF_OK)return status;
    if(nav_released!=PLF_OK)return nav_released;
    pfr_cache* cache=nullptr;
    status=resource->create(4,1024,&cache);
    if(status!=PLF_OK)return status;
    const uint8_t tiny[]={1,2,3,4};
    status=resource->put(cache,42,tiny,sizeof(tiny),1);
    pfr_resource_view view{};view.struct_size=sizeof(view);
    if(status==PLF_OK)status=resource->acquire(cache,42,&view);
    if(status==PLF_OK)status=resource->release(cache,view.lease);
    const auto cache_released=resource->destroy_checked(&cache);
    if(status!=PLF_OK)return status;
    if(cache_released!=PLF_OK)return cache_released;
    postlain::framework::Metrics metrics;
    /* Example only: explicit same-timeline observations from calling host.
     * No hard-coded fake FPS/latency presented as real measurements. */
    pfdv_stats snapshot{};snapshot.struct_size=sizeof(snapshot);
    status=metrics.snapshot(snapshot);
    return status==PLF_OK&&entry.value.data.i64==1?PLF_OK:PLF_INTERNAL_ERROR;
}
