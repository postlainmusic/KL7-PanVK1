#include "experience/bridge/src/android_internal.hpp"
#include <aaudio/AAudio.h>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <new>
#include <memory>
#include <algorithm>
/* SPSC ring: producer = EE owner thread, consumer = Android's AAudio
 * callback. No heap, locks, JNI or app callbacks in the real-time thread.
 * Stream always outputs real PCM16 to the OS playback device or fails.
 */
struct plt_android_audio {
  AAudioStream* stream=nullptr;
  std::unique_ptr<int16_t[]> pcm;
  uint32_t capacity=0, channels=0, sample_rate=0;
  std::atomic<uint64_t> head{0},tail{0},played{0},underruns{0};
  std::atomic<bool> closing{false},started{false};
};
namespace {
aaudio_data_callback_result_t on_audio(AAudioStream*,void* user,void* out,int32_t frames) {
  auto* a=static_cast<plt_android_audio*>(user);
  if(!a || !out || frames<0)return AAUDIO_CALLBACK_RESULT_STOP;
  auto* dst=static_cast<int16_t*>(out);
  const uint32_t n=static_cast<uint32_t>(frames);
  if(a->closing.load(std::memory_order_acquire)){
    std::memset(dst,0,static_cast<size_t>(n)*a->channels*sizeof(int16_t));
    return AAUDIO_CALLBACK_RESULT_STOP;
  }
  const uint64_t head=a->head.load(std::memory_order_relaxed);
  const uint64_t tail=a->tail.load(std::memory_order_acquire);
  const uint32_t available=static_cast<uint32_t>(std::min<uint64_t>(tail-head,n));
  /* Two contiguous copies instead of one memcpy per audio frame; no
   * allocation, mutex, JNI or expensive division inside the callback. */
  if(available) {
    const uint32_t index=static_cast<uint32_t>(head%a->capacity);
    const uint32_t first=std::min(available,a->capacity-index);
    std::memcpy(dst,a->pcm.get()+static_cast<size_t>(index)*a->channels,
                static_cast<size_t>(first)*a->channels*sizeof(int16_t));
    if(first<available)std::memcpy(dst+static_cast<size_t>(first)*a->channels,
      a->pcm.get(),static_cast<size_t>(available-first)*a->channels*sizeof(int16_t));
  }
  if(available<n) {
    std::memset(dst+available*a->channels,0,(n-available)*a->channels*sizeof(int16_t));
    a->underruns.fetch_add(1,std::memory_order_relaxed);
  }
  a->head.store(head+available,std::memory_order_release);
  a->played.fetch_add(available,std::memory_order_relaxed);
  return a->closing.load(std::memory_order_relaxed)?
         AAUDIO_CALLBACK_RESULT_STOP:AAUDIO_CALLBACK_RESULT_CONTINUE;
}
}
plf_status plt_android_audio_start(const plt_audio_config* cfg,plt_android_audio** out) {
  if(!cfg || !out)return PLF_INVALID_ARGUMENT;
  *out=nullptr;
  auto* a=new(std::nothrow) plt_android_audio;
  if(!a)return PLF_OUT_OF_MEMORY;
  a->capacity=cfg->ring_frames;a->channels=cfg->channels;a->sample_rate=cfg->sample_rate;
  a->pcm.reset(new(std::nothrow) int16_t[
      static_cast<size_t>(a->capacity)*a->channels]{});
  if(!a->pcm){delete a;return PLF_OUT_OF_MEMORY;}
  AAudioStreamBuilder* builder=nullptr;
  if(AAudio_createStreamBuilder(&builder)!=AAUDIO_OK || !builder){
    delete a;return PLF_NOT_FOUND;
  }
  AAudioStreamBuilder_setDirection(builder,AAUDIO_DIRECTION_OUTPUT);
  AAudioStreamBuilder_setFormat(builder,AAUDIO_FORMAT_PCM_I16);
  AAudioStreamBuilder_setChannelCount(builder,static_cast<int32_t>(cfg->channels));
  AAudioStreamBuilder_setSampleRate(builder,static_cast<int32_t>(cfg->sample_rate));
  AAudioStreamBuilder_setPerformanceMode(builder,AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
  AAudioStreamBuilder_setSharingMode(builder,AAUDIO_SHARING_MODE_SHARED);
  AAudioStreamBuilder_setDataCallback(builder,on_audio,a);
  const auto opened=AAudioStreamBuilder_openStream(builder,&a->stream);
  AAudioStreamBuilder_delete(builder);
  if(opened!=AAUDIO_OK || !a->stream){delete a;return PLF_NOT_FOUND;}
  const int32_t rate=AAudioStream_getSampleRate(a->stream);
  const int32_t channels=AAudioStream_getChannelCount(a->stream);
  if(rate!=static_cast<int32_t>(cfg->sample_rate) ||
     channels!=static_cast<int32_t>(cfg->channels)){
    AAudioStream_close(a->stream);delete a;return PLF_INCOMPATIBLE_SCHEMA;
  }
  /* Opening is not starting: start only when producer has prefilled the
   * ring, preventing the OS callback consuming initial empty frames. */
  *out=a;return PLF_OK;
}
plf_status plt_android_audio_write(plt_android_audio* a,const int16_t* data,uint32_t frames) {
  if(!a || !data || !frames)return PLF_INVALID_ARGUMENT;
  if(a->closing.load(std::memory_order_acquire))return PLF_SHUTTING_DOWN;
  if(frames>a->capacity)return PLF_QUEUE_FULL;
  const uint64_t tail=a->tail.load(std::memory_order_relaxed);
  const uint64_t head=a->head.load(std::memory_order_acquire);
  if(tail-head>a->capacity || frames>a->capacity-(tail-head))return PLF_QUEUE_FULL;
  const uint32_t index=static_cast<uint32_t>(tail%a->capacity);
  const uint32_t first=std::min(frames,a->capacity-index);
  std::memcpy(a->pcm.get()+static_cast<size_t>(index)*a->channels,
              data,static_cast<size_t>(first)*a->channels*sizeof(int16_t));
  if(first<frames)std::memcpy(a->pcm.get(),
    data+static_cast<size_t>(first)*a->channels,
    static_cast<size_t>(frames-first)*a->channels*sizeof(int16_t));
  a->tail.store(tail+frames,std::memory_order_release);
  if(!a->started.load(std::memory_order_acquire)){
    /* Prime ~half the owned ring so the first callback has scheduling
     * headroom; the producer must maintain a high watermark thereafter. */
    const uint32_t prime=std::max<uint32_t>(256u,a->capacity/2u);
    if(tail+frames-head>=prime){
      const auto started=AAudioStream_requestStart(a->stream);
      if(started!=AAUDIO_OK)return PLF_INVALID_STATE;
      a->started.store(true,std::memory_order_release);
    }
  }
  return PLF_OK;
}
void plt_android_audio_stop(plt_android_audio* a,plt_snapshot* final){
  if(!a)return;
  a->closing.store(true,std::memory_order_release);
  if(a->stream){
    AAudioStream_requestStop(a->stream);
    AAudioStream_close(a->stream);
    a->stream=nullptr; /* callback shutdown synchronized by AAudio close */
  }
  if(final){
    final->audio_running=0;
    final->audio_frames_queued=a->tail.load(std::memory_order_acquire);
    final->audio_frames_played=a->played.load(std::memory_order_acquire);
    final->audio_underruns=a->underruns.load(std::memory_order_acquire);
  }
  delete a;
}
void plt_android_audio_observe(plt_android_audio* a,plt_snapshot* out) {
  if(!a || !out)return;
  out->audio_running=!a->closing.load(std::memory_order_acquire)?1:0;
  out->audio_sample_rate=a->sample_rate;
  out->audio_channels=a->channels;
  out->audio_frames_queued=a->tail.load(std::memory_order_acquire);
  out->audio_frames_played=a->played.load(std::memory_order_acquire);
  out->audio_underruns=a->underruns.load(std::memory_order_acquire);
}
