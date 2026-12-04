#include <jni.h>
#include <algorithm>
#include <array>
#include <cstdint>
#include <ctime>
#include <iomanip>
#include <sstream>
#include "platform/adapters/android/postlain_android_adapter.h"
#include "platform/adapters/android/postlain_android_intelligence.h"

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
    jint notification_permission, jint overlay_permission, jint usage_permission) {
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
    o << "POSTLAIN Android Intelligence v1\n"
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

    plp_android_native_sample before{}; before.struct_size = sizeof(before);
    plp_android_native_sample after{}; after.struct_size = sizeof(after);
    const auto before_status = plp_android_collect_native(&before);
    plp_runtime_snapshot initial{}; initial.struct_size = sizeof(initial);
    const auto snapshot_status = api->snapshot(host, &initial);
    o << "\nRUNTIME / PERFORMANCE\n"
      << "Initial snapshot: " << snapshot_status << "\n"
      << "Idle workers: " << initial.controller.live_foundation_workers << "\n";

    /* Synthetic work is deliberately isolated in a second Runtime context,
     * preventing its artificial generations from contaminating real feedback. */
    plp_host* synthetic = nullptr;
    const auto synth_create = api->create(&adapter, &synthetic);
    unsigned passed = 0;
    std::array<uint64_t,4096> latency_ns{};
    if (synth_create == PLF_OK) {
        plp_resource_signal s{};
        s.struct_size = sizeof(s);
        s.foreground=1; s.max_workers=2; s.max_pending=8;
        s.feedback_alpha=250; s.enable_below=200; s.disable_above=900;
        s.policy.struct_size=sizeof(s.policy);
        s.policy.safety_allowed=1; s.policy.default_enabled=1;
        plc_controller_adaptation decision{}; decision.struct_size=sizeof(decision);
        for (unsigned i=1; i<=50000; ++i) {
            s.generation=i; s.now_tick=i;
            s.cpu_pressure=i%10 ? 100 : 900;
            const uint64_t start= i<=latency_ns.size() ? elapsed_ns() : 0;
            const auto rc=api->reconcile(synthetic,&s,&decision);
            if (i<=latency_ns.size()) latency_ns[i-1]=elapsed_ns()-start;
            if (rc != PLF_OK) break;
            ++passed;
        }
        const auto closed=api->destroy_checked(&synthetic,1000);
        o << "Synthetic host shutdown: " << closed << "\n";
    }
    const auto after_status = plp_android_collect_native(&after);
    o << "Synthetic reconcile: " << passed << "/50000\n";
    if (passed >= latency_ns.size()) {
        std::sort(latency_ns.begin(),latency_ns.end());
        o << "Synthetic dispatch p50/p95/p99: "
          << latency_ns[2047] << " / " << latency_ns[3890] << " / "
          << latency_ns[4054] << " ns (includes timing overhead)\n";
    }
    if (before_status == PLF_OK && after_status == PLF_OK) {
        o << "App process CPU time in window: "
          << (after.process_cpu_ns-before.process_cpu_ns) / 1000000.0 << " ms\n"
          << "Window wall time: "
          << (after.monotonic_ns-before.monotonic_ns) / 1000000.0 << " ms\n"
          << "Process peak RSS: " << after.process_peak_rss_bytes << " bytes\n";
    } else o << "Process telemetry: UNKNOWN\n";

    const auto valid_real= validation == PLF_OK && before_status == PLF_OK &&
                           after_status == PLF_OK;
    plp_resource_signal real{}; real.struct_size = sizeof(real);
    const auto feedback_status = valid_real ?
        plp_android_build_resource_signal(&observation,&before,&after,1,2,8,&real) :
        PLF_NOT_FOUND;
    o << "\nCLOSED-LOOP FEEDBACK\n"
      << "Real observation feedback: " << feedback_status << "\n";
    if (feedback_status == PLF_OK) {
        plc_controller_adaptation adapted{}; adapted.struct_size=sizeof(adapted);
        const auto rc=api->reconcile(host,&real,&adapted);
        o << "Controller reconcile: " << rc << "\n"
          << "Process CPU occupancy proxy: " << real.cpu_pressure << "/1000\n"
          << "System RAM occupancy proxy: " << real.memory_pressure << "/1000\n"
          << "Android thermal safety tier: " << real.thermal_pressure << "/1000\n"
          << "Low-battery conservation tier: " << real.energy_pressure << "/1000\n";
        if (rc == PLF_OK) {
            o << "Controller eligible: " << adapted.budget.eligible << "\n"
              << "Controller worker limit: " << adapted.budget.worker_limit << "\n";
        }
        plc_resource_budget_decision extended{}; extended.struct_size=sizeof(extended);
        const auto evaluation=api->evaluate_extended(host,&real,&extended);
        o << "Extended budget evaluation: " << evaluation;
        if(evaluation==PLF_OK) o << ", worker limit: " << extended.worker_limit;
        o << "\n";
    } else {
        o << "Feedback remains UNKNOWN without memory, thermal and CPU samples.\n";
    }
    o << "GPU/IO pressure: UNKNOWN (no fabricated 0% measurement)\n";
    const auto shutdown=api->destroy_checked(&host,1000);
    o << "Final shutdown: " << shutdown << "\n";
    const bool passed_all = device_status==PLF_OK && validation==PLF_OK &&
        snapshot_status==PLF_OK && passed==50000 && synth_create==PLF_OK &&
        shutdown==PLF_OK;
    o << (passed_all ? "NATIVE BASELINE PASS" : "NATIVE BASELINE FAIL");
    return env->NewStringUTF(o.str().c_str());
}
