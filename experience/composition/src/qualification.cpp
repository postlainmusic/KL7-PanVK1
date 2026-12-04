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
} // namespace composition
