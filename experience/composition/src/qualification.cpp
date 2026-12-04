#include "experience/composition/src/composition_internal.hpp"
namespace composition {
namespace {
uint64_t percentile(const std::array<uint64_t,PXC_MAX_FRAME_SAMPLES>& data,
                    uint32_t n,uint32_t pct,bool nonzero=false){
  std::array<uint64_t,PXC_MAX_FRAME_SAMPLES> copy{};
  uint32_t count=0;
  for(uint32_t i=0;i<n;++i)if(!nonzero||data[i])copy[count++]=data[i];
  if(!count)return 0; /* explicitly UNMEASURED */
  std::sort(copy.begin(),copy.begin()+count);
  const uint32_t rank=static_cast<uint32_t>(
    (static_cast<uint64_t>(pct)*count+99u)/100u);
  return copy[std::min(count-1,rank-1)];
}
}
plf_status qualification(Runtime& r,pxc_qualification* out){
  if(!out || out->struct_size!=sizeof(*out))return PLF_INVALID_ARGUMENT;
  pxc_qualification report{};
  report.struct_size=sizeof(report);
  report.quality_level=r.quality;report.target_fps=r.prefs.target_fps;
  report.frame_samples=r.sample_count;
  report.frame_p50_ns=percentile(r.frame_samples,r.sample_count,50);
  report.frame_p95_ns=percentile(r.frame_samples,r.sample_count,95);
  report.frame_p99_ns=percentile(r.frame_samples,r.sample_count,99);
  report.gpu_p95_ns=percentile(r.gpu_samples,r.sample_count,95,true);
  report.cpu_p95_ns=percentile(r.cpu_samples,r.sample_count,95,true);
  if(r.sample_count)report.evidence_mask|=PXC_EVIDENCE_HOST_FRAME;
  if(report.gpu_p95_ns)report.evidence_mask|=PXC_EVIDENCE_GPU_SAMPLE;
  report.frames_drawn=r.frames_drawn;
  report.frames_submitted=r.frames_submitted;
  report.frames_failed=r.frames_failed;
  report.frames_over_budget=r.frames_over_budget;
  report.cpu_bytes_owned=r.owned;report.memory_budget_bytes=r.limit;
  report.input_events_processed=r.inputs;
  report.audio_frames_mixed=r.audio_mixed;
  report.haptics_emitted=r.haptics_emitted;
  report.scene_revision=r.scene_revision;
  report.thermal_pressure=r.thermal_pressure;
  report.energy_pressure=r.energy_pressure;
  report.action_queue_drops=r.action_drops;
  report.frames_throttled=r.frames_throttled;
  report.gpu_scene_frames=r.gpu_scene_frames;
  report.cpu_raster_frames=r.cpu_raster_frames;
  report.reused_frames=r.reused_frames;
  report.current_render_backend=r.render_backend;
  report.requested_render_backend=r.render_mode;
  report.render_passes=r.render_pass_count;
  report.recovery_completed=r.recovery_completed;
  report.recovery_failed=r.recovery_failed;
  report.last_recovery_ns=r.last_recovery_ns;
  report.experience_abi_minor=r.ee->minor;
  report.bridge_abi_minor=r.tech->minor;
  ple_snapshot experience{};experience.struct_size=sizeof(experience);
  const auto es=r.ee->snapshot(r.experience,&experience);
  if(es!=PLF_OK)return es;
  report.experience_faults=experience.faults;
  for(uint32_t i=0;i<r.max_nodes;++i)if(r.nodes[i].live)++report.node_count;
  for(uint32_t i=0;i<r.max_motions;++i)if(r.motions[i].live)++report.active_motions;
  for(uint32_t i=0;i<r.max_voices;++i)if(r.voices[i].live)++report.active_voices;
  report.pending_notes=r.action_count;
  for(const auto& h:r.haptics)if(h.live)++report.pending_notes;
  if(r.bridge){
    plt_snapshot bridge{};bridge.struct_size=sizeof(bridge);
    const auto bs=r.tech->snapshot(r.bridge,&bridge);
    if(bs!=PLF_OK)return bs;
    report.surface_attached=bridge.surface_attached;
    report.audio_running=bridge.audio_running;
    report.gpu_backend=bridge.gpu_backend;
    report.swapchain_rebuilds=bridge.swapchain_rebuilds;
    report.audio_underruns=bridge.audio_underruns;
    if(r.tech->minor>=3 && r.tech->gpu_timing){
      plt_gpu_timing timing{};timing.struct_size=sizeof(timing);
      if(r.tech->gpu_timing(r.bridge,&timing)==PLF_OK && timing.samples){
        report.gpu_p95_ns=timing.p95_ns;
        report.evidence_mask|=PXC_EVIDENCE_GPU_SAMPLE;
      }
    }
    if(bridge.audio_frames_played)
      report.evidence_mask|=PXC_EVIDENCE_AUDIO_OUTPUT;
#if defined(__ANDROID__)
    if(bridge.gpu_backend==PLT_GPU_VULKAN && bridge.frames_presented>0)
      report.evidence_mask|=PXC_EVIDENCE_DEVICE_RUNTIME;
#endif
  }
  *out=report;
  /* No verdict/PASS is manufactured here. This is a finite, bounded
   * observation report, suitable for a later device qualification harness.
   * An absent sample stays zero with its evidence bit clear. */
  return PLF_OK;
}
plf_status recovery_checkpoint(Runtime& r,uint32_t begin,uint64_t at){
  if(begin>1)return PLF_INVALID_ARGUMENT;
  ple_snapshot snap{};snap.struct_size=sizeof(snap);
  const auto status=r.ee->snapshot(r.experience,&snap);
  if(status!=PLF_OK)return status;
  if(begin){
    if(r.recovery_active || snap.state!=PLE_ACTIVE || !snap.has_surface)
      return PLF_INVALID_STATE;
    r.recovery_active=true;r.recovery_start_ns=at;
    r.recovery_faults_before=snap.faults;
    r.recovery_surface_before=snap.surface_generation;
    return PLF_OK;
  }
  if(!r.recovery_active)return PLF_INVALID_STATE;
  if(at<r.recovery_start_ns)return PLF_INVALID_ARGUMENT;
  if(snap.state!=PLE_ACTIVE || !snap.has_surface ||
     snap.faults<=r.recovery_faults_before ||
     snap.surface_generation<=r.recovery_surface_before){
    ++r.recovery_failed;
    return PLF_INVALID_STATE;
  }
  r.recovery_active=false;
  ++r.recovery_completed;
  r.last_recovery_ns=at-r.recovery_start_ns;
  return PLF_OK;
}
plf_status qualification_evaluate(Runtime& r,
  const pxc_qualification_requirements* req,pxc_qualification_verdict* out){
  constexpr uint32_t allowed=PXC_GATE_FRAME|PXC_GATE_GPU|PXC_GATE_MEMORY|
    PXC_GATE_THERMAL|PXC_GATE_ENERGY|PXC_GATE_RECOVERY|PXC_GATE_AUDIO|
    PXC_GATE_ABI|PXC_GATE_PRESENT;
  if(!req||!out||req->struct_size!=sizeof(*req)||
     out->struct_size!=sizeof(*out) || req->reserved ||
     !req->requested_gates || (req->requested_gates&~allowed) ||
     req->min_frame_samples>PXC_MAX_FRAME_SAMPLES)return PLF_INVALID_ARGUMENT;
  pxc_qualification data{};data.struct_size=sizeof(data);
  const auto status=qualification(r,&data);
  if(status!=PLF_OK)return status;
  pxc_qualification_verdict verdict{};
  verdict.struct_size=sizeof(verdict);
  verdict.observed_samples=data.frame_samples;
  auto check=[&](uint32_t gate,bool observed,bool passed){
    if(!(req->requested_gates&gate))return;
    if(!observed)verdict.unmeasured_gates|=gate;
    else if(passed)verdict.passed_gates|=gate;
    else verdict.failed_gates|=gate;
  };
  const bool frames=data.frame_samples>=std::max(1u,req->min_frame_samples);
  check(PXC_GATE_FRAME,frames,
        data.frame_p95_ns<=req->max_frame_p95_ns &&
        data.frame_p99_ns<=req->max_frame_p99_ns &&
        req->max_frame_p95_ns>0 && req->max_frame_p99_ns>0);
  check(PXC_GATE_GPU,frames && data.gpu_p95_ns>0,
        data.gpu_p95_ns<=req->max_gpu_p95_ns && req->max_gpu_p95_ns>0);
  check(PXC_GATE_MEMORY,true,req->max_cpu_owned_bytes>0 &&
        data.cpu_bytes_owned<=req->max_cpu_owned_bytes &&
        data.cpu_bytes_owned<=data.memory_budget_bytes);
  check(PXC_GATE_THERMAL,frames,
        data.thermal_pressure<=req->max_thermal_pressure);
  check(PXC_GATE_ENERGY,frames,
        data.energy_pressure<=req->max_energy_pressure);
  check(PXC_GATE_RECOVERY,r.recovery_completed>0||r.recovery_failed>0,
        r.recovery_completed>0 && r.recovery_failed==0);
  /* All output streams are accounted for, including those already
   * stopped. A single genuine callback underflow fails the audio gate. */
  check(PXC_GATE_AUDIO,(data.evidence_mask&PXC_EVIDENCE_AUDIO_OUTPUT)!=0,
        data.audio_underruns==0);
  check(PXC_GATE_ABI,true,
        data.experience_abi_minor>=1 && data.bridge_abi_minor>=1);
  check(PXC_GATE_PRESENT,
        (data.evidence_mask&PXC_EVIDENCE_DEVICE_RUNTIME)!=0,
        data.frames_submitted>0 && data.frames_failed==0);
  *out=verdict;
  return PLF_OK; /* verdict may be incomplete/failed: caller inspects masks */
}
} // namespace composition
