# Platform SDK
- `postlain_platform.hpp`: C++20 zero-owning HostView with explicit C ABI operations. The owning application calls checked destroy and retains borrowed userdata.
- Header-only; no third execution core, heap allocation or thread ownership.

- `postlain_ultimate.hpp`: header-only C++20 zero-owning UltimateView for observing, lifecycle events, admission, managed callback, snapshot and measured execution; explicit checked session destruction stays caller-owned. No additional runtime core.

- `postlain_unified.hpp`: zero-owning UnifiedView forwarding the new C99 Unified Coordinator ABI. Explicit host tick and checked destruction; no silent process, worker or telemetry.
