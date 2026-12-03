# Foundation ABI map

- `postlain_foundation.h`: C99-compatible, versioned append-only ABI with exact frozen 1.0, 1.1, 1.2 views. ABI 1.3 appends configured worker counts/capacities, priority task, timed waits, runtime stats.
- `ABI_RULES.md`: version and borrowed lifetime safeguards.

All C callers must negotiate `plf_get_api` and check `struct_size`; device/toolchain binary parity is not assumed.
