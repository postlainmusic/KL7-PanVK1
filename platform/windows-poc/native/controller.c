#include <windows.h>
#include <xinput.h>
#include <jni.h>

JNIEXPORT jint JNICALL Java_com_postlain_windows_WindowsController_buttons(JNIEnv *env, jclass type) {
    XINPUT_STATE state;
    for (DWORD slot = 0; slot < XUSER_MAX_COUNT; ++slot) {
        if (XInputGetState(slot, &state) == ERROR_SUCCESS) return state.Gamepad.wButtons;
    }
    return 0;
}
