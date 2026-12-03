#ifndef POSTLAIN_ANDROID_GLES2_H
#define POSTLAIN_ANDROID_GLES2_H
#include "experience/postlain_experience.h"
#ifdef __cplusplus
extern "C" {
#endif
/* Requires a valid GLES2 context bound on the calling GL thread. */
plf_status postlain_gles2_reset(void);
void postlain_gles2_shutdown(void);
plf_status postlain_gles2_draw(const pxe_api_v1* api, pxe_frame* frame, uint32_t width, uint32_t height);
#ifdef __cplusplus
}
#endif
#endif
