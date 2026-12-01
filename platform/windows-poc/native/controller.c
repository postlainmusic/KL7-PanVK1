#include <windows.h>
#include <xinput.h>
#include <jni.h>

JNIEXPORT jint JNICALL Java_com_postlain_windows_WindowsController_buttons(JNIEnv *env, jclass type) {
    XINPUT_STATE state;
    for (DWORD slot = 0; slot < XUSER_MAX_COUNT; ++slot) {
        if (XInputGetState(slot, &state) == ERROR_SUCCESS) {
            jint buttons=state.Gamepad.wButtons | 0x40000000;
            if(state.Gamepad.sThumbLX>18000)buttons|=8;
            if(state.Gamepad.sThumbLX<-18000)buttons|=4;
            if(state.Gamepad.sThumbLY>18000)buttons|=1;
            if(state.Gamepad.sThumbLY<-18000)buttons|=2;
            return buttons;
        }
    }
    return 0;
}
