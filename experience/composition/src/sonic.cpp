#include "experience/composition/src/composition_internal.hpp"
#include <numbers>
namespace composition {
namespace {
double triangle(double phase) {
  const double fraction=phase-std::floor(phase);
  return 4.0*std::fabs(fraction-0.5)-1.0;
}
double noise(uint64_t seed) {
  seed^=seed>>30;seed*=0xbf58476d1ce4e5b9ull;
  seed^=seed>>27;seed*=0x94d049bb133111ebull;
  seed^=seed>>31;
  return static_cast<double>(seed&0xffffffu)/8388607.5-1.0;
}
double wave(uint32_t type,double phase,uint64_t sample) {
  if(type==PXC_WAVE_SINE)return std::sin(phase*2.0*std::numbers::pi);
  if(type==PXC_WAVE_TRIANGLE)return triangle(phase);
  return noise(sample);
}
}
plf_status sonic_play(Runtime& r,pxc_sonic_cue* cue){
  if(!cue||cue->struct_size!=sizeof(*cue)||cue->reserved||
     cue->waveform<PXC_WAVE_SINE||cue->waveform>PXC_WAVE_NOISE||
     cue->duration_ms==0||cue->duration_ms>5000||
     !finite(cue->frequency_hz)||cue->frequency_hz<20.f||
     cue->frequency_hz>std::min(20000.f,static_cast<float>(r.sample_rate)*0.49f)||
     !finite(cue->gain)||cue->gain<0||cue->gain>1||
     !finite(cue->pan)||cue->pan<-1||cue->pan>1||
     !finite(cue->attack_ms)||!finite(cue->release_ms)||
     cue->attack_ms<0||cue->release_ms<0||
     cue->attack_ms+cue->release_ms>cue->duration_ms)
    return PLF_INVALID_ARGUMENT;
  if(!r.prefs.sound_enabled)return PLF_INVALID_STATE;
  if(r.next_voice==UINT64_MAX)return PLF_INVALID_STATE;
  for(uint32_t i=0;i<r.max_voices;++i)if(!r.voices[i].live){
    auto& voice=r.voices[i];
    voice={};voice.live=true;voice.id=++r.next_voice;
    voice.config=*cue;
    voice.config.id=voice.id;
    if(!voice.config.start_ns)voice.config.start_ns=r.now_ns;
    cue->id=voice.id;return PLF_OK;
  }
  return PLF_QUEUE_FULL;
}
plf_status sonic_mix(Runtime& r,int16_t* out,uint32_t frames,uint64_t start_ns){
  if(!out||!frames||frames>2048 ||
     start_ns>UINT64_MAX-static_cast<uint64_t>(frames)*1000000000ull/r.sample_rate)
    return PLF_INVALID_ARGUMENT;
  /* Output uses interleaved signed PCM16 stereo. Clock is absolute monotonic
   * host time: cues scheduled in the future emit silence until start_ns. */
  for(uint32_t i=0;i<frames;++i){
    const uint64_t at=start_ns+
      (static_cast<uint64_t>(i)*1000000000ull)/r.sample_rate;
    double left=0,right=0;
    for(uint32_t j=0;j<r.max_voices;++j){
      auto& v=r.voices[j];
      if(!v.live)continue;
      const uint64_t duration_ns=
        static_cast<uint64_t>(v.config.duration_ms)*1000000ull;
      if(v.config.start_ns>UINT64_MAX-duration_ns){
        v.live=false;continue;
      }
      const uint64_t end=v.config.start_ns+duration_ns;
      if(at>=end){v.live=false;continue;}
      if(at<v.config.start_ns)continue;
      const double elapsed=static_cast<double>(at-v.config.start_ns)/1000000.0;
      double gain=v.config.gain;
      if(v.config.attack_ms>0)
        gain*=std::min(1.0,elapsed/v.config.attack_ms);
      if(v.config.release_ms>0)
        gain*=std::min(1.0,(v.config.duration_ms-elapsed)/v.config.release_ms);
      if(!r.prefs.sound_enabled)gain=0;
      const double seconds=static_cast<double>(at-v.config.start_ns)/1e9;
      const double position=seconds*v.config.frequency_hz;
      const double sample=wave(v.config.waveform,position,
        static_cast<uint64_t>(at-v.config.start_ns)*v.id);
      const double pan=static_cast<double>(v.config.pan);
      left+=sample*gain*std::sqrt((1.0-pan)*0.5);
      right+=sample*gain*std::sqrt((1.0+pan)*0.5);
    }
    out[2*i]=static_cast<int16_t>(
      std::clamp(left,-1.0,1.0)*32767.0);
    out[2*i+1]=static_cast<int16_t>(
      std::clamp(right,-1.0,1.0)*32767.0);
  }
  r.audio_mixed+=frames;return PLF_OK;
}
plf_status sonic_submit(Runtime& r,uint32_t frames,uint64_t at){
  if(!r.bridge)return PLF_NOT_FOUND;
  if(!frames||frames>2048)return PLF_INVALID_ARGUMENT;
  plt_snapshot state{};state.struct_size=sizeof(state);
  const auto status=r.tech->snapshot(r.bridge,&state);
  if(status!=PLF_OK)return status;
  if(!state.audio_running)return PLF_INVALID_STATE;
  if(state.audio_channels!=2 || state.audio_sample_rate!=r.sample_rate)
    return PLF_INCOMPATIBLE_SERVICE;
  /* A monotonic PCM sample cursor is essential: caller wake-up jitter must
   * never turn into oscillator jumps or cue scheduling drift. The caller's
   * timestamp anchors the first chunk of a stream; future chunks advance
   * by exactly frame count / sample rate, independent of scheduling. */
  if(state.audio_frames_queued<r.audio_observed_queued || !r.audio_clock_ns){
    r.audio_clock_ns=at;
    r.audio_clock_frames=0;
  }
  const uint64_t offset=(r.audio_clock_frames*1000000000ull)/r.sample_rate;
  if(r.audio_clock_ns>UINT64_MAX-offset)return PLF_INVALID_ARGUMENT;
  const uint64_t start=r.audio_clock_ns+offset;
  const auto mixed=sonic_mix(r,r.audio_scratch.get(),frames,start);
  if(mixed!=PLF_OK)return mixed;
  const auto written=r.tech->audio_write(r.bridge,r.audio_scratch.get(),frames);
  if(written==PLF_OK){
    r.audio_clock_frames+=frames;
    r.audio_observed_queued=state.audio_frames_queued+frames;
  }
  return written;
}
plf_status haptic_schedule(Runtime& r,const pxc_haptic_cue* cue){
  if(!cue||cue->struct_size!=sizeof(*cue) ||
     cue->duration_ms<1||cue->duration_ms>2000||
     cue->strength_per_mille>1000 || cue->effect>65535u)
    return PLF_INVALID_ARGUMENT;
  if(!r.prefs.haptic_enabled)return PLF_INVALID_STATE;
  for(auto& h:r.haptics)if(!h.live){
    h.live=true;h.desc=*cue;return PLF_OK;
  }
  return PLF_QUEUE_FULL;
}
plf_status haptic_flush(Runtime& r,uint64_t now,pxc_haptic_output callback,void* user){
  if(!callback)return PLF_INVALID_ARGUMENT;
  for(auto& h:r.haptics){
    if(!h.live||h.desc.when_ns>now)continue;
    h.live=false;
    if(r.prefs.haptic_enabled){
      /* The host supplies an OS-permitted vibrator adapter. The engine never
       * claims a device vibration happened until this callback is invoked. */
      callback(user,h.desc.effect,h.desc.duration_ms,h.desc.strength_per_mille);
      ++r.haptics_emitted;
    }
  }
  return PLF_OK;
}
} // namespace composition
