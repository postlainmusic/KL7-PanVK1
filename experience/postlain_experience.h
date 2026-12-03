#ifndef POSTLAIN_EXPERIENCE_H
#define POSTLAIN_EXPERIENCE_H

/* Platform-neutral C99 drawing/interaction contract.
 * Rendering is a software reference and ordered command stream, not a GPU backend.
 * Caller owns each frame and output memory. Frames are NOT thread-safe.
 */
#include "foundation/abi/postlain_foundation.h"
#ifdef __cplusplus
extern "C" {
#endif

enum { PXE_ABI_MAJOR = 1, PXE_ABI_MINOR = 0 };
typedef struct pxe_frame pxe_frame;
typedef struct pxe_color { float r, g, b, a; } pxe_color;
typedef struct pxe_quad {
    float x, y, width, height; /* pixels; clipped to frame */
    pxe_color left, right;    /* horizontal color interpolation */
    int32_t layer;            /* ascending layers; stable insertion order on ties */
} pxe_quad;
typedef plf_status (*pxe_visit_quad)(void* user, const pxe_quad* quad);
enum { PXE_MOTION_LINEAR = 0, PXE_MOTION_SMOOTHSTEP = 1, PXE_MOTION_EASE_OUT_CUBIC = 2 };

typedef struct pxe_api_v1 {
    uint32_t struct_size, major, minor;
    plf_status (*frame_create)(uint32_t width, uint32_t height, pxe_frame** out);
    void (*frame_destroy)(pxe_frame* frame);
    plf_status (*frame_clear)(pxe_frame* frame, pxe_color background);
    plf_status (*frame_add_quad)(pxe_frame* frame, const pxe_quad* quad);
    plf_status (*frame_visit)(pxe_frame* frame, pxe_visit_quad visitor, void* user);
    /* RGBA8, row-major, straight-alpha composited over opaque background. */
    plf_status (*frame_render_rgba8)(pxe_frame* frame, uint8_t* out, size_t stride, size_t capacity);
    plf_status (*motion_sample)(float from, float to, float t, uint32_t curve, float* out);
    /* Keeps selected item in visible window, only scrolling at its edges. */
    plf_status (*focus_window)(uint32_t item_count, uint32_t visible_count,
                               uint32_t previous_start, uint32_t selected, uint32_t* out_start);
} pxe_api_v1;

/* Function table negotiation rejects incompatible major/newer minor. */
PLF_PUBLIC const pxe_api_v1* pxe_get_api(uint32_t major, uint32_t minimum_minor);

#ifdef __cplusplus
}
#endif
#endif
