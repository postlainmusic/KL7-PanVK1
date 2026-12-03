#include "experience/internal.hpp"
#include <algorithm>
#include <cmath>
extern "C" plf_status pxe_motion_sample(float from, float to, float t, uint32_t curve, float* out) {
    if (!out || !std::isfinite(from) || !std::isfinite(to) || !std::isfinite(t) ||
        curve > PXE_MOTION_EASE_OUT_CUBIC) return PLF_INVALID_ARGUMENT;
    const float u = std::clamp(t, 0.0F, 1.0F);
    float eased = u;
    if (curve == PXE_MOTION_SMOOTHSTEP) eased = u * u * (3.0F - 2.0F * u);
    if (curve == PXE_MOTION_EASE_OUT_CUBIC) {
        const float rest = 1.0F - u;
        eased = 1.0F - rest * rest * rest;
    }
    const float value = (1.0F - eased) * from + eased * to;
    if (!std::isfinite(value)) return PLF_INVALID_ARGUMENT;
    *out = value;
    return PLF_OK;
}
