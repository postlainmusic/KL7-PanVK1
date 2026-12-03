#include "experience/internal.hpp"

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <exception>
#include <limits>
#include <new>
#include <vector>

struct pxe_frame {
    uint32_t width, height;
    pxe_color background {0.0F, 0.0F, 0.0F, 1.0F};
    std::vector<pxe_quad> quads;
    bool visiting = false;
};
namespace {
bool color_ok(pxe_color c) noexcept {
    return std::isfinite(c.r) && std::isfinite(c.g) && std::isfinite(c.b) && std::isfinite(c.a) &&
           c.r >= 0.0F && c.r <= 1.0F && c.g >= 0.0F && c.g <= 1.0F &&
           c.b >= 0.0F && c.b <= 1.0F && c.a >= 0.0F && c.a <= 1.0F;
}
uint8_t byte(float v) noexcept {
    return static_cast<uint8_t>(std::clamp(v, 0.0F, 1.0F) * 255.0F + 0.5F);
}
pxe_color interpolate(pxe_color a, pxe_color b, float f) noexcept {
    return {a.r + (b.r-a.r)*f, a.g + (b.g-a.g)*f,
            a.b + (b.b-a.b)*f, a.a + (b.a-a.a)*f};
}
void overlay(uint8_t* dst, pxe_color foreground) noexcept {
    const float alpha = foreground.a;
    const float inv = 1.0F-alpha;
    dst[0] = byte(foreground.r*alpha + (static_cast<float>(dst[0])/255.0F)*inv);
    dst[1] = byte(foreground.g*alpha + (static_cast<float>(dst[1])/255.0F)*inv);
    dst[2] = byte(foreground.b*alpha + (static_cast<float>(dst[2])/255.0F)*inv);
    dst[3] = 255;
}
std::vector<size_t> ordered(const pxe_frame& frame) {
    std::vector<size_t> indices;
    indices.reserve(frame.quads.size());
    for (size_t i=0;i<frame.quads.size();++i) indices.push_back(i);
    std::stable_sort(indices.begin(), indices.end(), [&](size_t a, size_t b) {
        return frame.quads[a].layer < frame.quads[b].layer;
    });
    return indices;
}
struct VisitGuard {
    pxe_frame* frame;
    ~VisitGuard() { frame->visiting = false; }
};
}
extern "C" plf_status pxe_frame_create(uint32_t width, uint32_t height, pxe_frame** out) {
    if (!out) return PLF_INVALID_ARGUMENT;
    *out = nullptr;
    if (width == 0 || height == 0 || static_cast<uint64_t>(width)*height > SIZE_MAX/4U)
        return PLF_INVALID_ARGUMENT;
    try {
        auto* frame = new pxe_frame;
        frame->width = width; frame->height = height;
        *out = frame;
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
      catch (...) { return PLF_INTERNAL_ERROR; }
}
extern "C" void pxe_frame_destroy(pxe_frame* frame) {
    // As with Foundation, caller must not destroy a frame inside an active callback.
    if (!frame) return;
    if (frame->visiting) std::terminate();
    delete frame;
}
extern "C" plf_status pxe_frame_clear(pxe_frame* frame, pxe_color background) {
    if (!frame || frame->visiting || !color_ok(background) || background.a != 1.0F)
        return PLF_INVALID_ARGUMENT;
    frame->quads.clear();
    frame->background = background;
    return PLF_OK;
}
extern "C" plf_status pxe_frame_add_quad(pxe_frame* frame, const pxe_quad* quad) {
    if (!frame || !quad || frame->visiting || !std::isfinite(quad->x) ||
        !std::isfinite(quad->y) || !std::isfinite(quad->width) || !std::isfinite(quad->height) ||
        !(quad->width > 0.0F) || !(quad->height > 0.0F) ||
        !std::isfinite(quad->x+quad->width) || !std::isfinite(quad->y+quad->height) ||
        !color_ok(quad->left) || !color_ok(quad->right)) return PLF_INVALID_ARGUMENT;
    try { frame->quads.push_back(*quad); return PLF_OK; }
    catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
extern "C" plf_status pxe_frame_visit(pxe_frame* frame, pxe_visit_quad visitor, void* user) {
    if (!frame || !visitor || frame->visiting) return PLF_INVALID_ARGUMENT;
    frame->visiting = true;
    VisitGuard guard{frame};
    try {
        const auto indices=ordered(*frame);
        for (size_t i : indices) {
            const plf_status status = visitor(user, &frame->quads[i]);
            if (status != PLF_OK) return status;
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
extern "C" plf_status pxe_frame_render_rgba8(pxe_frame* frame, uint8_t* out, size_t stride, size_t capacity) {
    if (!frame || !out || frame->visiting) return PLF_INVALID_ARGUMENT;
    const size_t row_bytes = static_cast<size_t>(frame->width)*4U;
    if (row_bytes / 4U != frame->width || stride < row_bytes ||
        static_cast<size_t>(frame->height-1) > (SIZE_MAX-row_bytes)/stride ||
        capacity < (static_cast<size_t>(frame->height)-1U)*stride + row_bytes)
        return PLF_BUFFER_TOO_SMALL;
    frame->visiting = true;
    VisitGuard guard{frame};
    try {
        for (uint32_t y=0; y<frame->height; ++y) {
            uint8_t* row=out+static_cast<size_t>(y)*stride;
            for (uint32_t x=0; x<frame->width; ++x) {
                uint8_t* dst=row+static_cast<size_t>(x)*4;
                dst[0]=byte(frame->background.r); dst[1]=byte(frame->background.g);
                dst[2]=byte(frame->background.b); dst[3]=255;
            }
        }
        const auto indices=ordered(*frame);
        for (size_t i: indices) {
            const auto& q=frame->quads[i];
            const uint32_t xmin=static_cast<uint32_t>(std::clamp(std::ceil(static_cast<double>(q.x)-0.5), 0.0, static_cast<double>(frame->width)));
            const uint32_t xmax=static_cast<uint32_t>(std::clamp(std::ceil(static_cast<double>(q.x)+q.width-0.5), 0.0, static_cast<double>(frame->width)));
            const uint32_t ymin=static_cast<uint32_t>(std::clamp(std::ceil(static_cast<double>(q.y)-0.5), 0.0, static_cast<double>(frame->height)));
            const uint32_t ymax=static_cast<uint32_t>(std::clamp(std::ceil(static_cast<double>(q.y)+q.height-0.5), 0.0, static_cast<double>(frame->height)));
            for (uint32_t y=ymin;y<ymax;++y) {
                uint8_t* row=out+static_cast<size_t>(y)*stride;
                for (uint32_t x=xmin;x<xmax;++x) {
                    const float t=std::clamp((static_cast<float>(x)+0.5F-q.x)/q.width,0.0F,1.0F);
                    overlay(row+static_cast<size_t>(x)*4, interpolate(q.left,q.right,t));
                }
            }
        }
        return PLF_OK;
    } catch (const std::bad_alloc&) { return PLF_OUT_OF_MEMORY; }
    catch (...) { return PLF_INTERNAL_ERROR; }
}
