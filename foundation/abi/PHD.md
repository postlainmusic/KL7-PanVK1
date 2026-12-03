# Foundation ABI map

- `postlain_foundation.h`: C99-compatible, versioned append-only ABI. Frozen 1.0 prefix and 1.1 extension remain layout-compatible; ABI 1.2 appends typed scalar configuration, versioned service leases, cooperative task cancellation and callback quiescence.
- `ABI_RULES.md`: ABI versioning, borrowed lifetime and compatibility rules.

Callers negotiate `plf_get_api(1, minor)` and validate `struct_size`. A v1.0/1.1 view advertises its exact legacy size. Running tasks cannot be forcibly terminated; callback user data remains borrowed.
