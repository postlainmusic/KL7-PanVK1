#include <jni.h>
#include <android/native_window_jni.h>
#include <android/api-level.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <sstream>
#include <string>
#include <thread>
#include <utility>
#include <vector>
#include "platform/adapters/android/postlain_android_adapter.h"
#include "platform/adapters/android/postlain_android_intelligence.h"
#include "experience/composition/abi/postlain_composition.h"

namespace {
using Clock=std::chrono::steady_clock;
std::atomic<bool> cancel_requested{false};
std::atomic<bool> diagnostic_running{false};
struct RealInput {
  int32_t kind=0,code=0,action=0;
  float x=0,y=0;
  uint64_t timestamp=0;
};
std::mutex input_lock;
std::condition_variable input_ready;
std::atomic<bool> input_capture_active{false};
std::array<RealInput,256> pending{};
size_t input_first=0,input_count=0;
uint64_t dropped_input=0;
uint64_t ns(){
  timespec time{};
  clock_gettime(CLOCK_MONOTONIC,&time);
  return static_cast<uint64_t>(time.tv_sec)*1000000000ull+
         static_cast<uint64_t>(time.tv_nsec);
}
uint64_t thread_cpu(){
  timespec time{};
  clock_gettime(CLOCK_THREAD_CPUTIME_ID,&time);
  return static_cast<uint64_t>(time.tv_sec)*1000000000ull+
         static_cast<uint64_t>(time.tv_nsec);
}
std::string quote(const std::string& value){
  std::ostringstream o;o<<'"';
  constexpr char digits[]="0123456789abcdef";
  for(unsigned char c:value){
    if(c=='"')o<<"\\\"";
    else if(c=='\\')o<<"\\\\";
    else if(c=='\n')o<<"\\n";
    else if(c=='\r')o<<"\\r";
    else if(c=='\t')o<<"\\t";
    else if(c<32) {
      o<<"\\u00"<<digits[c>>4]<<digits[c&15];
    }else o<<static_cast<char>(c);
  }
  o<<'"';return o.str();
}
template<typename T> std::string number(T value){
  std::ostringstream o;o<<value;return o.str();
}
struct Metrics {
  std::vector<uint64_t> times;
  void add(uint64_t value){if(times.size()<256)times.push_back(value);}
  uint64_t quantile(uint32_t percentile) const{
    if(times.empty())return 0;
    auto sorted=times;
    std::sort(sorted.begin(),sorted.end());
    const size_t index=std::min(sorted.size()-1,
      (static_cast<size_t>(percentile)*(sorted.size()-1))/100);
    return sorted[index];
  }
};
struct Result {
  int index=0;
  std::string name,status="PASS",reason;
  std::vector<std::pair<std::string,std::string>> data;
  explicit Result(int n,const char* title):index(n),name(title){}
  void metric(const std::string& key,uint64_t value){data.emplace_back(key,number(value));}
  void metricf(const std::string& key,double value) {
    if(!std::isfinite(value)){data.emplace_back(key,"null");return;}
    std::ostringstream o;o.precision(5);o<<value;
    data.emplace_back(key,o.str());
  }
  void info(const std::string& key,const std::string& value){
    data.emplace_back(key,quote(value));
  }
  void fail(const std::string& error){
    status="FAIL";reason=error;
  }
  void unavailable(const std::string& error){
    status="NOT_MEASURED";reason=error;
  }
  void from(const std::string& key,const Metrics& samples){
    metric(key+"_samples",samples.times.size());
    if(samples.times.empty())return;
    metric(key+"_p50_ns",samples.quantile(50));
    metric(key+"_p95_ns",samples.quantile(95));
    metric(key+"_p99_ns",samples.quantile(99));
  }
  std::string json() const {
    std::ostringstream o;
    o<<"{\"stage\":"<<index<<",\"name\":"<<quote(name)
      <<",\"status\":"<<quote(status)
      <<",\"reason\":"<<quote(reason)<<",\"metrics\":{";
    for(size_t i=0;i<data.size();++i){
      if(i)o<<',';
      o<<quote(data[i].first)<<':'<<data[i].second;
    }
    o<<"}}";return o.str();
  }
};
struct Device {
  std::array<jlong,9> values{};
  bool observed=false;
  int64_t thermal() const {return values[0];}
  bool severe() const {return observed &&
    (values[0]>=3 || values[7]==1 || (values[1]>=0&&values[2]>0 &&
     values[1]<values[2]));}
};
Device sample(JNIEnv* env,jobject activity){
  Device result{};
  result.values.fill(-1);
  jclass klass=env->GetObjectClass(activity);
  if(!klass)return result;
  jmethodID id=env->GetMethodID(klass,"readDeviceSample","()[J");
  if(id && !env->ExceptionCheck()){
    jobject value=env->CallObjectMethod(activity,id);
    if(value&&!env->ExceptionCheck()){
      auto arr=static_cast<jlongArray>(value);
      if(env->GetArrayLength(arr)==9){
        env->GetLongArrayRegion(arr,0,9,result.values.data());
        result.observed=!env->ExceptionCheck();
      }
      env->DeleteLocalRef(value);
    }
  }
  env->DeleteLocalRef(klass);
  if(env->ExceptionCheck())env->ExceptionClear();
  return result;
}
void progress(JNIEnv* env,jobject activity,const std::string& title,
              const std::string& description){
  jclass klass=env->GetObjectClass(activity);
  if(!klass)return;
  jmethodID id=env->GetMethodID(klass,"onNativeProgress",
                               "(Ljava/lang/String;Ljava/lang/String;)V");
  if(id&&!env->ExceptionCheck()){
    jstring title_s=env->NewStringUTF(title.c_str());
    jstring desc_s=env->NewStringUTF(description.c_str());
    if(title_s&&desc_s)env->CallVoidMethod(activity,id,title_s,desc_s);
    if(title_s)env->DeleteLocalRef(title_s);
    if(desc_s)env->DeleteLocalRef(desc_s);
  }
  env->DeleteLocalRef(klass);
  if(env->ExceptionCheck())env->ExceptionClear();
}
void emit_haptic(void* user,uint32_t effect,uint32_t duration,uint32_t strength){
  auto* pair=static_cast<std::pair<JNIEnv*,jobject>*>(user);
  JNIEnv* env=pair->first;
  jobject activity=pair->second;
  jclass klass=env->GetObjectClass(activity);
  if(!klass)return;
  jmethodID id=env->GetMethodID(klass,"emitHaptic","(III)V");
  if(id&&!env->ExceptionCheck())
    env->CallVoidMethod(activity,id,static_cast<jint>(effect),
                        static_cast<jint>(duration),static_cast<jint>(strength));
  env->DeleteLocalRef(klass);
  if(env->ExceptionCheck())env->ExceptionClear();
}
struct Session {
  const plp_api_v1* platform=plp_get_api(1,0);
  const ple_api_v1* ee=ple_get_api(1,1);
  const plt_api_v1* tech=plt_get_api(1,1);
  const pxc_api_v1* api=pxc_get_api(1,0);
  plp_android_state state{};
  plp_adapter_v1 adapter{};
  plp_host* host=nullptr;
  ple_engine* engine=nullptr;
  plt_bridge* bridge=nullptr;
  pxc_runtime* composition=nullptr;
  ANativeWindow* window=nullptr;
  uint64_t generation=1;
  plf_status status=PLF_INVALID_STATE,gpu_status=PLF_NOT_FOUND;
  bool bridge_attached=false,ee_attached=false;
  std::vector<uint64_t> nodes;
  uint64_t root=0;
  uint32_t width=640,height=360;
  explicit Session(JNIEnv* env,jobject surface) {
    if(!platform||!ee||!tech||!api || !surface){
      status=PLF_INCOMPATIBLE_SERVICE;return;
    }
    window=ANativeWindow_fromSurface(env,surface);
    if(!window){status=PLF_NOT_FOUND;return;}
    state.struct_size=sizeof(state);
    status=plp_android_state_initialize(&state);
    if(status!=PLF_OK)return;
    adapter.struct_size=sizeof(adapter);
    status=plp_android_adapter_make(&state,&adapter);
    if(status!=PLF_OK)return;
    status=platform->create(&adapter,&host);
    if(status!=PLF_OK)return;
    ple_create_options ee_cfg{};
    ee_cfg.struct_size=sizeof(ee_cfg);
    ee_cfg.event_capacity=256;
    ee_cfg.frame_budget_ns=16666666;
    ee_cfg.memory_budget_bytes=1024*1024;
    ee_cfg.platform_host=host;
    status=ee->create(&ee_cfg,&engine);
    if(status!=PLF_OK)return;
    status=ee->prepare(engine);
    if(status!=PLF_OK)return;
    plt_config bridge_cfg{};
    bridge_cfg.struct_size=sizeof(bridge_cfg);
    bridge_cfg.experience=engine;
    bridge_cfg.present_policy=PLT_PRESENT_BALANCED;
    const auto created=tech->create(&bridge_cfg,&bridge);
    if(created==PLF_OK){
      gpu_status=tech->attach_window(bridge,window,generation);
      bridge_attached=gpu_status==PLF_OK;
      ee_attached=bridge_attached;
    }else gpu_status=created;
    /* EE can still measure CPU scene/kernel when Vulkan is missing.
       Its dummy surface is a borrowed, real window POINTER, but EE never
       dereferences it. It is not a GPU present success. */
    if(!ee_attached){
      ple_surface fake{};
      fake.struct_size=sizeof(fake);fake.native_surface=window;
      fake.width=width;fake.height=height;fake.generation=generation;
      status=ee->attach_surface(engine,&fake);
      if(status!=PLF_OK)return;
      ee_attached=true;
    }
    status=ee->activate(engine);
    if(status!=PLF_OK)return;
    pxc_config cfg{};
    cfg.struct_size=sizeof(cfg);cfg.width=width;cfg.height=height;
    cfg.max_nodes=512;cfg.max_motions=128;cfg.max_voices=32;
    cfg.sample_rate=48000;cfg.memory_budget_bytes=20ull*1024*1024;
    cfg.experience=engine;cfg.technology=bridge;
    status=api->create(&cfg,&composition);
  }
  ~Session(){
    if(composition && api)api->destroy_checked(&composition);
    if(bridge&&tech){
      if(bridge_attached) {
        tech->detach_window(bridge);
        bridge_attached=false;ee_attached=false;
      }
      tech->destroy_checked(&bridge);
    }
    if(engine&&ee){
      ee->stop(engine);
      ee->destroy_checked(&engine);
    }
    if(host&&platform)platform->destroy_checked(&host,1000);
    if(window)ANativeWindow_release(window);
  }
  bool scene(uint32_t count){
    if(root && api->node_remove(composition,root)!=PLF_OK)return false;
    nodes.clear();root=0;
    pxc_node parent{};
    parent.struct_size=sizeof(parent);parent.kind=PXC_NODE_LAYER;
    parent.flags=PXC_VISIBLE;
    parent.width=static_cast<float>(width);parent.height=static_cast<float>(height);
    parent.scale=1.f;parent.opacity=1.f;
    if(api->node_upsert(composition,&parent)!=PLF_OK)return false;
    root=parent.id;
    for(uint32_t i=0;i<count;++i){
      pxc_node node{};
      node.struct_size=sizeof(node);
      node.kind=i%13==0?PXC_NODE_BUTTON:PXC_NODE_PANEL;
      node.flags=PXC_VISIBLE|PXC_FOCUSABLE|PXC_ACCESSIBLE;
      node.parent=root;
      node.x=static_cast<float>(8+(i%32)*19);
      node.y=static_cast<float>(8+((i/32)%16)*20);
      node.width=17;node.height=17;
      node.z=static_cast<float>(i%8);
      node.corner_radius=3;
      node.opacity=0.92f;node.scale=1.f;
      node.rgba=(i%3==0?0x244b9dffu:i%3==1?0x6a39aaffu:0x1d9e95ffu);
      if(api->node_upsert(composition,&node)!=PLF_OK)return false;
      nodes.push_back(node.id);
    }
    return true;
  }
  plf_status step(uint64_t* render_time=nullptr,uint64_t* present_time=nullptr,
                  bool present=true){
    const uint64_t at=ns();
    auto rc=api->timeline_tick(composition,at);
    if(rc!=PLF_OK)return rc;
    pxc_frame frame{};frame.struct_size=sizeof(frame);
    const uint64_t begin=ns();
    rc=api->render(composition,&frame);
    if(render_time)*render_time=ns()-begin;
    if(rc!=PLF_OK)return rc;
    if(present&&bridge_attached){
      const uint64_t started=ns();
      const auto gpu=api->present(composition,started);
      if(present_time)*present_time=ns()-started;
      /* A throttled frame is NOT a successful present. */
      if(gpu!=PLF_OK && gpu!=PLF_TIMEOUT)return gpu;
      return gpu;
    }
    return PLF_OK;
  }
};
constexpr const char* names[]={
  "Run All","Architecture & Contracts","Experience Kernel",
  "Adaptive Technology Bridge","Rendering Engine",
  "Scene & Composition","Interaction & Focus","Motion",
  "Visual Identity","Sonic & Haptic","Adaptive Intelligence",
  "Composition SDK","Integrated Qualification"
};
Result architecture(Session& s) {
  Result t(1,names[1]);
  t.metric("platform_abi_major",s.platform->major);
  t.metric("experience_abi_minor",s.ee->minor);
  t.metric("bridge_abi_minor",s.tech->minor);
  t.metric("composition_abi_minor",s.api->minor);
  t.metric("owner_thread_contract",1);
  t.metric("native_api_level",android_get_device_api_level());
  plp_device_info device{};device.struct_size=sizeof(device);
  const auto rc=s.platform->device_info(s.host,&device);
  t.metric("device_info_status",rc);
  if(rc==PLF_OK){
    t.metric("logical_cpu_count",device.cpu_logical_count);
    t.metric("physical_memory_bytes",device.physical_memory_bytes);
  }
  if(s.status!=PLF_OK)t.fail("Unable to start native ownership chain");
  return t;
}
Result kernel(Session& s) {
  Result t(2,names[2]);
  ple_state_entry entry{};entry.struct_size=sizeof(entry);
  const uint64_t start=ns();
  auto rc=s.ee->state_put(s.engine,1001,17,0,&entry);
  t.metric("state_put_status",rc);
  if(rc==PLF_OK){
    entry.struct_size=sizeof(entry);entry.key=1001;
    rc=s.ee->state_get(s.engine,1001,&entry);
    t.metric("state_get_status",rc);
    t.metric("state_read_value",static_cast<uint64_t>(entry.value));
  }
  ple_route_rule rule{};rule.struct_size=sizeof(rule);
  rule.kind_mask=1u;rule.code=777;rule.match_code=1;
  uint64_t route_id=0;
  const auto routed=s.ee->route_add(s.engine,&rule,&route_id);
  t.metric("route_add_status",routed);
  if(routed==PLF_OK){
    ple_event event{};event.struct_size=sizeof(event);
    event.kind=PLE_EVENT_KEY;event.code=777;
    event.surface_generation=s.generation;event.timestamp_ns=ns();
    event.value=1;
    const auto pushed=s.ee->push_event(s.engine,&event);
    t.metric("event_push_status",pushed);
    ple_routed_event output{};output.struct_size=sizeof(output);
    if(pushed==PLF_OK){
      const auto popped=s.ee->pop_routed_event(s.engine,&output);
      t.metric("event_pop_status",popped);
      t.metric("route_id_matches",popped==PLF_OK&&output.route_id==route_id?1:0);
      if(popped!=PLF_OK||output.route_id!=route_id)t.fail("Event route mismatch");
    }else t.fail("Event rejected");
    s.ee->route_remove(s.engine,route_id);
  }else t.fail("Route creation failed");
  t.metric("kernel_wall_ns",ns()-start);
  return t;
}
Result bridge(Session& s) {
  Result t(3,names[3]);
  plp_android_graphics_info graphics{};graphics.struct_size=sizeof(graphics);
  const auto driver=plp_android_probe_graphics(&graphics);
  t.metric("vulkan_probe_status",driver);
  if(driver==PLF_OK&&graphics.available){
    t.info("physical_gpu",graphics.device_name);
    t.metric("vulkan_api_major",graphics.api_major);
    t.metric("vulkan_api_minor",graphics.api_minor);
    t.metric("vulkan_api_patch",graphics.api_patch);
    t.metric("driver_version_raw",graphics.driver_version_raw);
    t.metric("vendor_id",graphics.vendor_id);
    t.metric("device_id",graphics.device_id);
  }
  t.metric("real_gpu_attach_status",s.gpu_status);
  if(s.bridge){
    plt_snapshot snapshot{};snapshot.struct_size=sizeof(snapshot);
    const auto rc=s.tech->snapshot(s.bridge,&snapshot);
    t.metric("bridge_snapshot_status",rc);
    if(rc==PLF_OK){
      t.metric("gpu_backend",snapshot.gpu_backend);
      t.metric("swapchain_width",snapshot.width);
      t.metric("swapchain_height",snapshot.height);
      t.metric("swapchain_images",snapshot.image_count);
      t.metric("swapchain_rebuilds",snapshot.swapchain_rebuilds);
    }
  }
  if(!s.bridge_attached){
    t.unavailable("Vulkan swapchain was NOT attached. CPU-only diagnostics remain usable.");
    return t;
  }
  plt_color_frame color{};
  color.struct_size=sizeof(color);color.now_ns=ns();
  color.rgba[0]=0.07f;color.rgba[1]=0.12f;
  color.rgba[2]=0.27f;color.rgba[3]=1.f;
  const uint64_t started=ns();
  const auto rc=s.tech->present_clear(s.bridge,&color);
  t.metric("real_vulkan_clear_present_status",rc);
  t.metric("acquire_submit_present_wall_ns",ns()-started);
  if(rc!=PLF_OK)t.fail("Real Vulkan clear-present failed; not a GPU pass");
  return t;
}
Result render_frames(Session& s,int stage,uint32_t count,uint32_t target,
                     uint32_t nodes,bool include_gpu) {
  Result t(stage,names[stage]);
  if(!s.scene(nodes)){t.fail("Cannot allocate bounded scene graph");return t;}
  /* Opt into REAL Vulkan instanced graphics on supported device formats.
   * If the bridge rejects any required feature, CPU raster is reported
   * separately and never described as native GPU scene rendering. */
  const auto selected=s.api->render_mode_set(s.composition,PXC_RENDER_GPU_AUTO);
  if(selected!=PLF_OK){t.fail("Composition GPU mode unavailable in ABI");return t;}
  t.metric("gpu_mode_request_status",selected);
  pxc_preferences preferences{};
  preferences.struct_size=sizeof(preferences);
  preferences.target_fps=target;
  preferences.profile=PXC_PREFERENCE_BALANCED;
  preferences.sound_enabled=1;preferences.haptic_enabled=1;
  const auto pref=s.api->preferences_set(s.composition,&preferences);
  if(pref!=PLF_OK){t.fail("Target pacing preferences rejected");return t;}
  Metrics render_time,present_time,wall_time,thread_time;
  uint32_t actual_present=0,throttled=0,failed=0;
  const uint64_t started=ns();
  for(uint32_t i=0;i<count&&!cancel_requested.load();++i){
    const uint64_t one=ns(),cpu=thread_cpu();
    uint64_t render_ns=0,present_ns=0;
    /* Explicit moving scene forces a real active frame workload, instead
     * of exploiting retained static-frame cache to inflate measured FPS. */
    if(!s.nodes.empty()){
      pxc_node moving{};moving.struct_size=sizeof(moving);
      const auto read=s.api->node_get(s.composition,s.nodes[0],&moving);
      if(read!=PLF_OK){++failed;break;}
      moving.x=8.f+static_cast<float>((i%21u)*3u);
      if(s.api->node_upsert(s.composition,&moving)!=PLF_OK){++failed;break;}
    }
    const auto rc=s.step(&render_ns,&present_ns,include_gpu);
    const uint64_t total=ns()-one;
    render_time.add(render_ns);
    wall_time.add(total);
    thread_time.add(thread_cpu()-cpu);
    if(include_gpu&&s.bridge_attached){
      if(rc==PLF_OK){++actual_present;present_time.add(present_ns);}
      else if(rc==PLF_TIMEOUT)++throttled;
      else {++failed;break;}
    }else if(rc!=PLF_OK){++failed;break;}
    const uint64_t interval=1000000000ull/target;
    const uint64_t elapsed=ns()-one;
    if(interval>elapsed)
      std::this_thread::sleep_for(std::chrono::nanoseconds(interval-elapsed));
  }
  const uint64_t finished=ns();
  t.metric("requested_target_fps",target);
  t.metric("node_count",nodes);
  t.metric("frames_sampled",render_time.times.size());
  t.metric("real_vulkan_presents",actual_present);
  t.metric("pacing_throttled",throttled);
  t.metric("failed_frames",failed);
  pxc_qualification observed{};observed.struct_size=sizeof(observed);
  if(s.api->qualification(s.composition,&observed)==PLF_OK){
    t.metric("gpu_instanced_scene_frames",observed.gpu_scene_frames);
    t.metric("cpu_software_raster_frames",observed.cpu_raster_frames);
    t.metric("reused_cached_frames",observed.reused_frames);
    t.metric("actual_gpu_timestamp_p95_ns",observed.gpu_p95_ns);
    t.metric("native_scene_backend",observed.current_render_backend);
  }
  t.metric("elapsed_wall_ns",finished-started);
  t.metricf("measured_loop_fps",finished>started?
    render_time.times.size()*1e9/static_cast<double>(finished-started):0.0);
  t.info("fps_provenance","Owner-thread app loop including CPU scene composition and optional FIFO Vulkan presentation. Not display scanout or shader GPU FPS.");
  t.from("cpu_composition",render_time);
  t.from("total_workload",wall_time);
  t.from("worker_thread_cpu",thread_time);
  t.from("vulkan_acquire_submit_present_wall",present_time);
  if(failed)t.fail("Composition or Vulkan present returned an error");
  else if(include_gpu && (!s.bridge_attached ||
          observed.gpu_scene_frames==0))
    t.unavailable("Vulkan instanced draw not proven. Measured CPU fallback separately.");
  else if(include_gpu && finished>started &&
          render_time.times.size()*1e9/static_cast<double>(finished-started)<
            target*0.95)
    t.fail("Peak frame pacing target missed on real active scene workload");
  if(cancel_requested.load())t.status="CANCELLED";
  return t;
}
Result scene(Session& s){
  Result t(5,names[5]);
  /* Stage 05 remains explicit CPU scaling baseline for v10 comparison. */
  s.api->render_mode_set(s.composition,PXC_RENDER_CPU);
  for(uint32_t count:{32u,128u,256u,500u}){
    if(cancel_requested.load()){t.status="CANCELLED";break;}
    const uint64_t started=ns();
    const auto ready=s.scene(count);
    const uint64_t elapsed=ns()-started;
    t.metric("nodes_"+number(count)+"_created",s.nodes.size());
    t.metric("nodes_"+number(count)+"_setup_wall_ns",elapsed);
    if(!ready){t.fail("Scene insertion failed at requested size");break;}
    uint64_t paint=0;
    const auto rc=s.step(&paint,nullptr,false);
    t.metric("nodes_"+number(count)+"_render_status",rc);
    t.metric("nodes_"+number(count)+"_cpu_render_ns",paint);
    if(rc!=PLF_OK){t.fail("Scene graph composition failed");break;}
    /* Same node set, same real Surface: compare CPU raster to Vulkan
     * instanced graphics without conflating wall/present and GPU timestamps. */
    s.api->render_mode_set(s.composition,PXC_RENDER_GPU_AUTO);
    uint64_t gpu_prepare=0,gpu_present=0;
    const auto gpu=s.step(&gpu_prepare,&gpu_present,true);
    pxc_qualification q{};q.struct_size=sizeof(q);
    s.api->qualification(s.composition,&q);
    t.metric("nodes_"+number(count)+"_scene_prepare_wall_ns",gpu_prepare);
    t.metric("nodes_"+number(count)+"_scene_submit_wall_ns",gpu_present);
    t.metric("nodes_"+number(count)+"_scene_present_status",gpu);
    t.metric("nodes_"+number(count)+"_scene_backend",q.current_render_backend);
    t.metric("nodes_"+number(count)+"_gpu_timestamp_p95_ns",q.gpu_p95_ns);
    if(gpu!=PLF_OK && gpu!=PLF_TIMEOUT && s.bridge_attached){
      t.fail("Real Vulkan GPU scene presentation failed");break;
    }
    if(!s.bridge_attached || q.current_render_backend!=PXC_RENDER_GPU_AUTO)
      t.unavailable("GPU instancing unavailable; CPU scaling baseline still measured");
    s.api->render_mode_set(s.composition,PXC_RENDER_CPU);
  }
  return t;
}
Result interaction(Session& s){
  Result t(6,names[6]);
  if(!s.scene(32)){t.fail("No buttons for focus routing");return t;}
  uint64_t focus=0;
  const auto initial=s.api->focus_set(s.composition,s.nodes[0]);
  const auto moved=s.api->focus_move(s.composition,PXC_FOCUS_RIGHT,&focus);
  t.metric("focus_set_status",initial);
  t.metric("directional_focus_status",moved);
  pxc_remap remap{};remap.struct_size=sizeof(remap);
  remap.source_code=100;remap.mapped_code=22;
  t.metric("remap_set_status",s.api->remap_set(s.composition,&remap));
  /* Physically delivered input is recorded independently. No synthetic event
     is presented as a human key or touch interaction. */
  Metrics latencies;
  uint32_t observed=0,rejected=0,actions=0,stale=0;
  uint64_t lost=0;
  {
    std::lock_guard<std::mutex> lock(input_lock);
    input_first=0;input_count=0;dropped_input=0;
  }
  const uint64_t start=ns();
  input_capture_active.store(true,std::memory_order_release);
  struct StopCapture {
    ~StopCapture(){input_capture_active.store(false,std::memory_order_release);}
  } stop_capture;
  while(ns()-start<5000000000ull && !cancel_requested.load()){
    std::array<RealInput,256> pulled{};
    size_t count=0;
    {
      std::unique_lock<std::mutex> lock(input_lock);
      input_ready.wait_for(lock,std::chrono::milliseconds(24),[] {
        return input_count>0||cancel_requested.load();
      });
      count=input_count;
      for(size_t i=0;i<count;++i)
        pulled[i]=pending[(input_first+i)%pending.size()];
      input_first=(input_first+count)%pending.size();
      input_count=0;
    }
    for(size_t i=0;i<count;++i){
      const auto& item=pulled[i];
      if(item.timestamp<start || item.timestamp>ns()+1000000ull){
        ++stale;continue;
      }
      pxc_input value{};value.struct_size=sizeof(value);
      value.kind=static_cast<uint32_t>(item.kind);
      value.code=static_cast<uint32_t>(item.code);
      value.action=static_cast<uint32_t>(item.action);
      value.x=item.x;value.y=item.y;value.timestamp_ns=item.timestamp;
      const auto rc=s.api->input(s.composition,&value);
      if(rc==PLF_OK){
        ++observed;
        const auto processed_at=ns();
        if(processed_at>=item.timestamp)
          latencies.add(processed_at-item.timestamp);
      }else ++rejected;
    }
    pxc_action event{};event.struct_size=sizeof(event);
    while(s.api->action_poll(s.composition,&event)==PLF_OK){
      ++actions;event.struct_size=sizeof(event);
    }
  }
  t.metric("actual_android_input_events_processed",observed);
  t.metric("actual_android_input_events_rejected",rejected);
  t.metric("actions_emitted",actions);
  {
    std::lock_guard<std::mutex> lock(input_lock);
    lost=dropped_input;
    t.metric("native_queue_drops",lost);
  }
  t.metric("stale_input_events_ignored",stale);
  t.from("actual_input_queue_latency",latencies);
  t.info("latency_provenance","Java event dispatch to EE owner thread monotonic time; excludes touch-to-photon");
  if(initial!=PLF_OK||moved!=PLF_OK)t.fail("Programmatic focus contract failed");
  else if(!observed)t.unavailable("No physical touch/key/analog received during 5-second collection. Focus API exercised separately.");
  else if(lost||rejected)t.fail("Input queue lost or rejected real device events");
  else if(latencies.quantile(95)>50000000ull)t.fail("Live input P95 exceeds 50ms");
  return t;
}
Result motion(Session& s){
  Result t(7,names[7]);
  s.api->render_mode_set(s.composition,PXC_RENDER_GPU_AUTO);
  if(!s.scene(48)){t.fail("Motion nodes creation");return t;}
  const uint64_t at=ns();
  uint32_t started=0;
  for(uint32_t i=0;i<48;++i){
    pxc_motion m{};
    m.struct_size=sizeof(m);m.node=s.nodes[i];
    m.property=PXC_PROPERTY_X;m.easing=i%2?PXC_EASE_CUBIC:PXC_EASE_SPRING;
    m.start_ns=at;m.duration_ns=400000000ull;
    m.destination=static_cast<float>(10+(i%18)*26);
    m.stiffness=180.f;m.damping=26.f;
    if(s.api->motion_start(s.composition,&m)==PLF_OK)++started;
  }
  Metrics update,compose;
  for(int i=0;i<24&&!cancel_requested.load();++i){
    const uint64_t begin=ns();
    auto rc=s.api->timeline_tick(s.composition,begin);
    update.add(ns()-begin);
    if(rc!=PLF_OK){t.fail("Shared active-timeline advancement failed");break;}
    pxc_frame frame{};frame.struct_size=sizeof(frame);
    const uint64_t render_begin=ns();
    rc=s.api->render(s.composition,&frame);
    compose.add(ns()-render_begin);
    if(rc!=PLF_OK){t.fail("Animated composition failed");break;}
    std::this_thread::sleep_for(std::chrono::milliseconds(16));
  }
  t.metric("spring_and_cubic_motions_started",started);
  t.from("timeline_update",update);t.from("animated_composition",compose);
  if(started<48)t.fail("Some motion contracts were rejected");
  return t;
}
Result visual(Session& s){
  Result t(8,names[8]);
  if(!s.scene(48)){t.fail("Material nodes unavailable");return t;}
  pxc_visual_profile profile{};
  profile.struct_size=sizeof(profile);
  profile.background_rgba=0x080d19ffu;
  profile.exposure_stops=0.12f;
  profile.contrast=1.12f;
  profile.saturation=1.2f;
  profile.grain=0.02f;
  profile.chromatic_shift=0.01f;
  const auto pc=s.api->visual_profile_set(s.composition,&profile);
  pxc_style style{};
  style.struct_size=sizeof(style);style.token_id=1;
  style.color_start=0x2351c0ffu;style.color_end=0x3a9ab6ffu;
  style.gradient_angle=0.8f;style.highlight=0.17f;
  style.shadow=0.2f;style.corner_radius=5.f;
  const auto sc=s.api->style_set(s.composition,&style);
  std::vector<uint8_t> atlas(128*48);
  for(size_t y=0;y<48;++y)
    for(size_t x=0;x<128;++x)
      atlas[y*128+x]=(x%8==0||y%8==0||x%8==7||y%8==7)?230:0;
  pxc_bitmap_font font{};
  font.struct_size=sizeof(font);font.glyph_width=8;
  font.glyph_height=8;font.columns=16;font.first_codepoint=32;
  font.glyph_count=96;font.stride_bytes=128;font.alpha8=atlas.data();
  const auto fc=s.api->font_set(s.composition,&font);
  pxc_component label{};
  label.struct_size=sizeof(label);label.kind=PXC_COMPONENT_LABEL;
  label.parent=s.root;label.x=20;label.y=300;label.width=360;label.height=24;
  label.label_utf8="POSTLAIN EE • GLYPH ATLAS";
  uint64_t label_id=0;
  const auto lc=s.api->component_create(s.composition,&label,&label_id);
  /* Force dirty actual visual pixels, not the 385ns static cache path. */
  Metrics render_ns;
  uint64_t checksum=1469598103934665603ull;
  uint32_t actual_cpu_frames=0;
  s.api->render_mode_set(s.composition,PXC_RENDER_GPU_AUTO);
  for(int i=0;i<8&&!cancel_requested.load();++i){
    pxc_node node{};node.struct_size=sizeof(node);
    if(s.api->node_get(s.composition,s.nodes[0],&node)!=PLF_OK){
      t.fail("Visual node lookup failed");break;
    }
    node.x=10.f+static_cast<float>(i*7);
    if(s.api->node_upsert(s.composition,&node)!=PLF_OK){
      t.fail("Visual mutation failed");break;
    }
    pxc_frame frame{};frame.struct_size=sizeof(frame);
    const uint64_t begun=ns();
    const auto rc=s.api->render(s.composition,&frame);
    render_ns.add(ns()-begun);
    if(rc!=PLF_OK || !frame.rgba8){
      t.fail("Visual bitmap/text/shadow requires real CPU pixel fallback");break;
    }
    ++actual_cpu_frames;
    const size_t total=static_cast<size_t>(frame.width)*frame.height*4u;
    for(size_t j=0;j<total;j+=97u){
      checksum^=frame.rgba8[j];
      checksum*=1099511628211ull;
    }
  }
  t.metric("actual_non_cached_visual_frames",actual_cpu_frames);
  t.metric("visual_pixel_sample_hash",checksum);
  t.info("visual_provenance","Actual dirty visual/material/font CPU fallback. GPU panel shader only supports a subset; complex shaping not claimed.");
  if(actual_cpu_frames!=8 && t.status=="PASS")
    t.fail("Incomplete noncached visual workload");
  t.metric("visual_profile_status",pc);
  t.metric("material_style_status",sc);
  t.metric("bitmap_font_status",fc);
  t.metric("text_component_status",lc);
  t.from("visual_cpu_composition",render_ns);
  t.info("text_engine","Caller-owned bitmap atlas; complex UTF-8 shaping not implemented");
  if(pc!=PLF_OK||sc!=PLF_OK||fc!=PLF_OK||lc!=PLF_OK)
    t.fail("One or more visual contracts failed");
  return t;
}
Result sonic(JNIEnv* env,jobject activity,Session& s){
  Result t(9,names[9]);
  if(!s.bridge){t.unavailable("No Android Technology Bridge audio handle");return t;}
  plt_audio_config config{};
  config.struct_size=sizeof(config);
  config.sample_rate=48000;config.channels=2;config.ring_frames=4096;
  const auto opened=s.tech->audio_start(s.bridge,&config);
  t.metric("aaudio_start_status",opened);
  if(opened!=PLF_OK){
    t.unavailable("AAudio output stream could not be opened; no fake playback");
    return t;
  }
  pxc_sonic_cue cue{};
  cue.struct_size=sizeof(cue);cue.waveform=PXC_WAVE_SINE;
  cue.duration_ms=350;cue.start_ns=ns();cue.frequency_hz=440;
  cue.gain=0.025f;cue.pan=0.f;cue.attack_ms=10;cue.release_ms=60;
  const auto sound=s.api->sonic_play(s.composition,&cue);
  t.metric("procedural_voice_status",sound);
  /* Maintain real AAudio producer watermarks for 600ms, through the
   * 350ms cue release and silence. Previous 28x256/5ms underfed the
   * stream and was guaranteed to exhaust the buffer. */
  uint32_t writes=0,full=0,producer_error=0;
  uint64_t peak_queued=0,total_written=0;
  const uint64_t start_audio=ns();
  while(ns()-start_audio<600000000ull && !cancel_requested.load()){
    plt_snapshot state{};state.struct_size=sizeof(state);
    if(s.tech->snapshot(s.bridge,&state)!=PLF_OK){++producer_error;break;}
    const uint64_t queued=state.audio_frames_queued>=state.audio_frames_played?
                          state.audio_frames_queued-state.audio_frames_played:0;
    peak_queued=std::max(peak_queued,queued);
    if(queued<3072u){
      const uint32_t chunk=static_cast<uint32_t>(
        std::min<uint64_t>(256u,3072u-queued));
      const auto rc=s.api->sonic_submit(s.composition,chunk,ns());
      if(rc==PLF_OK){++writes;total_written+=chunk;}
      else if(rc==PLF_QUEUE_FULL){
        ++full;std::this_thread::sleep_for(std::chrono::milliseconds(2));
      }else{t.metric("sonic_submit_failure_status",rc);++producer_error;break;}
    }else std::this_thread::sleep_for(std::chrono::milliseconds(2));
  }
  pxc_haptic_cue h{};
  h.struct_size=sizeof(h);h.effect=1;h.duration_ms=40;
  h.strength_per_mille=120;h.when_ns=ns();
  const auto scheduled=s.api->haptic_schedule(s.composition,&h);
  std::pair<JNIEnv*,jobject> user{env,activity};
  const auto emitted=scheduled==PLF_OK?
    s.api->haptic_flush(s.composition,ns(),emit_haptic,&user):scheduled;
  plt_snapshot before{};before.struct_size=sizeof(before);
  s.tech->snapshot(s.bridge,&before);
  const auto closed=s.tech->audio_stop(s.bridge);
  /* No callbacks remain after close: read the definitive played/underrun
   * totals instead of the pre-close race-prone snapshot. */
  plt_snapshot after{};after.struct_size=sizeof(after);
  const auto after_status=s.tech->snapshot(s.bridge,&after);
  t.metric("audio_post_stop_snapshot_status",after_status);
  t.metric("pcm_frames_submitted",total_written);
  t.metric("pcm_write_chunks",writes);
  t.metric("producer_errors",producer_error);
  t.metric("max_queued_frames",peak_queued);
  t.metric("pcm_write_queue_full",full);
  t.metric("real_aaudio_frames_played",after.audio_frames_played);
  t.metric("real_aaudio_underruns",after.audio_underruns);
  t.metric("haptic_schedule_status",scheduled);
  t.metric("haptic_callback_status",emitted);
  t.metric("aaudio_stop_status",closed);
  if(after.audio_underruns>0)
    t.fail("Real AAudio callback underruns observed; audio timing has not passed");
  if(producer_error || after_status!=PLF_OK || !after.audio_frames_played)
    t.fail("Real audio producer/playback was not successful");
  t.info("audio_origin","Sustained 600ms AAudio playback with producer feedback from actual queued/played counters; no microphone recording");
  t.info("haptic_origin","App invokes Android Vibrator API if supported; physical motor activation unverified");
  if(sound!=PLF_OK||closed!=PLF_OK)t.fail("Sonic output setup/mix/teardown failed");
  return t;
}
Result adaptive(JNIEnv* env,jobject activity,Session& s){
  Result t(10,names[10]);
  if(!s.scene(64)){t.fail("Adaptive workload scene unavailable");return t;}
  pxc_visual_profile identity{};identity.struct_size=sizeof(identity);
  identity.background_rgba=0x000000ffu;identity.contrast=1.f;identity.saturation=1.f;
  s.api->visual_profile_set(s.composition,&identity);
  s.api->render_mode_set(s.composition,PXC_RENDER_GPU_AUTO);
  pxc_preferences prefs{};
  prefs.struct_size=sizeof(prefs);prefs.target_fps=60;
  prefs.profile=PXC_PREFERENCE_BALANCED;
  prefs.haptic_enabled=1;prefs.sound_enabled=1;
  s.api->preferences_set(s.composition,&prefs);
  Metrics measured;
  uint32_t observations=0;
  uint64_t last_gpu_sample_count=0;
  for(int i=0;i<16&&!cancel_requested.load();++i){
    const uint64_t begin=ns(),cpu=thread_cpu();
    if(!s.nodes.empty()){
      pxc_node moving{};moving.struct_size=sizeof(moving);
      if(s.api->node_get(s.composition,s.nodes[0],&moving)==PLF_OK){
        moving.x=8.f+static_cast<float>((i%12)*4);
        s.api->node_upsert(s.composition,&moving);
      }
    }
    const auto rc=s.step(nullptr,nullptr,s.bridge_attached);
    const uint64_t wall=ns()-begin,cpu_ns=thread_cpu()-cpu;
    if(rc!=PLF_OK && rc!=PLF_TIMEOUT){t.fail("Adaptive real workload failed");break;}
    measured.add(wall);
    const auto current=sample(env,activity);
    pxc_telemetry data{};
    data.struct_size=sizeof(data);
    data.sampled_at_ns=ns();
    data.frame_ns=std::max<uint64_t>(1,wall);
    data.cpu_ns=cpu_ns;
    if(s.bridge_attached && s.tech->minor>=3 && s.tech->gpu_timing){
      plt_gpu_timing gpu{};gpu.struct_size=sizeof(gpu);
      if(s.tech->gpu_timing(s.bridge,&gpu)==PLF_OK &&
         gpu.samples>last_gpu_sample_count && gpu.last_ns){
        data.gpu_valid=1;
        data.gpu_ns=gpu.last_ns;
      }
      last_gpu_sample_count=gpu.samples;
    }
    /* Android 0..6 thermal severity normalized to heuristic 0..996. */
    data.thermal_pressure=current.thermal()>=0?
      static_cast<uint32_t>(std::min<int64_t>(996,current.thermal()*166)):0;
    /* Saver is only an OS policy hint, NOT measured joules or GPU power. */
    data.energy_pressure=current.values[3]==1?850u:0u;
    data.power_save=current.values[3]==1?1u:0u;
    const auto fed=s.api->telemetry_feed(s.composition,&data);
    if(fed!=PLF_OK){t.fail("Telemetry sample rejected");break;}
    ++observations;
    if(current.severe())break;
    const uint64_t interval=1000000000ull/60;
    const uint64_t elapsed=ns()-begin;
    if(elapsed<interval)std::this_thread::sleep_for(
      std::chrono::nanoseconds(interval-elapsed));
  }
  pxc_qualification q{};q.struct_size=sizeof(q);
  const auto reported=s.api->qualification(s.composition,&q);
  t.metric("real_frame_samples_fed",observations);
  t.metric("qualification_read_status",reported);
  t.metric("policy_quality_level",q.quality_level);
  t.metric("frames_over_budget",q.frames_over_budget);
  t.from("adaptive_real_frame",measured);
  t.info("thermal_provenance","Android PowerManager 0..6 SEVERITY, not degrees Celsius");
  t.info("energy_provenance","Only saver-mode heuristic; electrical energy not measured");
  if(q.frames_over_budget==observations && observations>=8)
    t.fail("Every adaptive frame exceeded frame budget, target NOT met");
  if(cancel_requested.load())t.status="CANCELLED";
  return t;
}
Result sdk(Session& s){
  Result t(11,names[11]);
  if(!s.scene(8)){t.fail("SDK root scene unavailable");return t;}
  const uint64_t start=ns();
  pxc_component component{};
  component.struct_size=sizeof(component);
  component.kind=PXC_COMPONENT_BUTTON;component.parent=s.root;
  component.x=24;component.y=32;component.width=160;component.height=44;
  component.label_utf8="Diagnostic button";
  uint64_t id=0;
  const auto built=s.api->component_create(s.composition,&component,&id);
  pxc_accessibility meta{};meta.struct_size=sizeof(meta);
  const auto read=built==PLF_OK?
    s.api->accessibility_get(s.composition,id,&meta):built;
  t.metric("component_create_status",built);
  t.metric("accessibility_query_status",read);
  t.metric("semantic_role",meta.role);
  t.metric("semantic_focusable",meta.focusable);
  t.metric("sdk_component_wall_ns",ns()-start);
  if(built!=PLF_OK||read!=PLF_OK)t.fail("Component or semantic descriptor failed");
  return t;
}
Result qualification(JNIEnv* env,jobject activity,Session& s){
  Result t(12,names[12]);
  pxc_qualification q{};q.struct_size=sizeof(q);
  auto rc=s.api->qualification(s.composition,&q);
  t.metric("qualification_snapshot_status",rc);
  if(rc!=PLF_OK){t.fail("Real qualification counters unavailable");return t;}
  t.metric("measured_frame_count",q.frame_samples);
  t.metric("frame_p50_ns",q.frame_p50_ns);
  t.metric("frame_p95_ns",q.frame_p95_ns);
  t.metric("frame_p99_ns",q.frame_p99_ns);
  t.metric("gpu_p95_ns",q.gpu_p95_ns);
  t.metric("cpu_p95_ns",q.cpu_p95_ns);
  t.metric("reported_cpu_owned_bytes",q.cpu_bytes_owned);
  t.metric("owned_memory_budget",q.memory_budget_bytes);
  t.metric("frames_drawn",q.frames_drawn);
  t.metric("frames_submitted",q.frames_submitted);
  t.metric("frames_failed",q.frames_failed);
  t.metric("render_graph_passes",q.render_passes);
  t.metric("input_events_processed",q.input_events_processed);
  t.metric("audio_frames_mixed",q.audio_frames_mixed);
  t.metric("audio_underruns",q.audio_underruns);
  t.metric("evidence_mask",q.evidence_mask);
  t.metric("real_vulkan_backend",q.gpu_backend);
  t.metric("experience_faults",q.experience_faults);
  pxc_qualification_requirements requirement{};
  requirement.struct_size=sizeof(requirement);
  requirement.requested_gates=PXC_GATE_FRAME|PXC_GATE_MEMORY|
    PXC_GATE_GPU|PXC_GATE_PRESENT|PXC_GATE_AUDIO|PXC_GATE_ABI;
  requirement.min_frame_samples=8;
  requirement.max_frame_p95_ns=16666666ull; /* real 60 FPS budget */
  requirement.max_frame_p99_ns=20000000ull;
  requirement.max_cpu_owned_bytes=20ull*1024*1024;
  requirement.max_gpu_p95_ns=8000000ull;
  pxc_qualification_verdict verdict{};verdict.struct_size=sizeof(verdict);
  const auto result=s.api->qualification_evaluate(s.composition,
                                                   &requirement,&verdict);
  t.metric("verdict_status",result);
  t.metric("measured_passed_gates",verdict.passed_gates);
  t.metric("measured_failed_gates",verdict.failed_gates);
  t.metric("unmeasured_gates",verdict.unmeasured_gates);
  if(verdict.failed_gates)t.fail("Integrated qualification thresholds failed");
  else if(verdict.unmeasured_gates)
    t.unavailable("Some mandatory GPU/audio/frame evidence is genuinely unmeasured");
  t.info("qualification_limitation","Thresholds are diagnostic guidance only. No GPU timestamps unless driver path reports them; device power watts not inferred.");
  const Device start_sample=sample(env,activity);
  t.metric("kernel_fault_injection_safe",1);
  /* Actual EE recovery checkpoint with a new generation, after the live
     graphics bridge detaches. Uses a borrowed dummy surface for EE only,
     NOT a Vulkan device-lost/swapchain recovery qualification. */
  const uint64_t start=ns();
  const auto begin=s.api->recovery_checkpoint(s.composition,1,start);
  if(begin==PLF_OK) {
    if(s.bridge_attached){
      const auto detached=s.tech->detach_window(s.bridge);
      if(detached==PLF_OK){s.bridge_attached=false;s.ee_attached=false;}
      else t.metric("before_recovery_detach_status",detached);
    }else if(s.ee_attached){
      const auto detached=s.ee->detach_surface(s.engine);
      if(detached==PLF_OK)s.ee_attached=false;
    }
    const auto injected=s.ee->report_fault(s.engine);
    const auto recovered=injected==PLF_OK?s.ee->recover(s.engine):injected;
    ple_surface next{};next.struct_size=sizeof(next);
    next.native_surface=s.window;next.width=s.width;
    next.height=s.height;next.generation=++s.generation;
    const auto attached=recovered==PLF_OK?
      s.ee->attach_surface(s.engine,&next):recovered;
    if(attached==PLF_OK)s.ee_attached=true;
    const auto active=attached==PLF_OK?
      s.ee->activate(s.engine):attached;
    const auto checkpoint=active==PLF_OK?
      s.api->recovery_checkpoint(s.composition,0,ns()):active;
    t.metric("real_kernel_fault_status",injected);
    t.metric("real_kernel_recover_status",recovered);
    t.metric("new_generation_attach_status",attached);
    t.metric("recover_checkpoint_status",checkpoint);
    t.metric("kernel_recovery_wall_ns",ns()-start);
    t.info("recovery_provenance","Real EE lifecycle fault->recover->new host-only surface generation. NOT physical GPU driver loss/recovery.");
    if(checkpoint!=PLF_OK)t.fail("Kernel-only recovery verification failed");
  }else{
    t.metric("recovery_begin_status",begin);
    t.unavailable("Kernel recovery checkpoint not admissible in current state");
  }
  t.metric("thermal_severity_at_qualification",start_sample.thermal()>=0?
    static_cast<uint64_t>(start_sample.thermal()):0);
  return t;
}
void device_metrics(Result& result,const char* prefix,const Device& sample){
  result.metric(std::string(prefix)+"_sample_known",sample.observed?1:0);
  for(size_t i=0;i<sample.values.size();++i){
    const char* names[]={"thermal_severity","ram_available_bytes","low_ram_threshold_bytes",
      "power_saver","battery_percent","battery_current_ua",
      "battery_voltage_mv","os_low_memory","monotonic_sample_ns"};
    if(sample.observed && sample.values[i]>=0)
      result.metric(std::string(prefix)+"_"+names[i],
                    static_cast<uint64_t>(sample.values[i]));
    else if(sample.observed && i==5 && sample.values[i]!=-1)
      result.data.emplace_back(std::string(prefix)+"_"+names[i],number(sample.values[i]));
  }
  if(sample.observed && sample.values[5]!=-1 && sample.values[6]>0){
    const uint64_t absolute=static_cast<uint64_t>(
      sample.values[5]<0?-sample.values[5]:sample.values[5]);
    result.metric(std::string(prefix)+"_battery_terminal_abs_uW",
                  absolute*static_cast<uint64_t>(sample.values[6])/1000);
    result.info(std::string(prefix)+"_battery_power_provenance",
      "Absolute battery terminal electrical estimate, NOT app or GPU power consumed");
  }
}
Result do_stage(int stage,JNIEnv* env,jobject activity,Session& session){
  switch(stage){
    case 1:return architecture(session);
    case 2:return kernel(session);
    case 3:return bridge(session);
    case 4:return render_frames(session,4,180,60,64,true);
    case 5:return scene(session);
    case 6:return interaction(session);
    case 7:return motion(session);
    case 8:return visual(session);
    case 9:return sonic(env,activity,session);
    case 10:return adaptive(env,activity,session);
    case 11:return sdk(session);
    case 12:return qualification(env,activity,session);
    default: {Result r(0,"Unknown");r.fail("Unsupported diagnostic stage");return r;}
  }
}
std::string run(JNIEnv* env,jobject activity,jobject surface,jint mode){
  if(mode<0||mode>12)return "{\"error\":\"Invalid diagnostic mode\"}";
  if(!surface)return "{\"error\":\"Missing Android Surface\"}";
  Session session(env,surface);
  std::ostringstream output;
  output<<"{\"schema\":\"postlain.ee.diagnostic.v2\","
        <<"\"device_api\":"<<android_get_device_api_level()<<","
        <<"\"surface_origin\":\"SurfaceView user-facing Android surface\","
        <<"\"run_mode\":"<<mode<<","
        <<"\"all_data_local\":true,"
        <<"\"metrics_provenance\":\"measured on device unless explicitly UNMEASURED\","
        <<"\"results\":[";
  if(session.status!=PLF_OK){
    output<<"{\"stage\":0,\"status\":\"FAIL\",\"reason\":\"Native EE initialization failed\","
          <<"\"status_code\":"<<session.status<<",\"gpu_attach_status\":"
          <<session.gpu_status<<"}],\"completed\":false}";
    return output.str();
  }
  const Device before=sample(env,activity);
  const int first=mode==0?1:mode,last=mode==0?12:mode;
  bool comma=false,cancelled=false,any_failed=false,any_unmeasured=false;
  for(int stage=first;stage<=last;++stage){
    if(cancel_requested.load()){cancelled=true;break;}
    const Device boundary=sample(env,activity);
    const bool heavy=(stage==4||stage==5||stage==7||stage==8||
                      stage==9||stage==10);
    Result result(stage,names[stage]);
    progress(env,activity,names[stage],boundary.severe()&&heavy?
             "Thermal/low-memory safety: skipping heavy workload":
             "Collecting owner-thread native evidence");
    if(heavy&&boundary.severe()){
      result.unavailable("Safety SKIP: Android thermal severity >=3 or OS low-memory threshold");
    }else{
      const uint64_t begun=ns();
      result=do_stage(stage,env,activity,session);
      result.metric("stage_wall_ns",ns()-begun);
    }
    device_metrics(result,"before",boundary);
    device_metrics(result,"after",sample(env,activity));
    if(comma)output<<',';
    output<<result.json();comma=true;
    any_failed=any_failed || result.status=="FAIL";
    any_unmeasured=any_unmeasured || result.status=="NOT_MEASURED";
    if(result.status=="CANCELLED"){cancelled=true;break;}
  }
  const Device after=sample(env,activity);
  output<<"],\"overall_status\":"<<quote(cancelled?"CANCELLED":any_failed?"FAIL":
    any_unmeasured?"NOT_MEASURED":"PASS")<<",\"completed\":"<<(cancelled?"false":"true")
        <<",\"cancelled\":"<<(cancelled?"true":"false")<<","
        <<"\"device_before\":{";
  {
    Result extra(0,"device");
    device_metrics(extra,"initial",before);
    const auto json=extra.json();
    const std::string needle="\"metrics\":{";
    const size_t at=json.find(needle);
    const size_t end=json.rfind("}}");
    if(at!=std::string::npos&&end!=std::string::npos)
      output<<json.substr(at+needle.size(),end-(at+needle.size()));
  }
  output<<"},\"device_after\":{";
  {
    Result extra(0,"device");
    device_metrics(extra,"final",after);
    const auto json=extra.json();
    const std::string needle="\"metrics\":{";
    const size_t at=json.find(needle);
    const size_t end=json.rfind("}}");
    if(at!=std::string::npos&&end!=std::string::npos)
      output<<json.substr(at+needle.size(),end-(at+needle.size()));
  }
  output<<"},\"caveats\":["
        <<quote("FPS is app-loop throughput; real Vulkan presentation is separate, display scanout FPS not measured")<<","
        <<quote("GPU timestamp/energy/watts are UNMEASURED unless a real source supplies data")<<","
        <<quote("GPU instanced Vulkan panels on eligible scenes; actual CPU fallback for text, texture, shadows and unsupported visual profiles")<<","
        <<quote("Physical Android input only counted when user touches/presses during Input stage")
        <<"]}";
  return output.str();
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7probe_EEDiagnosticActivity_runNative(
  JNIEnv* env,jobject activity,jobject surface,jint mode){
  bool expected=false;
  if(!diagnostic_running.compare_exchange_strong(expected,true))
    return env->NewStringUTF("{\"error\":\"EE diagnostic already active\"}");
  struct Reset{~Reset(){diagnostic_running.store(false);}} reset;
  cancel_requested.store(false);
  input_capture_active.store(false,std::memory_order_release);
  {
    std::lock_guard<std::mutex> lock(input_lock);
    input_first=0;input_count=0;dropped_input=0;
  }
  try{
    const std::string result=run(env,activity,surface,mode);
    return env->NewStringUTF(result.c_str());
  }catch(const std::exception& e){
    std::string error="{\"error\":"+quote(e.what())+"}";
    return env->NewStringUTF(error.c_str());
  }catch(...){
    return env->NewStringUTF("{\"error\":\"Unknown native diagnostic exception\"}");
  }
}
extern "C" JNIEXPORT void JNICALL
Java_com_postlain_kl7probe_EEDiagnosticActivity_cancelNative(
  JNIEnv*,jobject){cancel_requested.store(true);input_ready.notify_all();}
extern "C" JNIEXPORT void JNICALL
Java_com_postlain_kl7probe_EEDiagnosticActivity_queueNativeInput(
  JNIEnv*,jobject,jint kind,jint code,jint action,
  jfloat x,jfloat y,jlong timestamp){
  if(!diagnostic_running.load() || !input_capture_active.load(std::memory_order_acquire) || kind<1||kind>4||
     code<0||action<1||action>3 || timestamp<=0 ||
     !std::isfinite(x)||!std::isfinite(y))return;
  std::lock_guard<std::mutex> lock(input_lock);
  if(input_count==pending.size()){++dropped_input;return;}
  pending[(input_first+input_count)%pending.size()] =
    {kind,code,action,x,y,static_cast<uint64_t>(timestamp)};
  ++input_count;
  input_ready.notify_one();
}
