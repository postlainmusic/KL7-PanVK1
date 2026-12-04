# Foundation ABI boundary rules

- Keep C99-compatible declarations, opaque handles, fixed-width status codes, explicit version/struct-size negotiation and native pointer-size assumptions.
- Append compatible fields to the ABI table only with explicit minor-version compatibility policy; breaking layouts or lifetimes require a new major interface and migration plan.
- No standard C++ types, exceptions, allocator mismatch or borrowed pointer persistence across calls.
- Every callback's user pointer and every borrowed registry pointer must outlive any in-flight calls. Callers synchronize context destruction themselves; context destruction from callbacks is unsupported.
- No promises of platform binary parity without testing the relevant architecture/toolchain.
