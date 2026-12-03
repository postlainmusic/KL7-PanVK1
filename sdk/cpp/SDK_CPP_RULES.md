# C++ SDK rules

- C++20 header-only convenience layer over `foundation/abi/postlain_foundation.h`. Always negotiate and call through the public C ABI.
- No private Foundation implementation imports and no silent sharing of objects across incompatible binary boundaries.
- Context is move-only, owns one opaque context, and cannot be destroyed from inside an active Foundation callback.
- The facade may use C++ exceptions internally, but never forwards them across the C ABI. Keep feature logic in modules, not SDK.
