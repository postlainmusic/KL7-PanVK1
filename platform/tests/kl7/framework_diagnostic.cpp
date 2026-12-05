#include <jni.h>
#include <android/api-level.h>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <sstream>
#include <string>
#include <exception>
#include "framework/information/abi/postlain_information.h"
#include "framework/resource/abi/postlain_resource.h"
#include "framework/navigation/abi/postlain_navigation.h"
#include "framework/localization/abi/postlain_localization.h"
#include "framework/ecosystem/abi/postlain_ecosystem.h"
#include "framework/ecosystem/abi/postlain_ecosystem_trust.h"
#include "framework/ecosystem/abi/postlain_ecosystem_governance.h"
#include "framework/ecosystem/abi/postlain_ecosystem_identity.h"
#include "framework/developer/abi/postlain_developer.h"

#ifndef POSTLAIN_GIT_SHA
#define POSTLAIN_GIT_SHA "unavailable"
#endif
std::string postlain_framework_extended_json();

namespace {
using Clock = std::chrono::steady_clock;
uint64_t now_ns() {
 return static_cast<uint64_t>(std::chrono::duration_cast<std::chrono::nanoseconds>(
     Clock::now().time_since_epoch()).count());
}
std::string escape(const std::string& s) {
 std::string result="\"";
 static constexpr char hex[]="0123456789abcdef";
 for (const unsigned char c:s) {
  if (c=='\"')result+="\\\"";
  else if (c=='\\')result+="\\\\";
  else if (c=='\n')result+="\\n";
  else if (c<32){result+="\\u00";result+=hex[c>>4];result+=hex[c&15];}
  else result+=static_cast<char>(c);
 }
 return result+"\"";
}
struct CaseResult {
 std::string name,status,reason;
 uint64_t wall=0;
};
void add(std::ostringstream& o,const CaseResult& v,bool first){
 if(!first)o<<",";
 o<<"{\"name\":"<<escape(v.name)<<",\"status\":"<<escape(v.status)
  <<",\"reason\":"<<escape(v.reason)<<",\"wall_ns\":"<<v.wall<<"}";
}
template<class F> CaseResult check(const char* name,F&& f) {
 CaseResult r{name,"FAIL","",0};
 const auto begin=now_ns();
 try { r.reason=f();r.status=r.reason.empty()?"PASS":"FAIL"; }
 catch(const std::exception& e){r.reason=std::string("Exception: ")+e.what();}
 catch(...){r.reason="Unknown exception";}
 r.wall=now_ns()-begin;
 return r;
}
std::string run() {
 std::ostringstream out;
 out<<"{\"schema\":\"postlain.framework.kl7.v1\",\"source_sha\":"
    <<escape(POSTLAIN_GIT_SHA)<<",\"android_api\":"<<android_get_device_api_level()
    <<",\"execution\":\"real Android arm64 native C ABI calls; local, foreground, no network\""
    <<",\"group1_source_items\":111,\"group2_source_items\":75,"
    <<"\"source_items_accepted_by_this_test\":0,\"cases\":[";
 bool first=true;unsigned pass=0,fail=0,blocked=0;
 auto record=[&](const CaseResult& c){
  add(out,c,first);first=false;
  if(c.status=="PASS")++pass;else if(c.status=="FAIL")++fail;else ++blocked;
 };
 record(check("Information: revision and stale write",[]()->std::string{
  auto* api=pfi_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfi_api_v1))return "ABI missing";
  pfi_store* store=nullptr;
  if(api->create(4,&store)!=PLF_OK||!store)return "create failed";
  pfi_patch patch{};patch.struct_size=sizeof(patch);patch.key={"kl7.test",8};
  patch.expected_revision=0;patch.value.struct_size=sizeof(patch.value);
  patch.value.kind=PFI_I64;patch.value.data.i64=42;
  const auto wrote=api->apply(store,&patch,1,nullptr);
  pfi_entry entry{};entry.struct_size=sizeof(entry);
  const auto got=api->get(store,patch.key,&entry);
  patch.value.data.i64=99;
  const auto stale=api->apply(store,&patch,1,nullptr);
  const auto released=api->destroy_checked(&store);
  return wrote==PLF_OK&&got==PLF_OK&&entry.value.data.i64==42&&stale!=PLF_OK&&
    released==PLF_OK&&!store?"":"revision/stale-write/release failed";
 }));
 record(check("Resource: pinned cache lease",[]()->std::string{
  auto* api=pfr_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfr_api_v1))return "ABI missing";
  pfr_cache* cache=nullptr;
  if(api->create(2,16,&cache)!=PLF_OK||!cache)return "create failed";
  const uint8_t bytes[]={1,2,3,4};
  const auto put=api->put(cache,1,bytes,sizeof(bytes),1);
  pfr_resource_view view{};view.struct_size=sizeof(view);
  const auto acquired=api->acquire(cache,1,&view);
  const bool valid=acquired==PLF_OK&&view.data&&view.size_bytes==sizeof(bytes)&&view.data[0]==1;
  const auto pinned=api->remove(cache,1);
  const auto released=api->release(cache,view.lease);
  const auto erased=api->remove(cache,1);
  const auto destroyed=api->destroy_checked(&cache);
  return put==PLF_OK&&valid&&pinned!=PLF_OK&&released==PLF_OK&&
    erased==PLF_OK&&destroyed==PLF_OK&&!cache?"":"lease ownership failed";
 }));
 record(check("Navigation: history and back",[]()->std::string{
  auto* api=pfn_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfn_api_v1))return "ABI missing";
  pfn_navigation* nav=nullptr;
  if(api->create(4,4,&nav)!=PLF_OK||!nav)return "create failed";
  pfn_route a{};a.struct_size=sizeof(a);a.id=1;a.link={"home",4};
  pfn_route b{};b.struct_size=sizeof(b);b.id=2;b.parent=1;b.link={"settings",8};
  auto d1=api->define(nav,&a),d2=api->define(nav,&b);
  auto root=api->enter_root(nav,1),pushed=api->push(nav,2);
  pfn_snapshot snapshot{};snapshot.struct_size=sizeof(snapshot);
  auto observed=api->snapshot(nav,&snapshot);
  const bool second=observed==PLF_OK&&snapshot.current_route==2;
  auto back=api->back(nav);
  snapshot.struct_size=sizeof(snapshot);
  auto end=api->snapshot(nav,&snapshot);
  const bool first=end==PLF_OK&&snapshot.current_route==1;
  const auto released=api->destroy_checked(&nav);
  return d1==PLF_OK&&d2==PLF_OK&&root==PLF_OK&&pushed==PLF_OK&&second&&
   back==PLF_OK&&first&&released==PLF_OK&&!nav?"":"route history/release failed";
 }));
 record(check("Localization: Vietnamese, English fallback",[]()->std::string{
  auto* api=pfl_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfl_api_v1))return "ABI missing";
  pfl_localizer* loc=nullptr;
  if(api->create(&loc)!=PLF_OK||!loc)return "create failed";
  const auto vi=api->register_language(loc,{"vi",2},0);
  pfl_message msg{};msg.struct_size=sizeof(msg);msg.language={"en",2};
  msg.key={"hello",5};msg.value={"Hello",5};
  const auto added=api->add(loc,&msg);
  const auto selected=api->set_current(loc,{"vi",2});
  char dest[16]{};size_t required=0;
  const auto fetched=api->lookup(loc,{"hello",5},dest,sizeof(dest),&required);
  const auto released=api->destroy_checked(&loc);
  return vi==PLF_OK&&added==PLF_OK&&selected==PLF_OK&&fetched==PLF_OK&&
   std::strcmp(dest,"Hello")==0&&released==PLF_OK&&!loc?"":"locale fallback failed";
 }));
 record(check("Developer: explicitly unmeasured metrics",[]()->std::string{
  auto* api=pfdv_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfdv_api_v1))return "ABI missing";
  pfdv_metrics* metrics=nullptr;
  if(api->metrics_create(&metrics)!=PLF_OK||!metrics)return "create failed";
  pfdv_stats stat{};stat.struct_size=sizeof(stat);
  const auto snapshot=api->metrics_snapshot(metrics,&stat);
  const auto released=api->metrics_destroy(&metrics);
  return snapshot==PLF_OK&&stat.samples==0&&released==PLF_OK&&!metrics?"":"metrics ownership failed";
 }));
 record(check("Ecosystem: local consent gate",[]()->std::string{
  auto* api=pfe_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfe_api_v1))return "ABI missing";
  pfe_config cfg{};cfg.struct_size=sizeof(cfg);cfg.owner_id={"kl7-local",9};
  cfg.max_records=8;cfg.max_jobs=4;cfg.max_audit=8;cfg.max_payload_bytes=4096;
  pfe_ecosystem* ecosystem=nullptr;
  if(api->create(&cfg,&ecosystem)!=PLF_OK||!ecosystem)return "create failed";
  pfe_snapshot snap{};snap.struct_size=sizeof(snap);
  const auto sampled=api->snapshot(ecosystem,&snap);
  const auto released=api->destroy_checked(&ecosystem);
  return sampled==PLF_OK&&snap.consent==0&&released==PLF_OK&&!ecosystem?"":"consent default failed";
 }));
 record(check("Trust: deny missing identity provider",[]()->std::string{
  auto* api=pfet_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfet_api_v1))return "ABI missing";
  pfet_trust* trust=nullptr;
  return api->create(nullptr,&trust)!=PLF_OK&&!trust?"":"missing provider not denied";
 }));
 record(check("Identity: deny unverified enrollment",[]()->std::string{
  auto* api=pfei_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfei_api_v1))return "ABI missing";
  pfei_identity* id=nullptr;
  if(api->create(&id)!=PLF_OK||!id)return "create failed";
  pfei_enrollment e{};e.struct_size=sizeof(e);e.username={"native_user",11};
  e.subject={"provider_subject",16};e.immutable=1;e.server_revision=1;
  const auto denied=api->enroll(id,&e);
  const auto released=api->destroy_checked(&id);
  return denied!=PLF_OK&&released==PLF_OK&&!id?"":"unverified enrollment accepted";
 }));
 record(check("Governance: deny production payment",[]()->std::string{
  auto* api=pfeg_get_api(1,0);
  if(!api||api->struct_size<sizeof(pfeg_api_v1))return "ABI missing";
  pfeg_governance* gate=nullptr;
  if(api->create(&gate)!=PLF_OK||!gate)return "create failed";
  pfeg_payment p{};p.struct_size=sizeof(p);p.environment=PFEG_PRODUCTION;
  p.kind=PFEG_CHARGE;p.id=1;p.subject_id=7;p.product_id=11;
  p.currency_code=840;p.minor_units=500;p.provider_approved=1;
  const auto denied=api->ledger_apply(gate,&p);
  const auto released=api->destroy_checked(&gate);
  return denied!=PLF_OK&&released==PLF_OK&&!gate?"":"production payment accepted";
 }));
 const char* unavailable[]={"Google native OAuth/provider E2E","Server-signed entitlement with real keys",
    "Phone SMS provider delivery","Cloudflare live backend and D1 migration","Paid provider/release qualification"};
 for(const auto* s:unavailable)record({s,"BLOCKED","Requires actual authorized external provider; never a mocked PASS",0});
 out<<"],\"extended\":"<<postlain_framework_extended_json()<<",\"summary\":{\"passed\":"<<pass<<",\"failed\":"<<fail
    <<",\"blocked\":"<<blocked
    <<",\"coverage_note\":\"Sampled real native behavior only; not 186 individually qualified acceptance criteria\"}}";
 return out.str();
}
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7probe_FrameworkDiagnosticActivity_runNative(
 JNIEnv* env,jobject) {
 try { const std::string s=run();return env->NewStringUTF(s.c_str()); }
 catch(const std::exception& e){return env->NewStringUTF((std::string("{\"error\":")+escape(e.what())+"}").c_str());}
 catch(...){return env->NewStringUTF("{\"error\":\"Unknown native exception\"}");}
}
