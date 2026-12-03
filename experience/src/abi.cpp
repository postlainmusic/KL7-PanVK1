#include "experience/internal.hpp"
namespace {
const pxe_api_v1 API {
    static_cast<uint32_t>(sizeof(pxe_api_v1)), PXE_ABI_MAJOR, PXE_ABI_MINOR,
    pxe_frame_create, pxe_frame_destroy, pxe_frame_clear, pxe_frame_add_quad,
    pxe_frame_visit, pxe_frame_render_rgba8, pxe_motion_sample, pxe_focus_window
};
}
extern "C" PLF_PUBLIC const pxe_api_v1* pxe_get_api(uint32_t major, uint32_t minimum_minor) {
    return major == PXE_ABI_MAJOR && minimum_minor <= PXE_ABI_MINOR ? &API : nullptr;
}
