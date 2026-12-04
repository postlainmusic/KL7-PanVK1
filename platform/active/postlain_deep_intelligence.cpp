#include "platform/active/postlain_active_intelligence.h"
#include <cstdint>
#include <limits>

extern "C" plf_status plp_owned_memory_change(plp_owned_memory* state,
                                                 uint64_t bytes, uint32_t allocating) {
    if (!state || state->struct_size!=sizeof(*state) ||
        state->reserved || allocating>1 || !bytes)
        return PLF_INVALID_ARGUMENT;
    if ((allocating && (state->live_bytes>UINT64_MAX-bytes ||
                        state->successful_allocations==UINT64_MAX)) ||
        (!allocating && (bytes>state->live_bytes ||
                         state->successful_frees==UINT64_MAX)))
        return PLF_INVALID_STATE;
    plp_owned_memory next=*state;
    if (allocating) {
        next.live_bytes+=bytes;
        if(next.live_bytes>next.peak_bytes) next.peak_bytes=next.live_bytes;
        ++next.successful_allocations;
    } else {
        next.live_bytes-=bytes;
        ++next.successful_frees;
    }
    *state=next;
    return PLF_OK;
}

extern "C" plf_status plp_io_compute(uint64_t bytes, uint64_t elapsed_ns,
                                       plp_io_window* out) {
    if(!out || out->struct_size!=sizeof(*out) || !elapsed_ns)
        return PLF_INVALID_ARGUMENT;
    plp_io_window value{};
    value.struct_size=sizeof(value);
    value.valid=1;
    value.bytes_completed=bytes;
    value.elapsed_ns=elapsed_ns;
    // Quotient and remainder prevent overflow of bytes * 1e9.
    const uint64_t secs=bytes/elapsed_ns, remainder=bytes%elapsed_ns;
    const uint64_t rate_base=secs>UINT64_MAX/1000000000ULL ?
                             UINT64_MAX : secs*1000000000ULL;
    uint64_t fraction=0;
    // Fixed-point staged quotient: bytes/s remains an explicitly estimated rate.
    const long double scaled=static_cast<long double>(remainder)*1000000000.0L/
                             static_cast<long double>(elapsed_ns);
    fraction=scaled>=static_cast<long double>(UINT64_MAX)?UINT64_MAX:
             static_cast<uint64_t>(scaled);
    value.bytes_per_second=UINT64_MAX-rate_base < fraction ?
                           UINT64_MAX : rate_base+fraction;
    *out=value;
    return PLF_OK;
}
