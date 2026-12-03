#ifndef POSTLAIN_EXPERIENCE_INTERNAL_HPP
#define POSTLAIN_EXPERIENCE_INTERNAL_HPP
#include "experience/postlain_experience.h"

extern "C" {
plf_status pxe_frame_create(uint32_t width, uint32_t height, pxe_frame** out);
void pxe_frame_destroy(pxe_frame* frame);
plf_status pxe_frame_clear(pxe_frame* frame, pxe_color background);
plf_status pxe_frame_add_quad(pxe_frame* frame, const pxe_quad* quad);
plf_status pxe_frame_visit(pxe_frame* frame, pxe_visit_quad visitor, void* user);
plf_status pxe_frame_render_rgba8(pxe_frame* frame, uint8_t* out, size_t stride, size_t capacity);
plf_status pxe_motion_sample(float from, float to, float t, uint32_t curve, float* out);
plf_status pxe_focus_window(uint32_t item_count, uint32_t visible_count,
                            uint32_t previous_start, uint32_t selected, uint32_t* out_start);
}
#endif
