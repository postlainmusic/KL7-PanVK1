# Foundation ABI map

- `postlain_foundation.h`: C99-compatible, versioned append-only ABI with exact frozen 1.0, 1.1, 1.2 views. ABI 1.3 appends configured worker counts/capacities, priority task, timed waits, runtime stats.
- `ABI_RULES.md`: version and borrowed lifetime safeguards.

All C callers must negotiate `plf_get_api` and check `struct_size`; device/toolchain binary parity is not assumed.

- ABI 1.4: opt-in `plf_runtime_policy` (worker/queue ceilings, adaptive idle range, priority fairness) and query-only `plf_runtime_metrics`. ABI 1.0–1.3 view sizes remain frozen.

- ABI1.4 `flags=PLF_RUNTIME_METRICS_ENABLE` opts into per-task counters; without it only explicit runtime snapshots are available.

- ABI1.5 appends portable lifecycle phases and explicit trim flags; older 1.0–1.4 negotiated table pointers remain null beyond negotiated prefix.

- ABI1.6 appends caller-owned single-thread scratch arena creation/allocation/reset/stats/destroy (power-of-two alignment up to 4096, no implicit growth). ABI1.5 view is frozen.
