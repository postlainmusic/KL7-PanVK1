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
#include "platform/active/postlain_active_intelligence.h"

namespace {
uint64_t elapsed_ns() {
    timespec t{};
    if (clock_gettime(CLOCK_MONOTONIC, &t) != 0) return 0;
    return static_cast<uint64_t>(t.tv_sec) * 1000000000ULL +
           static_cast<uint64_t>(t.tv_nsec);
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
    JNIEnv* env, jclass,
    jint observed_mask, jint battery_permille, jint thermal_status,
    jlong memory_available, jlong memory_total,
    jint display_width, jint display_height, jint refresh_millihz,
    jint notification_permission, jint overlay_permission, jint usage_permission,
    jint memory_low, jlong memory_threshold, jboolean power_save) {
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
    o << "POSTLAIN Active Intelligence v1.1\n"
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
    observation.monotonic_ns = elapsed_ns();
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

    /* A synthetic benchmark must NEVER serve as a workload observation. */
    plp_host* synthetic = nullptr;
    const auto synth_create = api->create(&adapter, &synthetic);
    unsigned passed = 0;
    std::array<uint64_t,4096> latency_ns{};
    plp_android_native_sample bench_before{}; bench_before.struct_size=sizeof(bench_before);
    plp_android_native_sample bench_after{}; bench_after.struct_size=sizeof(bench_after);
    const auto bench_start_status = plp_android_collect_native(&bench_before);
    plf_status synth_close = PLF_NOT_FOUND;
    if (synth_create == PLF_OK) {
        plp_resource_signal signal{};
        signal.struct_size = sizeof(signal);
        signal.foreground=1; signal.max_workers=2; signal.max_pending=8;
        signal.feedback_alpha=250; signal.enable_below=200; signal.disable_above=900;
        signal.policy.struct_size=sizeof(signal.policy);
        signal.policy.safety_allowed=1; signal.policy.default_enabled=1;
        plc_controller_adaptation decision{}; decision.struct_size=sizeof(decision);
        for (unsigned i=1; i<=50000; ++i) {
            signal.generation=i; signal.now_tick=i;
            signal.cpu_pressure=i%10 ? 100 : 900;
            const uint64_t begin = i<=latency_ns.size() ? elapsed_ns() : 0;
            const auto rc=api->reconcile(synthetic,&signal,&decision);
            if (i<=latency_ns.size()) latency_ns[i-1]=elapsed_ns()-begin;
            if (rc!=PLF_OK) break;
            ++passed;
        }
        synth_close=api->destroy_checked(&synthetic,1000);
    }
    const auto bench_end_status=plp_android_collect_native(&bench_after);
    o << "Synthetic reconcile: " << passed << "/50000\n"
      << "Synthetic host shutdown: " << synth_close << "\n";
    if (passed >= latency_ns.size()) {
        std::sort(latency_ns.begin(),latency_ns.end());
        o << "Synthetic dispatch p50/p95/p99: "
          << latency_ns[2047] << " / " << latency_ns[3890] << " / "
          << latency_ns[4054] << " ns (clock overhead included)\n";
    }
    if (bench_start_status==PLF_OK && bench_end_status==PLF_OK) {
        o << "BENCHMARK-only process CPU time: "
          << (bench_after.process_cpu_ns-bench_before.process_cpu_ns)/1000000.0
          << " ms\n"
          << "BENCHMARK wall time: "
          << (bench_after.monotonic_ns-bench_before.monotonic_ns)/1000000.0
          << " ms\n";
    }

    /* Separate quiescent observation window: never feed artificial CPU work into
     * resource decisions. Runtime remains idle while the diagnostic waits. */
    plp_android_native_sample idle_before{}; idle_before.struct_size=sizeof(idle_before);
    plp_android_native_sample idle_after{}; idle_after.struct_size=sizeof(idle_after);
    const auto idle_before_status=plp_android_collect_native(&idle_before);
    if (idle_before_status==PLF_OK) {
        timespec pause{0,100000000L};
        while (nanosleep(&pause,&pause)==-1 && errno==EINTR) {}
    }
    const auto idle_after_status=plp_android_collect_native(&idle_after);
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
    /* Thermal admission uses Android severity, not Celsius. The diagnostic
     * measures rather than actively pushing optional work in severe heat. */
    plp_active_environment environment{};
    environment.struct_size=sizeof(environment);
    environment.monotonic_ns=elapsed_ns();
    environment.observed_mask=0;
    if (observation.observed_mask & PLP_ANDROID_OBS_THERMAL) {
        environment.observed_mask|=PLP_ACTIVE_ENV_THERMAL;
        environment.thermal_status=observation.thermal_status;
    }
    if (observation.observed_mask & PLP_ANDROID_OBS_MEMORY_STATE) {
        environment.observed_mask|=PLP_ACTIVE_ENV_MEMORY;
        environment.memory_low=observation.memory_low;
    }
    environment.observed_mask|=PLP_ACTIVE_ENV_POWER;
    environment.power_save=power_save==JNI_TRUE ? 1U:0U;
    plp_active_work_request work_request{};
    work_request.struct_size=sizeof(work_request);
    work_request.importance=PLP_ACTIVE_WORK_OPTIONAL;
    work_request.now_ns=elapsed_ns();
    work_request.max_age_ns=1000000000ULL;
    plp_active_work_decision admission{};
    admission.struct_size=sizeof(admission);
    const auto admit=plp_active_admit_work(&environment,&work_request,&admission);
    o << "\nTHERMAL / WORKLOAD ADMISSION\n"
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
    o << "GPU/IO pressure: UNKNOWN (no fabricated 0% measurement)\n";
    const auto shutdown=api->destroy_checked(&host,1000);
    o << "Final shutdown: " << shutdown << "\n";
    const bool passed_all = device_status==PLF_OK && validation==PLF_OK &&
        snapshot_status==PLF_OK && passed==50000 && synth_create==PLF_OK &&
        synth_close==PLF_OK && shutdown==PLF_OK;
    o << (passed_all ? "NATIVE BASELINE PASS" : "NATIVE BASELINE FAIL");
    return env->NewStringUTF(o.str().c_str());
}
