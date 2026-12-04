# Platform SDK
- `postlain_platform.hpp`: C++20 zero-owning HostView with explicit C ABI operations. The owning application calls checked destroy and retains borrowed userdata.
- Header-only; no third execution core, heap allocation or thread ownership.
