#include "experience/internal.hpp"
#include <algorithm>
extern "C" plf_status pxe_focus_window(uint32_t item_count, uint32_t visible_count,
                                         uint32_t previous_start, uint32_t selected, uint32_t* out_start) {
    if (!out_start || visible_count == 0 || item_count == 0 || selected >= item_count)
        return PLF_INVALID_ARGUMENT;
    const uint32_t extent = std::min(item_count, visible_count);
    const uint32_t max_start = item_count - extent;
    uint32_t start = std::min(previous_start, max_start);
    if (selected < start) start = selected;
    else if (selected - start >= extent) start = selected - extent + 1U;
    *out_start = start;
    return PLF_OK;
}
