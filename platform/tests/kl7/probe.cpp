#include <jni.h>
#include <sstream>
#include "platform/adapters/android/postlain_android_adapter.h"
extern "C" JNIEXPORT jstring JNICALL Java_com_postlain_kl7probe_MainActivity_probe(JNIEnv* env,jclass) {
 std::ostringstream o;
 auto api=plp_get_api(1,0);
 plp_android_state state{};
 plp_adapter_v1 adapter{}; adapter.struct_size=sizeof(adapter);
 plp_host* host=nullptr;
 if(!api || plp_android_state_initialize(&state)!=PLF_OK || plp_android_adapter_make(&state,&adapter)!=PLF_OK || api->create(&adapter,&host)!=PLF_OK) return env->NewStringUTF("FAIL: runtime initialization");
 plp_device_info d{}; d.struct_size=sizeof(d);
 auto ds=api->device_info(host,&d);
 o<<"Platform ABI "<<api->major<<"."<<api->minor<<"\nDevice probe: "<<ds<<"\nAndroid API: "<<d.os_api_level<<"\nCPU count: "<<d.cpu_logical_count<<"\nRAM bytes: "<<d.physical_memory_bytes<<"\nGPU capability: unknown\n";
 plp_runtime_snapshot snap{}; snap.struct_size=sizeof(snap);
 auto ss=api->snapshot(host,&snap);
 o<<"Initial snapshot: "<<ss<<"\nIdle workers: "<<snap.controller.live_foundation_workers<<"\n";
 plp_resource_signal s{}; s.struct_size=sizeof(s); s.foreground=1; s.max_workers=2; s.max_pending=8; s.feedback_alpha=250; s.enable_below=200; s.disable_above=900; s.policy.struct_size=sizeof(s.policy); s.policy.safety_allowed=1; s.policy.default_enabled=1;
 plc_controller_adaptation a{}; a.struct_size=sizeof(a);
 unsigned passed=0;
 for(unsigned i=1;i<=50000;++i){s.generation=i;s.now_tick=i;s.cpu_pressure=i%10?100:900;if(api->reconcile(host,&s,&a)!=PLF_OK)break;++passed;}
 o<<"Synthetic reconcile: "<<passed<<"/50000\n";
 auto end=api->destroy_checked(&host,1000);
 o<<"Shutdown: "<<end<<"\n"<<((ds==PLF_OK&&ss==PLF_OK&&passed==50000&&end==PLF_OK)?"PASS":"FAIL");
 return env->NewStringUTF(o.str().c_str());
}
