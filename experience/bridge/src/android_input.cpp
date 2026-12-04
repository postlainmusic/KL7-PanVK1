#include "experience/bridge/src/android_internal.hpp"
#include <android/input.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <limits>
/* NativeActivity AInputEvent adapter: synchronous owner-thread translation.
 * Caller owns finishEvent and lifetime. No reflection, keyboard injection,
 * capture, accessibility permission or hidden input listener.
 */
namespace {
int32_t quantize(float value,float multiplier) {
  const double scaled=static_cast<double>(value)*multiplier;
  return static_cast<int32_t>(std::clamp(scaled,
      static_cast<double>(INT32_MIN),static_cast<double>(INT32_MAX)));
}
int64_t pack(int32_t x,int32_t y) {
  const uint64_t value=(static_cast<uint64_t>(static_cast<uint32_t>(x))<<32)|
                       static_cast<uint32_t>(y);
  return static_cast<int64_t>(value);
}
bool source_is(int32_t source,int32_t category){
  return (source&category)==category;
}
}
plf_status plt_android_translate_input(const void* raw,uint64_t generation,ple_event* out) {
  if(!raw || !out || !generation)return PLF_INVALID_ARGUMENT;
  auto* event=static_cast<const AInputEvent*>(raw);
  const int32_t type=AInputEvent_getType(event);
  const int32_t source=AInputEvent_getSource(event);
  ple_event translated{};
  translated.struct_size=sizeof(translated);
  translated.surface_generation=generation;
  if(type==AINPUT_EVENT_TYPE_KEY){
    const int64_t time=AKeyEvent_getEventTime(event);
    if(time<0)return PLF_INVALID_ARGUMENT;
    translated.timestamp_ns=static_cast<uint64_t>(time);
    const int32_t code=AKeyEvent_getKeyCode(event);
    if(code<0)return PLF_INVALID_ARGUMENT;
    translated.code=static_cast<uint32_t>(code);
    translated.kind=source_is(source,AINPUT_SOURCE_GAMEPAD) ||
                    source_is(source,AINPUT_SOURCE_JOYSTICK) ||
                    source_is(source,AINPUT_SOURCE_DPAD)?
                    PLE_EVENT_GAMEPAD:PLE_EVENT_KEY;
    translated.value=AKeyEvent_getAction(event);
  }else if(type==AINPUT_EVENT_TYPE_MOTION){
    const int64_t time=AMotionEvent_getEventTime(event);
    if(time<0 || AMotionEvent_getPointerCount(event)==0)return PLF_INVALID_ARGUMENT;
    translated.timestamp_ns=static_cast<uint64_t>(time);
    translated.code=static_cast<uint32_t>(AMotionEvent_getAction(event));
    const bool controller=source_is(source,AINPUT_SOURCE_JOYSTICK) ||
                          source_is(source,AINPUT_SOURCE_GAMEPAD);
    translated.kind=controller?PLE_EVENT_GAMEPAD:PLE_EVENT_POINTER;
    const float x=controller?AMotionEvent_getAxisValue(event,AMOTION_EVENT_AXIS_X,0):
                             AMotionEvent_getX(event,0);
    const float y=controller?AMotionEvent_getAxisValue(event,AMOTION_EVENT_AXIS_Y,0):
                             AMotionEvent_getY(event,0);
    if(!std::isfinite(x)||!std::isfinite(y))return PLF_INVALID_ARGUMENT;
    translated.value=pack(quantize(x,controller?32767.f:1000.f),
                          quantize(y,controller?32767.f:1000.f));
  }else return PLF_NOT_FOUND;
  *out=translated;return PLF_OK;
}
