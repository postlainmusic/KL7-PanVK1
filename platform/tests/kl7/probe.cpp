#include <jni.h>
#include <algorithm>
#include <array>
#include <cstdint>
#include <cerrno>
#include <ctime>
#include <iomanip>
#include <sstream>
#include "platform/adapters/android/postlain_android_adapter.h"
#include "platform/adapters/android/postlain_android_intelligence.h"
#include "platform/adapters/android/postlain_android_energy.h"
#include "platform/active/postlain_active_intelligence.h"
#include "platform/ultimate/postlain_ultimate_runtime.h"
#include "platform/ultimate/postlain_unified_coordinator.h"
#include <memory>

namespace {
uint64_t elapsed_ns() {
    timespec t{};
    if (clock_gettime(CLOCK_MONOTONIC, &t) != 0) return 0;
    return static_cast<uint64_t>(t.tv_sec) * 1000000000ULL +
           static_cast<uint64_t>(t.tv_nsec);
}
bool capture_admission(JNIEnv* env, jobject activity, plp_active_environment* out,
                       uint64_t* available_bytes=nullptr,
                       uint64_t* threshold_bytes=nullptr) {
    if (!out || out->struct_size != sizeof(*out)) return false;
    jlong fresh[7]{};
    bool valid=false;
    jclass klass=env->GetObjectClass(activity);
    if(klass) {
        jmethodID method=env->GetMethodID(klass,"collectAdmission","()[J");
        if(method && !env->ExceptionCheck()) {
            auto values=static_cast<jlongArray>(env->CallObjectMethod(activity,method));
            if(!env->ExceptionCheck() && values) {
                if(env->GetArrayLength(values)==7) {
                    env->GetLongArrayRegion(values,0,7,fresh);
                    valid=!env->ExceptionCheck();
                }
                env->DeleteLocalRef(values);
            }
        }
        env->DeleteLocalRef(klass);
    }
    if(env->ExceptionCheck()) env->ExceptionClear();
    if(!valid || fresh[4]<=0 || fresh[0]<0 || (fresh[0]&~7LL))
        return false;
    plp_active_environment observed{};
    observed.struct_size=sizeof(observed);
    observed.observed_mask=static_cast<uint32_t>(fresh[0]);
    observed.thermal_status=static_cast<uint32_t>(fresh[1]);
    observed.memory_low=static_cast<uint32_t>(fresh[2]);
    observed.power_save=static_cast<uint32_t>(fresh[3]);
    observed.monotonic_ns=static_cast<uint64_t>(fresh[4]);
    *out=observed;
    if(available_bytes)*available_bytes=fresh[5]>0?static_cast<uint64_t>(fresh[5]):0;
    if(threshold_bytes)*threshold_bytes=fresh[6]>0?static_cast<uint64_t>(fresh[6]):0;
    return true;
}
uint64_t thread_ns() {
    timespec t{};
    if (clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t) != 0) return 0;
    return static_cast<uint64_t>(t.tv_sec) * 1000000000ULL +
           static_cast<uint64_t>(t.tv_nsec);
}
uint64_t quantile(std::array<uint64_t,4096>& values, size_t count,
                  uint32_t numerator) {
    if (!count) return 0;
    std::sort(values.begin(),values.begin()+count);
    return values[((count-1)*numerator)/100];
}
struct BenchReport {
    plf_status status=PLF_NOT_FOUND;
    unsigned passes=0;
    uint64_t samples=0;
    uint64_t p50=0,p95=0,p99=0;
    uint64_t control_p50=0,control_p95=0,control_p99=0;
    uint64_t wall_ns=0,thread_cpu_ns=0;
    uint64_t checksum=0;
};
BenchReport benchmark_controller(const plp_api_v1* api,
                                 const plp_adapter_v1* adapter,
                                 bool control_only) {
    BenchReport out{};
    plp_host* host=nullptr;
    const auto created=api->create(adapter,&host);
    if(created!=PLF_OK) {out.status=created;return out;}
    plp_resource_signal signal{};
    signal.struct_size=sizeof(signal);
    signal.foreground=1;signal.max_workers=2;signal.max_pending=8;
    signal.feedback_alpha=250;signal.enable_below=200;signal.disable_above=900;
    signal.policy.struct_size=sizeof(signal.policy);
    signal.policy.safety_allowed=1;signal.policy.default_enabled=1;
    plc_controller_adaptation decision{};decision.struct_size=sizeof(decision);
    volatile uint64_t marker=0;
    uint64_t stamp=0;
    uint64_t wall_start=0,thread_start=0,wall_end=0,thread_end=0;
    std::array<uint64_t,4096> latency{},control{};
    for(unsigned i=1;i<=52000;++i) {
        signal.generation=i;
        signal.now_tick=i;
        signal.cpu_pressure=i%10 ? 100 : 900;
        const bool record=i>1000 && i<=50960 && (i%13)==0;
        const bool control_record=record && out.samples<latency.size();
        if(control_record) {
            stamp=elapsed_ns();
            const uint64_t later=elapsed_ns();
            control[out.samples]=later-stamp;
        }
        if(i==1001){wall_start=elapsed_ns();thread_start=thread_ns();}
        const uint64_t begin=control_record ? elapsed_ns():0;
        const auto rc=control_only ? PLF_OK : api->reconcile(host,&signal,&decision);
        if(control_record) latency[out.samples++]=elapsed_ns()-begin;
        if(rc!=PLF_OK){out.status=rc;break;}
        marker=marker + (i & 1u);
        ++out.passes;
    }
    wall_end=elapsed_ns();thread_end=thread_ns();
    out.wall_ns=wall_end>wall_start?wall_end-wall_start:0;
    out.thread_cpu_ns=thread_end>=thread_start?thread_end-thread_start:0;
    out.checksum=marker;
    if(out.passes==52000 && out.samples>=3000){
        out.p50=quantile(latency,out.samples,50);
        out.p95=quantile(latency,out.samples,95);
        out.p99=quantile(latency,out.samples,99);
        out.control_p50=quantile(control,out.samples,50);
        out.control_p95=quantile(control,out.samples,95);
        out.control_p99=quantile(control,out.samples,99);
        out.status=PLF_OK;
    }
    const auto closed=api->destroy_checked(&host,1000);
    if(closed!=PLF_OK) out.status=closed;
    return out;
}
const char* feature_name(uint32_t s) {
    switch(s) {
    case PLP_FEATURE_AVAILABLE: return "AVAILABLE";
    case PLP_FEATURE_UNAVAILABLE: return "UNAVAILABLE";
    case PLP_FEATURE_RESTRICTED: return "RESTRICTED";
    default: return "UNKNOWN";
    }
}
void print_assessment(std::ostringstream& o, const plp_api_v1* api, plp_host* host,
                      const char* label, uint64_t required) {
    plp_feature_result f{}; f.struct_size = sizeof(f);
    const auto code = api->assess(host, required, &f);
    o << label << ": " << (code == PLF_OK ? feature_name(f.state) : "ERROR") << "\n";
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7probe_MainActivity_probe(
    JNIEnv* env, jobject self,
    jint observed_mask, jint battery_permille, jint thermal_status,
    jlong memory_available, jlong memory_total,
    jint display_width, jint display_height, jint refresh_millihz,
    jint notification_permission, jint overlay_permission, jint usage_permission,
    jint memory_low, jlong memory_threshold, jboolean power_save,
    jint battery_current_ua, jint battery_voltage_mv,
    jlong observed_at_ns, jstring cache_directory) {
    std::ostringstream o;
    const auto* api = plp_get_api(PLP_ABI_MAJOR, PLP_ABI_MINOR);
    plp_android_state android{};
    plp_adapter_v1 adapter{}; adapter.struct_size = sizeof(adapter);
    plp_host* host = nullptr;
    if (!api || plp_android_state_initialize(&android) != PLF_OK ||
        plp_android_adapter_make(&android, &adapter) != PLF_OK ||
        api->create(&adapter, &host) != PLF_OK) {
        return env->NewStringUTF("FAIL: Runtime initialization");
    }
    plp_device_info info{}; info.struct_size = sizeof(info);
    const auto device_status = api->device_info(host, &info);
    o << "POSTLAIN Platform Runtime Ultimate v1.0\n"
      << "Platform ABI: " << api->major << "." << api->minor << "\n"
      << "Device probe: " << device_status << "\n"
      << "Android API: " << info.os_api_level << "\n"
      << "CPU logical count: " << info.cpu_logical_count << "\n"
      << "Physical RAM bytes: " << info.physical_memory_bytes << "\n";

    plp_android_graphics_info graphics{}; graphics.struct_size = sizeof(graphics);
    const auto graphics_status = plp_android_probe_graphics(&graphics);
    o << "\nGRAPHICS / DRIVER\n";
    if (graphics_status == PLF_OK && graphics.available) {
        o << "Vulkan physical device: " << graphics.device_name << "\n"
          << "Vulkan version: " << graphics.api_major << "." << graphics.api_minor
          << "." << graphics.api_patch << "\n"
          << "Vendor ID: 0x" << std::hex << graphics.vendor_id << std::dec << "\n"
          << "Device ID: 0x" << std::hex << graphics.device_id << std::dec << "\n"
          << "Raw driver version: " << graphics.driver_version_raw << "\n"
          << "GPU device count: " << graphics.device_count << "\n";
    } else {
        o << "Vulkan physical device: UNKNOWN (status " << graphics_status << ")\n";
    }
    o << "Actual GPU utilization / frequency / energy: UNKNOWN\n";

    plp_android_system_observation observation{};
    observation.struct_size = sizeof(observation);
    observation.observed_mask = static_cast<uint32_t>(observed_mask);
    observation.generation = 1;
    observation.monotonic_ns = observed_at_ns > 0 ?
        static_cast<uint64_t>(observed_at_ns) : 0ULL;
    observation.battery_permille = static_cast<uint32_t>(battery_permille);
    observation.thermal_status = static_cast<uint32_t>(thermal_status);
    observation.memory_available_bytes = static_cast<uint64_t>(memory_available);
    observation.memory_total_bytes = static_cast<uint64_t>(memory_total);
    observation.display_width_pixels = static_cast<uint32_t>(display_width);
    observation.display_height_pixels = static_cast<uint32_t>(display_height);
    observation.refresh_millihz = static_cast<uint32_t>(refresh_millihz);
    observation.notification_permission = static_cast<uint32_t>(notification_permission);
    observation.overlay_permission = static_cast<uint32_t>(overlay_permission);
    observation.usage_permission = static_cast<uint32_t>(usage_permission);
    observation.memory_low = static_cast<uint32_t>(memory_low);
    observation.memory_threshold_bytes = static_cast<uint64_t>(memory_threshold);

    const auto validation = plp_android_validate_system_observation(&observation);
    o << "\nANDROID OBSERVATIONS\n"
      << "Snapshot validation: " << validation << "\n";
    if (observation.observed_mask & PLP_ANDROID_OBS_BATTERY)
        o << "Battery: " << observation.battery_permille / 10.0 << "%\n";
    else o << "Battery: UNKNOWN\n";
    if (observation.observed_mask & PLP_ANDROID_OBS_THERMAL)
        o << "Thermal status: " << observation.thermal_status
          << " (Android severity, not Celsius)\n";
    else o << "Thermal status: UNKNOWN\n";
    if (observation.observed_mask & PLP_ANDROID_OBS_MEMORY)
        o << "System available RAM: " << observation.memory_available_bytes
          << " / " << observation.memory_total_bytes << " bytes\n";
    if (observation.observed_mask & PLP_ANDROID_OBS_MEMORY_STATE)
        o << "Android low-memory: " << observation.memory_low
          << ", threshold: " << observation.memory_threshold_bytes << " bytes\n";
    else o << "System available RAM: UNKNOWN\n";
    if (observation.observed_mask & PLP_ANDROID_OBS_DISPLAY)
        o << "Display: " << observation.display_width_pixels << "x"
          << observation.display_height_pixels << " at "
          << observation.refresh_millihz / 1000.0 << " Hz (reported)\n";
    else o << "Display: UNKNOWN\n";

    if (validation == PLF_OK) {
        plc_capability_snapshot caps{}; caps.struct_size = sizeof(caps);
        const auto cap_status = plp_android_capability_snapshot(
            &observation, graphics_status == PLF_OK ? 1U : 0U, &caps);
        if (cap_status == PLF_OK) {
            const auto update_status = plp_android_state_update(&android, &caps);
            const auto ingest_status = update_status == PLF_OK ?
                api->refresh_capabilities(host) : update_status;
            o << "Capability ingestion: " << ingest_status << "\n";
            if (ingest_status == PLF_OK) {
                print_assessment(o,api,host,"Battery", PLP_ANDROID_CAP_BATTERY);
                print_assessment(o,api,host,"Thermal", PLP_ANDROID_CAP_THERMAL);
                print_assessment(o,api,host,"Memory", PLP_ANDROID_CAP_MEMORY);
                print_assessment(o,api,host,"Display", PLP_ANDROID_CAP_DISPLAY);
                print_assessment(o,api,host,"Notifications", PLP_ANDROID_CAP_NOTIFY);
                print_assessment(o,api,host,"Draw overlay", PLP_ANDROID_CAP_OVERLAY);
                print_assessment(o,api,host,"Usage access", PLP_ANDROID_CAP_USAGE);
                print_assessment(o,api,host,"Vulkan", PLP_ANDROID_CAP_VULKAN);
            }
        }
    }

    plp_runtime_snapshot initial{}; initial.struct_size = sizeof(initial);
    const auto snapshot_status = api->snapshot(host, &initial);
    o << "\nRUNTIME / PERFORMANCE\n"
      << "Initial snapshot: " << snapshot_status << "\n"
      << "Idle workers: " << initial.controller.live_foundation_workers << "\n";

    /* Synthetic reconciliation is also optional stress: respect current SDK
     * severity BEFORE starting it, independently of the later workload gate. */
    plp_active_environment bench_environment{};
    bench_environment.struct_size=sizeof(bench_environment);
    const bool bench_observed=capture_admission(env,self,&bench_environment);
    plp_active_work_request bench_req{};
    bench_req.struct_size=sizeof(bench_req);
    bench_req.importance=PLP_ACTIVE_WORK_OPTIONAL;
    bench_req.now_ns=elapsed_ns();
    bench_req.max_age_ns=500000000ULL;
    plp_active_work_decision bench_admission{};
    bench_admission.struct_size=sizeof(bench_admission);
    const auto bench_gate=bench_observed ?
        plp_active_admit_work(&bench_environment,&bench_req,&bench_admission):
        PLF_NOT_FOUND;
    const bool bench_allowed=bench_gate==PLF_OK &&
        bench_admission.disposition!=PLP_ACTIVE_ADMIT_DEFER;
    o << "Synthetic benchmark admission: " << bench_gate
      << ", " << (bench_allowed ? "ALLOWED":"DEFERRED") << "\n";
    /* Warm-up and repeated paired control versus Controller trials. Samples
     * measure clock overhead in-place, not an inferred hardware speedup. */
    plp_android_native_sample bench_before{};bench_before.struct_size=sizeof(bench_before);
    plp_android_native_sample bench_after{};bench_after.struct_size=sizeof(bench_after);
    const auto bench_start_status=plp_android_collect_native(&bench_before);
    std::array<BenchReport,3> controller_trials{},control_trials{};
    bool benchmark_pass=true;
    for(size_t run=0;bench_allowed && run<controller_trials.size();++run) {
        control_trials[run]=benchmark_controller(api,&adapter,true);
        controller_trials[run]=benchmark_controller(api,&adapter,false);
        benchmark_pass &= controller_trials[run].status==PLF_OK &&
                          control_trials[run].status==PLF_OK;
    }
    const auto bench_end_status=plp_android_collect_native(&bench_after);
    o << "Benchmark runs: 3 paired control/Controller, 1000 warm-up each\n";
    o << "Benchmark status: " << (!bench_allowed ? "DEFERRED" : benchmark_pass ? "PASS":"FAIL") << "\n";
    for(size_t run=0;bench_allowed && run<controller_trials.size();++run) {
        const auto& c=controller_trials[run];
        const auto& control=control_trials[run];
        o << "Run " << (run+1) << " Controller p50/p95/p99: "
          << c.p50 << " / " << c.p95 << " / " << c.p99 << " ns"
          << " (samples " << c.samples << ", status " << c.status << ")\n"
          << "Run " << (run+1) << " Control-only p50/p95/p99: "
          << control.p50 << " / " << control.p95 << " / " << control.p99
          << " ns (clock and branch measurement baseline)\n"
          << "Run " << (run+1) << " Controller thread CPU/wall: "
          << c.thread_cpu_ns/1000000.0 << " / "
          << c.wall_ns/1000000.0 << " ms\n";
    }
    if(bench_start_status==PLF_OK && bench_end_status==PLF_OK &&
       bench_after.process_cpu_ns>=bench_before.process_cpu_ns) {
        o << "TOTAL benchmark process CPU/wall: "
          << (bench_after.process_cpu_ns-bench_before.process_cpu_ns)/1000000.0
          << " / "
          << (bench_after.monotonic_ns-bench_before.monotonic_ns)/1000000.0
          << " ms (all trials, not Runtime-only)\n";
    }

    /* Separate quiescent observation window: never feed artificial CPU work into
     * resource decisions. Runtime remains idle while the diagnostic waits. */
    plp_android_native_sample idle_before{}; idle_before.struct_size=sizeof(idle_before);
    plp_android_native_sample idle_after{}; idle_after.struct_size=sizeof(idle_after);
    plp_active_thread_sample thread_idle_before{};thread_idle_before.struct_size=sizeof(thread_idle_before);
    plp_active_thread_sample thread_idle_after{};thread_idle_after.struct_size=sizeof(thread_idle_after);
    const auto idle_thread_before_status=plp_active_sample_thread(&thread_idle_before);
    const auto idle_before_status=plp_android_collect_native(&idle_before);
    if (idle_before_status==PLF_OK) {
        timespec pause{0,100000000L};
        while (nanosleep(&pause,&pause)==-1 && errno==EINTR) {}
    }
    const auto idle_after_status=plp_android_collect_native(&idle_after);
    const auto idle_thread_after_status=plp_active_sample_thread(&thread_idle_after);
    plp_active_thread_delta idle_thread{};idle_thread.struct_size=sizeof(idle_thread);
    const auto idle_thread_delta_status=
        idle_thread_before_status==PLF_OK && idle_thread_after_status==PLF_OK ?
            plp_active_compute_thread_delta(&thread_idle_before,&thread_idle_after,
                                            &idle_thread):PLF_NOT_FOUND;
    o << "Quiescent test thread sample: " << idle_thread_delta_status;
    if(idle_thread_delta_status==PLF_OK)
        o << ", CPU " << idle_thread.thread_cpu_delta_ns/1000000.0
          << " ms, busy " << idle_thread.thread_busy_permille
          << "/1000 of one core";
    o << "\n";

    o << "Process peak RSS (process, not Runtime alone): "
      << idle_after.process_peak_rss_bytes << " bytes\n";
    o << "\nCLOSED-LOOP FEEDBACK\n";
    plp_resource_signal real{}; real.struct_size=sizeof(real);
    const bool available = validation == PLF_OK &&
                           idle_before_status==PLF_OK && idle_after_status==PLF_OK &&
                           device_status==PLF_OK;
    const auto feedback_status = available ?
        plp_android_build_resource_signal(&observation,&idle_before,&idle_after,
                                           1,info.cpu_logical_count,2,8,&real) :
        PLF_NOT_FOUND;
    o << "Quiescent observation feedback: " << feedback_status << "\n";
    if (feedback_status==PLF_OK) {
        const auto cpu_delta=idle_after.process_cpu_ns-idle_before.process_cpu_ns;
        const auto wall_delta=idle_after.monotonic_ns-idle_before.monotonic_ns;
        o << "Quiescent window wall: " << wall_delta/1000000.0 << " ms\n"
          << "Quiescent process CPU: " << cpu_delta/1000000.0 << " ms\n"
          << "Normalized PROCESS CPU proxy: " << real.cpu_pressure << "/1000\n"
          << "Android LOW-MEMORY risk tier: " << real.memory_pressure << "/1000\n"
          << "Android thermal safety tier: " << real.thermal_pressure << "/1000\n"
          << "Low-battery conservation tier: " << real.energy_pressure << "/1000\n"
          << "Power saver (SDK observation): " << (power_save==JNI_TRUE ? "ON":"OFF")
          << " (not an automatic privileged control)\n";
        plc_controller_adaptation a{}; a.struct_size=sizeof(a);
        const auto rc=api->reconcile(host,&real,&a);
        o << "Controller reconcile: " << rc << "\n";
        if (rc==PLF_OK) {
            o << "Controller eligible: " << a.budget.eligible
              << " (policy source " << a.budget.policy_source
              << ", reason flags " << a.budget.reason_flags
              << ", missing capabilities " << a.budget.missing_capabilities << ")\n"
              << "Controller predicted pressure: " << a.predicted_pressure
              << ", smoothed: " << a.smoothed_pressure << "\n"
              << "Controller worker limit: " << a.budget.worker_limit << "\n";
        }
        plc_resource_budget_decision extended{}; extended.struct_size=sizeof(extended);
        const auto ext=api->evaluate_extended(host,&real,&extended);
        o << "Extended budget evaluation: " << ext;
        if(ext==PLF_OK) o << ", eligible " << extended.eligible
                            << ", workers " << extended.worker_limit;
        o << "\n";
    } else {
        o << "Feedback UNKNOWN: missing SDK low-memory/thermal or CPU sample.\n";
    }
    /* SDK is sampled at the optional workload boundary. Unknown/expired
     * values cannot silently authorize optional work. */
    plp_active_environment environment{};environment.struct_size=sizeof(environment);
    const bool fresh_valid=capture_admission(env,self,&environment);
    o << "Active-boundary Android refresh: "
      << (fresh_valid ? "SDK returned data" : "UNKNOWN") << "\n";
    if (fresh_valid) {
        if(environment.observed_mask & PLP_ACTIVE_ENV_THERMAL)
            o << "Fresh Android thermal severity: " << environment.thermal_status << "\n";
        if(environment.observed_mask & PLP_ACTIVE_ENV_MEMORY)
            o << "Fresh Android low-memory: " << environment.memory_low << "\n";
    }
    plp_active_work_request work_request{};
    work_request.struct_size=sizeof(work_request);
    work_request.importance=PLP_ACTIVE_WORK_OPTIONAL;
    work_request.now_ns=elapsed_ns();
    work_request.max_age_ns=500000000ULL; /* conservative 500ms age */
    plp_active_work_decision admission{};
    admission.struct_size=sizeof(admission);
    const auto admit=plp_active_admit_work(&environment,&work_request,&admission);
    o << "\nTHERMAL / WORKLOAD ADMISSION\n"
      << "SDK observation age: "
      << (work_request.now_ns>=environment.monotonic_ns ?
          (work_request.now_ns-environment.monotonic_ns)/1000000ULL : 0ULL)
      << " ms (max 500ms, stale fails closed)\n"
      << "Optional workload admission: " << admit;
    if (admit==PLF_OK) o << ", decision " << admission.disposition
                         << ", budget " << admission.suggested_work_permille
                         << "/1000, reasons " << admission.reason_flags;
    o << "\n";
    work_request.importance=PLP_ACTIVE_WORK_INTERACTIVE;
    plp_active_work_decision interactive{};interactive.struct_size=sizeof(interactive);
    const auto admit_interactive=plp_active_admit_work(&environment,&work_request,&interactive);
    o << "Interactive admission: " << admit_interactive;
    if(admit_interactive==PLF_OK)
        o << ", decision " << interactive.disposition
          << ", budget " << interactive.suggested_work_permille << "/1000";
    o << "\n";
    /* Active sample is a real, bounded workload from this process. These
     * counters remain process-wide even while a named workload is running. */
    o << "\nACTIVE WORKLOAD INTELLIGENCE\n";
    plp_active_sample work_before{}; work_before.struct_size=sizeof(work_before);
    plp_active_sample work_after{}; work_after.struct_size=sizeof(work_after);
    plp_active_thread_sample active_thread_before{};active_thread_before.struct_size=sizeof(active_thread_before);
    plp_active_thread_sample active_thread_after{};active_thread_after.struct_size=sizeof(active_thread_after);
    const auto thread_start_status=plp_active_sample_thread(&active_thread_before);
    const auto sb=plp_active_sample_android(&work_before);
    uint64_t checksum=1469598103934665603ULL;
    const uint64_t workload_begin=elapsed_ns();
    const bool optional_allowed=admit==PLF_OK &&
                                admission.disposition!=PLP_ACTIVE_ADMIT_DEFER;
    const uint64_t operation_limit=optional_allowed ?
        2000000ULL * admission.suggested_work_permille / 1000ULL : 0ULL;
    for(uint64_t i=0;i<operation_limit;++i) {
        checksum=(checksum^i)*1099511628211ULL;
    }
    const uint64_t workload_end=elapsed_ns();
    const auto sa=plp_active_sample_android(&work_after);
    const auto thread_end_status=plp_active_sample_thread(&active_thread_after);
    plp_active_thread_delta active_thread{};active_thread.struct_size=sizeof(active_thread);
    const auto thread_delta_status=
        thread_start_status==PLF_OK && thread_end_status==PLF_OK ?
            plp_active_compute_thread_delta(&active_thread_before,&active_thread_after,
                                            &active_thread):PLF_NOT_FOUND;

    work_before.valid_mask|=PLP_ACTIVE_LATENCY;
    work_after.valid_mask|=PLP_ACTIVE_LATENCY;
    work_before.operation_count=0;
    work_after.operation_count=operation_limit;
    plp_active_observation active{};active.struct_size=sizeof(active);
    const auto computed=(sb==PLF_OK && sa==PLF_OK) ?
        plp_active_compute(&work_before,&work_after,&active):PLF_NOT_FOUND;
    o << "Workload admission exercised: " << (optional_allowed ? "RUN/REDUCE" : "DEFERRED") << "\n"
      << "Workload checksum: " << checksum << "\n"
      << "Workload wall time: " << (workload_end-workload_begin)/1000000.0 << " ms\n"
      << "Process sample before/after: " << sb << " / " << sa << "\n"
      << "Active computation: " << computed << "\n";
    o << "Active test THREAD CPU sample: " << thread_delta_status;
    if(thread_delta_status==PLF_OK)
        o << ", CPU " << active_thread.thread_cpu_delta_ns/1000000.0
          << " ms, busy " << active_thread.thread_busy_permille
          << "/1000 of one core";
    o << "\n";

    if (computed==PLF_OK) {
        o << "Observed mask: 0x" << std::hex << active.observed_mask << std::dec << "\n";
        if(active.observed_mask & PLP_ACTIVE_CPU)
            o << "Active process CPU share: " << active.process_cpu_permille
              << "/1000 of " << work_before.cpu_logical_count
              << " logical CPUs (process-wide)\n";
        if(active.observed_mask & PLP_ACTIVE_MEMORY)
            o << "Process RSS delta magnitude: " << active.process_rss_delta_abs
              << " bytes (not Runtime-only)\n";
        if(active.observed_mask & PLP_ACTIVE_IO)
            o << "Process read/write delta: " << active.read_delta_bytes
              << " / " << active.write_delta_bytes << " bytes\n";
        o << "Completed workload operations: " << active.operations << "\n";
        if (feedback_status==PLF_OK) {
            plp_resource_signal active_signal{};active_signal.struct_size=sizeof(active_signal);
            const auto mapped=plp_active_project_resource(&active,&real,&active_signal);
            o << "Active CPU policy projection: " << mapped << "\n";
            if(mapped==PLF_OK) {
                active_signal.generation=2;
                active_signal.now_tick=work_after.monotonic_ns / 1000000ULL;
                plc_controller_adaptation adapted{};adapted.struct_size=sizeof(adapted);
                const auto rc=api->reconcile(host,&active_signal,&adapted);
                o << "Active Controller reconcile: " << rc << "\n";
                if(rc==PLF_OK) o << "Active eligible: " << adapted.budget.eligible
                                  << ", predicted: " << adapted.predicted_pressure
                                  << ", worker limit: " << adapted.budget.worker_limit << "\n";
            }
        }
    }
    /* Deep v7: GPU queue transfer is an optional workload. Respect the
     * freshly observed admission gate, and never invent driver telemetry. */
    o << "\nDEEP RESOURCE INTELLIGENCE\n";
    plp_gpu_probe gpu_query{};gpu_query.struct_size=sizeof(gpu_query);
    const auto gpu_query_status=plp_gpu_probe_android(PLP_GPU_QUERY_ONLY,&gpu_query);
    o << "Vulkan transfer capability: " << gpu_query_status;
    if(gpu_query_status==PLF_OK)
        o << ", transfer " << gpu_query.transfer_supported
          << ", timestamp " << gpu_query.timestamp_supported
          << ", valid bits " << gpu_query.timestamp_valid_bits;
    o << "\n";
    const bool gpu_work_allowed=admit==PLF_OK &&
        admission.disposition==PLP_ACTIVE_ADMIT_RUN;
    plp_gpu_probe gpu_transfer{};gpu_transfer.struct_size=sizeof(gpu_transfer);
    const auto gpu_status=gpu_work_allowed && gpu_query_status==PLF_OK &&
                          gpu_query.transfer_supported ?
        plp_gpu_probe_android(PLP_GPU_TRANSFER,&gpu_transfer) : PLF_NOT_FOUND;
    o << "GPU transfer workload: " << (gpu_work_allowed ? "GATED ON" : "DEFERRED")
      << ", result " << gpu_status << "\n";
    if(gpu_status==PLF_OK)
        o << "GPU transfer bytes verified: " << gpu_transfer.bytes_verified
          << ", checksum " << gpu_transfer.checksum_valid
          << ", fence wall " << gpu_transfer.fence_wall_ns << " ns\n"
          << "GPU timestamp: " << (gpu_transfer.gpu_time_source==PLP_GPU_TIME_TIMESTAMP ?
              "AVAILABLE" : "UNKNOWN")
          << ", elapsed " << gpu_transfer.gpu_elapsed_ns << " ns\n";
    o << "\nVULKAN COMPUTE SHADER VERIFICATION\n";
    plp_gpu_compute_probe compute_query{};
    compute_query.struct_size=sizeof(compute_query);
    const auto compute_query_status=plp_gpu_compute_android(
        PLP_GPU_COMPUTE_QUERY_ONLY,&compute_query);
    o << "Compute device capability: " << compute_query_status;
    if(compute_query_status==PLF_OK)
        o << ", compute queue " << compute_query.compute_supported
          << ", timestamp " << compute_query.timestamp_supported;
    o << "\n";
    /* Re-sample public SDK thermal/memory state directly at the compute
     * boundary, not a cached result from the earlier CPU benchmark. */
    plp_active_environment compute_env{};
    compute_env.struct_size=sizeof(compute_env);
    const bool fresh_compute=capture_admission(env,self,&compute_env);
    plp_active_work_request compute_request{};
    compute_request.struct_size=sizeof(compute_request);
    compute_request.importance=PLP_ACTIVE_WORK_OPTIONAL;
    compute_request.now_ns=elapsed_ns();
    compute_request.max_age_ns=500000000ULL;
    plp_active_work_decision compute_decision{};
    compute_decision.struct_size=sizeof(compute_decision);
    const auto compute_gate=fresh_compute?
        plp_active_admit_work(&compute_env,&compute_request,&compute_decision):
        PLF_NOT_FOUND;
    const bool compute_allowed=compute_gate==PLF_OK &&
        compute_decision.disposition==PLP_ACTIVE_ADMIT_RUN &&
        compute_query_status==PLF_OK && compute_query.compute_supported;
    plp_gpu_compute_probe compute_output{};
    compute_output.struct_size=sizeof(compute_output);
    const auto compute_result=compute_allowed?
        plp_gpu_compute_android(PLP_GPU_COMPUTE_RUN,&compute_output):PLF_NOT_FOUND;
    o << "Compute fresh SDK gate: " << compute_gate
      << ", policy " << compute_decision.disposition
      << ", execution allowed " << (compute_allowed?1:0) << "\n"
      << "Real GPU shader dispatch: " << compute_result << "\n";
    if(compute_result==PLF_OK)
        o << "Compute shader verified: " << compute_output.checksum_valid
          << ", 32-bit outputs " << compute_output.invocations_verified
          << ", bytes " << compute_output.bytes_verified
          << ", fence wall " << compute_output.fence_wall_ns
          << " ns, GPU timer source " << compute_output.gpu_time_source
          << ", GPU elapsed " << compute_output.gpu_elapsed_ns
          << " ns (compute dispatch only, not frame latency)\n";
    o << "\nVULKAN OFFSCREEN GRAPHICS VERIFICATION\n";
    plp_gpu_render_probe render_query{};
    render_query.struct_size=sizeof(render_query);
    const auto render_query_status=plp_gpu_render_android(
        PLP_GPU_RENDER_QUERY_ONLY,&render_query);
    o << "Render device capability: " << render_query_status;
    if(render_query_status==PLF_OK)
        o << ", graphics " << render_query.graphics_supported
          << ", target " << render_query.width << "x" << render_query.height;
    o << "\n";
    plp_active_environment render_env{};
    render_env.struct_size=sizeof(render_env);
    const bool fresh_render=capture_admission(env,self,&render_env);
    plp_active_work_request render_request{};
    render_request.struct_size=sizeof(render_request);
    render_request.importance=PLP_ACTIVE_WORK_OPTIONAL;
    render_request.now_ns=elapsed_ns();
    render_request.max_age_ns=500000000ULL;
    plp_active_work_decision render_decision{};
    render_decision.struct_size=sizeof(render_decision);
    const auto render_gate=fresh_render?
        plp_active_admit_work(&render_env,&render_request,&render_decision):
        PLF_NOT_FOUND;
    const bool render_allowed=render_gate==PLF_OK &&
        render_decision.disposition==PLP_ACTIVE_ADMIT_RUN &&
        render_query_status==PLF_OK && render_query.graphics_supported;
    plp_gpu_render_probe render_output{};
    render_output.struct_size=sizeof(render_output);
    const auto render_result=render_allowed?
        plp_gpu_render_android(PLP_GPU_RENDER_RUN,&render_output):PLF_NOT_FOUND;
    o << "Render fresh SDK gate: " << render_gate
      << ", policy " << render_decision.disposition
      << ", execution allowed " << (render_allowed?1:0) << "\n"
      << "Real GPU offscreen raster draw: " << render_result << "\n";
    if(render_result==PLF_OK)
        o << "Render verified RGBA8 pixels: " << render_output.pixels_verified
          << ", bytes " << render_output.bytes_verified
          << ", fragment checksum " << render_output.checksum_valid
          << ", fence wall " << render_output.fence_wall_ns
          << " ns (offscreen draw+copy, NOT display FPS)\n";
    plp_owned_memory owned{};owned.struct_size=sizeof(owned);
    const auto account_start=plp_owned_memory_change(&owned,4096,1);
    const auto account_end=account_start==PLF_OK ?
        plp_owned_memory_change(&owned,4096,0):account_start;
    o << "Explicit owned allocation accounting: " << account_start
      << " / " << account_end << ", live " << owned.live_bytes
      << ", peak " << owned.peak_bytes
      << " bytes (fixture only, not whole Runtime)\n";
    plp_io_window throughput{};throughput.struct_size=sizeof(throughput);
    const auto io_window=(computed==PLF_OK &&
                          (active.observed_mask & PLP_ACTIVE_IO)) ?
        plp_io_compute(active.read_delta_bytes > UINT64_MAX-active.write_delta_bytes ?
                           UINT64_MAX : active.read_delta_bytes+active.write_delta_bytes,
                       active.interval_ns,&throughput):PLF_NOT_FOUND;
    o << "Observed process IO window: " << io_window;
    if(io_window==PLF_OK)
        o << ", " << throughput.bytes_per_second << " B/s";
    o << " (may be zero even if cache reads occurred)\n";
    o << "\nULTIMATE RUNTIME SESSION\n";
    plu_config ultimate_cfg{};
    ultimate_cfg.struct_size=sizeof(ultimate_cfg);
    ultimate_cfg.observation_max_age_ns=500000000ULL;
    ultimate_cfg.recovery_cooldown_ns=200000000ULL;
    ultimate_cfg.maximum_memory_bytes=1024*1024;
    ultimate_cfg.limit_units_per_epoch=10000;
    plu_session* ultimate=nullptr;
    const auto ultimate_created=plu_create(&ultimate_cfg,&ultimate);
    o << "Ultimate session create: " << ultimate_created << "\n";
    if(ultimate_created==PLF_OK) {
        plu_environment recent{};
        recent.struct_size=sizeof(recent);
        plp_active_environment new_sdk{};
        new_sdk.struct_size=sizeof(new_sdk);
        const bool latest=capture_admission(env,self,&new_sdk);
        if(latest) {
            recent.observed_mask=new_sdk.observed_mask;
            recent.monotonic_ns=new_sdk.monotonic_ns;
            recent.thermal_status=new_sdk.thermal_status;
            recent.memory_low=new_sdk.memory_low;
            recent.power_save=new_sdk.power_save;
        }
        const auto observed_status=latest?plu_observe(ultimate,&recent):PLF_NOT_FOUND;
        o << "Fresh SDK -> Ultimate environment: " << observed_status << "\n";
        plu_work work{};
        work.struct_size=sizeof(work);work.kind=PLU_WORK_CPU;
        work.importance=PLP_ACTIVE_WORK_OPTIONAL;
        work.units=4096;work.now_ns=elapsed_ns();
        uint64_t ultimate_checksum=0;
        plu_decision ultimate_admission{};ultimate_admission.struct_size=sizeof(ultimate_admission);
        const auto ultimate_status=plu_execute(ultimate,&work,
            [](void* user,uint32_t units)->plf_status {
                auto* count=static_cast<uint64_t*>(user);
                for(uint32_t n=0;n<units;++n) *count=(*count*33ULL)^(n+1);
                return PLF_OK;
            },&ultimate_checksum,&ultimate_admission);
        o << "Ultimate execution: " << ultimate_status
          << ", decision " << ultimate_admission.disposition
          << ", admitted units " << ultimate_admission.admitted_units
          << ", reason flags " << ultimate_admission.reason_flags
          << ", checksum " << ultimate_checksum << "\n";
        if(ultimate_status==PLF_OK &&
           ultimate_admission.disposition!=PLU_DISPATCH_DEFER) {
            plu_work buffered_work{};
            buffered_work.struct_size=sizeof(buffered_work);
            buffered_work.kind=PLU_WORK_CPU;
            buffered_work.importance=PLP_ACTIVE_WORK_OPTIONAL;
            buffered_work.now_ns=elapsed_ns();
            buffered_work.units=512;
            buffered_work.owned_memory_bytes=2048;
            uint64_t buffered_checksum=0;
            plu_decision buffered_decision{};
            buffered_decision.struct_size=sizeof(buffered_decision);
            const auto buffered_status=plu_execute_buffered(ultimate,&buffered_work,
                [](void* state,uint32_t count,void* storage,uint64_t bytes)->plf_status {
                    if(!storage || bytes!=2048)return PLF_INVALID_ARGUMENT;
                    auto* result=static_cast<uint64_t*>(state);
                    for(uint32_t i=0;i<count;++i){
                        static_cast<uint8_t*>(storage)[i%bytes]=static_cast<uint8_t>(i);
                        *result+=static_cast<uint8_t*>(storage)[i%bytes];
                    }
                    return PLF_OK;
                },&buffered_checksum,&buffered_decision);
            o << "Ultimate managed workload: " << buffered_status
              << ", disposition " << buffered_decision.disposition
              << ", admitted " << buffered_decision.admitted_units
              << ", checksum " << buffered_checksum
              << " (2048-byte owned scratch, auto released)\n";
        }
        plu_execution_metrics ultimate_metrics{};
        ultimate_metrics.struct_size=sizeof(ultimate_metrics);
        const auto metrics_status=plu_last_execution(ultimate,&ultimate_metrics);
        o << "Ultimate last callback metrics: " << metrics_status;
        if(metrics_status==PLF_OK) {
            o << ", provenance " << ultimate_metrics.valid_mask
              << ", wall " << ultimate_metrics.callback_wall_ns
              << " ns, thread CPU " << ultimate_metrics.callback_thread_cpu_ns
              << " ns, completed units " << ultimate_metrics.completed_units;
        }
        o << "\n";
        if(cache_directory) {
            const char* path=env->GetStringUTFChars(cache_directory,nullptr);
            if(path && !env->ExceptionCheck()) {
                struct IoContext {
                    const char* directory;
                    plp_io_probe result;
                    plf_status status;
                };
                IoContext io_context{path,{},PLF_NOT_FOUND};
                io_context.result.struct_size=sizeof(io_context.result);
                plu_work io_work{};
                io_work.struct_size=sizeof(io_work);
                io_work.kind=PLU_WORK_IO;
                io_work.importance=PLP_ACTIVE_WORK_OPTIONAL;
                io_work.units=1;
                io_work.now_ns=elapsed_ns();
                plu_decision io_admission{};
                io_admission.struct_size=sizeof(io_admission);
                const auto io_task=plu_execute(ultimate,&io_work,
                    [](void* user,uint32_t units)->plf_status {
                        auto& task=*static_cast<IoContext*>(user);
                        if(units!=1)return PLF_INVALID_ARGUMENT;
                        task.status=plp_io_probe_android(task.directory,&task.result);
                        return task.status;
                    },&io_context,&io_admission);
                o << "Ultimate real cache I/O: " << io_task
                  << ", decision " << io_admission.disposition
                  << ", reason flags " << io_admission.reason_flags << "\n";
                if(io_task==PLF_OK &&
                   io_admission.disposition!=PLU_DISPATCH_DEFER) {
                    o << "Cache file write/read verified: "
                      << io_context.result.written_bytes << " / "
                      << io_context.result.read_bytes << " bytes, checksum "
                      << io_context.result.checksum_valid
                      << ", wall " << io_context.result.write_wall_ns
                      << " / " << io_context.result.read_wall_ns
                      << " ns (page-cache-inclusive, not physical disk bandwidth)\n";
                }
                env->ReleaseStringUTFChars(cache_directory,path);
            } else {
                if(env->ExceptionCheck())env->ExceptionClear();
                o << "Ultimate cache I/O: UNKNOWN (no app-private cache path)\n";
            }
        }
        plu_snapshot ultimate_state{};ultimate_state.struct_size=sizeof(ultimate_state);
        const auto stats_status=plu_snapshot_state(ultimate,&ultimate_state);
        o << "Ultimate snapshot: " << stats_status;
        if(stats_status==PLF_OK)
            o << ", completed units " << ultimate_state.work_completed_units
              << ", deferred " << ultimate_state.deferred_count
              << ", live/peak tracked bytes " << ultimate_state.live_memory_bytes
              << "/" << ultimate_state.peak_memory_bytes
              << ", events " << ultimate_state.accepted_events
              << ", rejected " << ultimate_state.rejected_events;
        o << "\n";
        o << "Ultimate session destroy: " << plu_destroy(&ultimate) << "\n";
    }

    o << "\nUNIFIED CLOSED-LOOP CPU/GPU/RENDER/IO ORCHESTRATION\n";
    plu_coord_config cfg{};
    cfg.struct_size=sizeof(cfg);
    cfg.core.struct_size=sizeof(cfg.core);
    cfg.core.observation_max_age_ns=500000000ULL;
    cfg.core.recovery_cooldown_ns=200000000ULL;
    cfg.core.maximum_memory_bytes=1024*1024;
    cfg.core.limit_units_per_epoch=10000;
    cfg.breaker_failure_threshold=2;
    cfg.breaker_cooldown_ns=500000000ULL;
    cfg.maximum_jobs_per_tick=4;
    /* Based on owner's prior KL7 113-117ms GPU whole-callback
     * observations. Diagnostic-only, NOT a game frame deadline. */
    cfg.gpu_budget_ns=120000000ULL;
    cfg.battery_conserve_below_permille=200; /* explicit advisory policy, not measured savings */
    if(memory_threshold>0)
        cfg.minimum_available_memory_bytes=static_cast<uint64_t>(memory_threshold);
    plu_coordinator* unified=nullptr;
    const auto create_coord=plu_coord_create(&cfg,&unified);
    o << "Unified create: " << create_coord << "\n";
    if(create_coord==PLF_OK) {
        plp_active_environment sdk{};
        sdk.struct_size=sizeof(sdk);
        uint64_t fresh_available=0,fresh_threshold=0;
        const bool sdk_fresh=capture_admission(
            env,self,&sdk,&fresh_available,&fresh_threshold);
        plu_coord_signal signal{};
        signal.struct_size=sizeof(signal);
        if(sdk_fresh) {
            signal.os.struct_size=sizeof(signal.os);
            signal.os.observed_mask=sdk.observed_mask;
            signal.os.monotonic_ns=sdk.monotonic_ns;
            signal.os.thermal_status=sdk.thermal_status;
            signal.os.memory_low=sdk.memory_low;
            signal.os.power_save=sdk.power_save;
            signal.now_ns=sdk.monotonic_ns;
        }
        if((observed_mask&1) && battery_permille>=0 && battery_permille<=1000) {
            signal.known_mask|=PLU_COORD_BATTERY_LEVEL;
            signal.battery_level_permille=static_cast<uint32_t>(battery_permille);
        }
        if(sdk_fresh && fresh_threshold>0 && fresh_available>=fresh_threshold) {
            signal.known_mask|=PLU_COORD_AVAILABLE_MEMORY;
            signal.available_memory_bytes=fresh_available;
        }
        plp_battery_electrical_sample battery_power{};
        battery_power.struct_size=sizeof(battery_power);
        if(battery_voltage_mv>0 &&
           plp_android_battery_electrical(static_cast<int64_t>(battery_current_ua),
                 static_cast<uint32_t>(battery_voltage_mv),&battery_power)==PLF_OK) {
            signal.known_mask|=PLU_COORD_BATTERY_TERMINAL_POWER;
            signal.battery_terminal_power_uw=battery_power.absolute_battery_power_uw;
        }
        struct WorkloadState {
            uint64_t checksum=0;
            plp_gpu_compute_probe compute{};
            plp_gpu_render_probe render{};
            plp_io_probe io{};
            const char* directory=nullptr;
        } state{};
        state.compute.struct_size=sizeof(state.compute);
        state.render.struct_size=sizeof(state.render);
        state.io.struct_size=sizeof(state.io);
        state.directory=cache_directory?
            env->GetStringUTFChars(cache_directory,nullptr):nullptr;
        if(env->ExceptionCheck()) {env->ExceptionClear();state.directory=nullptr;}
        plu_coord_job jobs[4]{};
        for(uint32_t k=0;k<4;++k){
            jobs[k].struct_size=sizeof(jobs[k]);
            jobs[k].id=k+1;
            jobs[k].importance=k?PLP_ACTIVE_WORK_OPTIONAL:PLP_ACTIVE_WORK_INTERACTIVE;
            jobs[k].units=k?1:512;
            jobs[k].estimated_wall_ns=1000000; /* nonbinding host hint; no lane budget set */
            jobs[k].user=&state;
        }
        jobs[0].kind=PLU_WORK_CPU;jobs[0].scratch_bytes=256;
        jobs[0].callback=[](void* ptr,uint32_t n,void* memory,uint64_t size)->plf_status {
            if(!memory || size!=256)return PLF_INVALID_ARGUMENT;
            auto& state=*static_cast<WorkloadState*>(ptr);
            for(uint32_t i=0;i<n;++i) {
                static_cast<uint8_t*>(memory)[i%size]=static_cast<uint8_t>(i);
                state.checksum+=static_cast<uint8_t*>(memory)[i%size];
            }
            return PLF_OK;
        };
        jobs[1].kind=PLU_WORK_GPU;
        jobs[1].callback=[](void* ptr,uint32_t n,void*,uint64_t)->plf_status {
            if(n!=1)return PLF_INVALID_ARGUMENT;
            auto& state=*static_cast<WorkloadState*>(ptr);
            return plp_gpu_compute_android(PLP_GPU_COMPUTE_RUN,&state.compute);
        };
        jobs[2].kind=PLU_WORK_GPU;
        jobs[2].callback=[](void* ptr,uint32_t n,void*,uint64_t)->plf_status {
            if(n!=1)return PLF_INVALID_ARGUMENT;
            auto& state=*static_cast<WorkloadState*>(ptr);
            return plp_gpu_render_android(PLP_GPU_RENDER_RUN,&state.render);
        };
        jobs[3].kind=PLU_WORK_IO;
        jobs[3].callback=[](void* ptr,uint32_t n,void*,uint64_t)->plf_status {
            if(n!=1)return PLF_INVALID_ARGUMENT;
            auto& state=*static_cast<WorkloadState*>(ptr);
            return state.directory?plp_io_probe_android(state.directory,&state.io):
                                  PLF_NOT_FOUND;
        };
        plu_coord_result outcomes[4]{};
        for(auto& result:outcomes)result.struct_size=sizeof(result);
        const auto tick=sdk_fresh?
            plu_coord_tick(unified,&signal,jobs,4,outcomes,4):PLF_NOT_FOUND;
        o << "Unified SDK gate: " << (sdk_fresh?"FRESH":"UNKNOWN")
          << ", known mask " << signal.known_mask
          << ", tick " << tick << "\n";
        if(tick==PLF_OK) {
            const char* names[4]={"CPU","GPU COMPUTE","GPU RASTER","IO"};
            for(uint32_t k=0;k<4;++k) {
                const auto& result=outcomes[k];
                o << names[k] << " coordinated status " << result.status
                  << ", disposition " << result.disposition
                  << ", units " << result.authorized_units
                  << ", reason " << result.reason_flags
                  << ", wall " << result.callback_wall_ns
                  << " ns, faults " << result.consecutive_faults << "\n";
            }
            o << "Coordinated integrity: CPU " << state.checksum
              << ", GPU " << state.compute.checksum_valid
              << ", raster " << state.render.checksum_valid
              << ", IO " << state.io.checksum_valid
              << " (real work routed via one coordinator)\n";
        }
        /* Same owner session and real Vulkan/I/O jobs across fresh Android
         * thermal and RAM samples. Never infer GPU frame timing from this. */
        if(tick==PLF_OK)for(uint32_t phase=2;phase<=3;++phase) {
            plp_active_environment refreshed{};
            refreshed.struct_size=sizeof(refreshed);
            uint64_t available=0,threshold=0;
            if(!capture_admission(env,self,&refreshed,&available,&threshold)) {
                o << "Unified repeat tick " << phase
                  << ": SDK observations unavailable, fail closed\n";
                break;
            }
            signal.os.struct_size=sizeof(signal.os);
            signal.os.observed_mask=refreshed.observed_mask;
            signal.os.monotonic_ns=refreshed.monotonic_ns;
            signal.os.thermal_status=refreshed.thermal_status;
            signal.os.memory_low=refreshed.memory_low;
            signal.os.power_save=refreshed.power_save;
            signal.now_ns=refreshed.monotonic_ns;
            signal.known_mask&=~PLU_COORD_AVAILABLE_MEMORY;
            if(threshold>0 && available>=threshold) {
                signal.known_mask|=PLU_COORD_AVAILABLE_MEMORY;
                signal.available_memory_bytes=available;
            }
            plu_coord_result repeated[4]{};
            for(auto& r:repeated)r.struct_size=sizeof(r);
            const auto again=plu_coord_tick(unified,&signal,jobs,4,repeated,4);
            o << "Unified real repeat tick " << phase << ": " << again
              << ", thermal " << signal.os.thermal_status
              << ", memory refreshed "
              << ((signal.known_mask&PLU_COORD_AVAILABLE_MEMORY)?"YES":"UNKNOWN")
              << "\n";
            if(again!=PLF_OK)break;
            const char* kind[4]={"CPU","GPU COMPUTE","GPU RASTER","IO"};
            for(uint32_t index=0;index<4;++index)
                o << "  " << kind[index] << ": disposition "
                  << repeated[index].disposition
                  << ", units " << repeated[index].authorized_units
                  << ", reasons " << repeated[index].reason_flags
                  << ", callback wall " << repeated[index].callback_wall_ns
                  << " ns, faults " << repeated[index].consecutive_faults << "\n";
        }
        plu_coord_snapshot snapshot{};
        snapshot.struct_size=sizeof(snapshot);
        const auto snap=plu_coord_snapshot_state(unified,&snapshot);
        o << "Unified snapshot " << snap;
        if(snap==PLF_OK) {
            o << ", ticks " << snapshot.ticks
              << ", success " << snapshot.succeeded_jobs
              << ", failures " << snapshot.failed_jobs
              << ", deferred " << snapshot.deferred_jobs
              << ", owner memory live/peak " << snapshot.owner_live_memory_bytes
              << "/" << snapshot.owner_peak_memory_bytes
              << ", energy estimate " << snapshot.estimated_energy_charged_uj
              << " uJ (NOT measured GPU or module power)";
        }
        o << "\n";
        if(state.directory)env->ReleaseStringUTFChars(cache_directory,state.directory);
        o << "Unified destroy " << plu_coord_destroy(&unified) << "\n";
    }
    o << "GPU/IO pressure: UNKNOWN (no fabricated 0% measurement)\n";
    const auto shutdown=api->destroy_checked(&host,1000);
    o << "Final shutdown: " << shutdown << "\n";
    const bool passed_all = device_status==PLF_OK && validation==PLF_OK &&
        snapshot_status==PLF_OK && benchmark_pass && shutdown==PLF_OK;
    o << (passed_all ? "NATIVE BASELINE PASS" : "NATIVE BASELINE FAIL");
    return env->NewStringUTF(o.str().c_str());
}


namespace {
plu_session* fixture_event_session(jlong handle) {
    return reinterpret_cast<plu_session*>(static_cast<uintptr_t>(handle));
}
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeEventCreate(JNIEnv*,jobject) {
    plu_config config{};
    config.struct_size=sizeof(config);
    config.observation_max_age_ns=500000000ULL;
    config.recovery_cooldown_ns=200000000ULL;
    config.maximum_memory_bytes=1024*1024;
    plu_session* instance=nullptr;
    if(plu_create(&config,&instance)!=PLF_OK)return 0;
    return static_cast<jlong>(reinterpret_cast<uintptr_t>(instance));
}
extern "C" JNIEXPORT jint JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeEventObserve(JNIEnv*,jobject,
    jlong handle,jint known,jint thermal,jint low,jint saver,jlong timestamp) {
    if(!handle || timestamp<=0 || known<0 || thermal<0 || low<0 || saver<0)
        return static_cast<jint>(PLF_INVALID_ARGUMENT);
    plu_environment observation{};
    observation.struct_size=sizeof(observation);
    observation.observed_mask=static_cast<uint32_t>(known);
    observation.thermal_status=static_cast<uint32_t>(thermal);
    observation.memory_low=static_cast<uint32_t>(low);
    observation.power_save=static_cast<uint32_t>(saver);
    observation.monotonic_ns=static_cast<uint64_t>(timestamp);
    return static_cast<jint>(plu_observe(fixture_event_session(handle),&observation));
}
extern "C" JNIEXPORT jint JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeEventLifecycle(JNIEnv*,jobject,
    jlong handle,jint kind,jlong timestamp) {
    if(!handle || timestamp<=0 || kind<0)return static_cast<jint>(PLF_INVALID_ARGUMENT);
    return static_cast<jint>(plu_event(fixture_event_session(handle),
        static_cast<uint32_t>(kind),static_cast<uint64_t>(timestamp)));
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeEventSnapshot(JNIEnv* env,jobject,
    jlong handle) {
    if(!handle)return env->NewStringUTF("EVENT GATEWAY: NO SESSION");
    plu_snapshot state{};state.struct_size=sizeof(state);
    const auto rc=plu_snapshot_state(fixture_event_session(handle),&state);
    std::ostringstream out;
    out << "Native event session snapshot: " << rc;
    if(rc==PLF_OK)
        out << ", received events " << state.accepted_events
            << ", rejected events " << state.rejected_events
            << ", foreground " << state.foreground
            << ", observed " << state.observation_valid
            << ", last SDK timestamp " << state.last_observation_ns
            << ", cooldown deadline " << state.recovery_until_ns
            << ", background workers 0 (caller-driven)";
    return env->NewStringUTF(out.str().c_str());
}
extern "C" JNIEXPORT jint JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeEventDestroy(JNIEnv*,jobject,
    jlong handle) {
    if(!handle)return static_cast<jint>(PLF_INVALID_ARGUMENT);
    auto* instance=fixture_event_session(handle);
    return static_cast<jint>(plu_destroy(&instance));
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_postlain_kl7probe_MainActivity_nativeBatteryElectrical(JNIEnv* env,jobject,
                                                                 jint currentUa,jint voltageMv) {
    plp_battery_electrical_sample value{};
    value.struct_size=sizeof(value);
    const auto status=voltageMv>0?
        plp_android_battery_electrical(static_cast<int64_t>(currentUa),
                                       static_cast<uint32_t>(voltageMv),&value):
        PLF_NOT_FOUND;
    std::ostringstream out;
    if(status==PLF_OK) {
        out << "Battery current " << value.signed_current_ua
            << " uA, voltage " << value.voltage_mv << " mV"
            << ", absolute net battery power " << value.absolute_battery_power_uw
            << " uW, direction " << value.flow
            << " (battery terminal estimate, NOT device/GPU consumed watts)";
    } else out << "UNKNOWN (public SDK current/voltage missing or invalid)";
    return env->NewStringUTF(out.str().c_str());
}
