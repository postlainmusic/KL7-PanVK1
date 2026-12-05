#include "framework/resource/abi/postlain_resource.h"
#include "framework/information/abi/postlain_information.h"
#include "framework/navigation/abi/postlain_navigation.h"
#include "framework/localization/abi/postlain_localization.h"
#include "framework/ecosystem/abi/postlain_ecosystem_governance.h"
#include <array>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <exception>

namespace {
struct Case { const char* id; bool (*run)(); };
bool resource_pinned() {
    const auto* api=pfr_get_api(1,2);
    if(!api) return false;
    pfr_cache* cache=nullptr;
    if(api->create(2,8,&cache)!=PLF_OK || !cache) return false;
    const uint8_t bytes[4]={1,2,3,4};
    bool ok=api->put(cache,1,bytes,4,1)==PLF_OK;
    pfr_resource_view view{};view.struct_size=sizeof(view);
    ok=ok && api->acquire(cache,1,&view)==PLF_OK && view.data && view.data[0]==1;
    ok=ok && api->remove(cache,1)==PLF_INVALID_STATE;
    ok=ok && api->destroy_checked(&cache)==PLF_INVALID_STATE;
    ok=ok && api->release(cache,view.lease)==PLF_OK;
    ok=ok && api->remove(cache,1)==PLF_OK;
    pfr_cache_stats stats{};stats.struct_size=sizeof(stats);
    ok=ok && api->stats(cache,&stats)==PLF_OK && stats.live_leases==0 && stats.owned_bytes==0;
    const bool cleaned=api->destroy_checked(&cache)==PLF_OK && !cache;
    return ok && cleaned;
}
bool resource_eviction() {
    const auto* api=pfr_get_api(1,2);
    if(!api)return false;
    pfr_cache* cache=nullptr;
    if(api->create(2,8,&cache)!=PLF_OK||!cache)return false;
    const uint8_t a[4]={1,2,3,4},b[4]={5,6,7,8},c[4]={9,10,11,12};
    bool ok=api->put(cache,1,a,4,1)==PLF_OK &&
            api->put(cache,2,b,4,1)==PLF_OK;
    pfr_resource_view pinned{};pinned.struct_size=sizeof(pinned);
    ok=ok && api->acquire(cache,1,&pinned)==PLF_OK;
    ok=ok && api->put(cache,3,c,4,1)==PLF_OK;
    pfr_resource_view missing{};missing.struct_size=sizeof(missing);
    ok=ok && api->acquire(cache,2,&missing)==PLF_NOT_FOUND;
    pfr_resource_view preserved{};preserved.struct_size=sizeof(preserved);
    ok=ok && api->acquire(cache,1,&preserved)==PLF_OK &&
            preserved.data && preserved.data[0]==1;
    pfr_cache_stats stats{};stats.struct_size=sizeof(stats);
    ok=ok && api->stats(cache,&stats)==PLF_OK &&
       stats.evictions>=1 && stats.owned_bytes<=8;
    if(preserved.lease)ok=api->release(cache,preserved.lease)==PLF_OK && ok;
    if(pinned.lease)ok=api->release(cache,pinned.lease)==PLF_OK && ok;
    return api->destroy_checked(&cache)==PLF_OK && !cache && ok;
}
bool state_conflict() {
    const auto* api=pfi_get_api(1,2);if(!api)return false;
    pfi_store* store=nullptr;
    if(api->create(4,&store)!=PLF_OK||!store)return false;
    pfi_patch patch{};patch.struct_size=sizeof(patch);
    patch.key={"alpha",5};patch.value.struct_size=sizeof(pfi_value);
    patch.value.kind=PFI_I64;patch.value.data.i64=7;
    bool ok=api->apply(store,&patch,1,nullptr)==PLF_OK;
    patch.value.data.i64=8;
    ok=ok && api->apply(store,&patch,1,nullptr)!=PLF_OK;
    pfi_entry entry{};entry.struct_size=sizeof(entry);
    ok=ok && api->get(store,patch.key,&entry)==PLF_OK &&
       entry.value.data.i64==7;
    return api->destroy_checked(&store)==PLF_OK && !store && ok;
}
bool navigation_history() {
    const auto* api=pfn_get_api(1,1);if(!api)return false;
    pfn_navigation* nav=nullptr;
    if(api->create(4,4,&nav)!=PLF_OK||!nav)return false;
    pfn_route root{};root.struct_size=sizeof(root);root.id=1;root.link={"home",4};
    pfn_route page{};page.struct_size=sizeof(page);page.id=2;
    page.parent=1;page.link={"settings",8};
    bool ok=api->define(nav,&root)==PLF_OK &&
      api->define(nav,&page)==PLF_OK &&
      api->enter_root(nav,1)==PLF_OK &&
      api->push(nav,2)==PLF_OK;
    pfn_snapshot snapshot{};snapshot.struct_size=sizeof(snapshot);
    ok=ok && api->snapshot(nav,&snapshot)==PLF_OK && snapshot.current_route==2;
    ok=ok && api->back(nav)==PLF_OK;
    snapshot.struct_size=sizeof(snapshot);
    ok=ok && api->snapshot(nav,&snapshot)==PLF_OK && snapshot.current_route==1;
    return api->destroy_checked(&nav)==PLF_OK && !nav && ok;
}
bool locale_fallback() {
    const auto* api=pfl_get_api(1,0);if(!api)return false;
    pfl_localizer* obj=nullptr;
    if(api->create(&obj)!=PLF_OK||!obj)return false;
    bool ok=api->register_language(obj,{"vi",2},0)==PLF_OK;
    pfl_message m{};m.struct_size=sizeof(m);
    m.language={"en",2};m.key={"hi",2};m.value={"Hello",5};
    ok=ok && api->add(obj,&m)==PLF_OK &&
        api->set_current(obj,{"vi",2})==PLF_OK;
    std::array<char,20> buffer{};size_t required=0;
    ok=ok && api->lookup(obj,{"hi",2},buffer.data(),buffer.size(),&required)==PLF_OK &&
      required==6 && std::strcmp(buffer.data(),"Hello")==0;
    return api->destroy_checked(&obj)==PLF_OK && !obj && ok;
}
bool commerce_fail_closed() {
    const auto* api=pfeg_get_api(1,0);if(!api)return false;
    pfeg_governance* obj=nullptr;
    if(api->create(&obj)!=PLF_OK||!obj)return false;
    pfeg_payment p{};p.struct_size=sizeof(p);p.id=1;p.subject_id=2;
    p.product_id=3;p.currency_code=840;p.minor_units=500;
    p.kind=PFEG_CHARGE;p.provider_approved=1;p.environment=PFEG_PRODUCTION;
    bool ok=api->ledger_apply(obj,&p)!=PLF_OK;
    pfeg_ledger_result out{};out.struct_size=sizeof(out);
    ok=ok && api->ledger_snapshot(obj,&out)==PLF_OK && out.entries==0;
    return api->destroy_checked(&obj)==PLF_OK && !obj && ok;
}
const Case cases[]={
  {"03.1",resource_pinned},
  {"03.6",resource_eviction},
  {"05.6",state_conflict},
  {"08.2",navigation_history},
  {"13.1",locale_fallback},
  {"32.5",commerce_fail_closed}
};
}
int main(int argc,char** argv){
    if(argc!=2||!argv[1])return 2;
    for(const auto& item:cases){
        if(std::strcmp(item.id,argv[1])!=0)continue;
        bool passed=false;
        try{passed=item.run();}catch(const std::exception&){passed=false;}
        std::printf("POSTLAIN_QUALIFICATION criterion=%s status=%s\n",item.id,
                    passed?"PASS":"FAIL");
        return passed?0:1;
    }
    std::fprintf(stderr,"Unknown criterion ID\n");
    return 3;
}
