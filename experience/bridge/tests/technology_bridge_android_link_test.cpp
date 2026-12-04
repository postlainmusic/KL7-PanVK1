/* Android NDK link canary, not a device execution test.
 * Resolves actual Vulkan/AAudio/Input native backend objects and dependencies
 * into an executable. Called only if deployed on an Android device.
 */
#include "experience/bridge/abi/postlain_technology_bridge.h"
#include "experience/bridge/src/android_internal.hpp"
#include <cstdio>
int main(){
  const plt_api_v1* api=plt_get_api(1,0);
  if(!api || api->struct_size<sizeof(plt_api_v1))return 1;
  volatile auto gpu_create=&plt_android_gpu_create;
  volatile auto gpu_present=&plt_android_gpu_present;
  volatile auto gpu_destroy=&plt_android_gpu_destroy;
  volatile auto audio_start=&plt_android_audio_start;
  volatile auto audio_write=&plt_android_audio_write;
  volatile auto audio_stop=&plt_android_audio_stop;
  volatile auto native_input=&plt_android_translate_input;
  (void)gpu_create;(void)gpu_present;(void)gpu_destroy;
  (void)audio_start;(void)audio_write;(void)audio_stop;(void)native_input;
  std::puts("Native Android technology bridge linked; device runtime not tested");
  return 0;
}
