# Foundation Core map

- `CMakeLists.txt`: one portable C++20 static library `postlain_foundation` and nine optional native Foundation CTest executables.
- `abi/postlain_foundation.h`: append-only C99 table, frozen negotiated ABI 1.0–1.5 views and opt-in ABI 1.6 arena.
- `src/foundation.cpp`: bounded task runtime with per-context adaptive policy, lazy worker lifecycle, explicit quiescent trim, priority fairness, event/logger quiescence, transparent map lookup, config, borrowed services and optional scratch arena.
- `tests/`: frozen C ABI and C++ SDK + runtime qualification.
- `FOUNDATION_RULES.md`: architecture and ownership constraints.

No upward Controllers, GPU or platform app dependency.

- ABI 1.4 optional resource policy and metrics; regression suite now includes policy conformance.

- Additional offline deterministic multithreaded stress CTest validates worker budgets, cancellation, event snapshots and model-based config transitions; no production dependency added.

- ABI1.5 quiescent compaction adds a dedicated lifecycle CTest without introducing new production library targets.

- ABI1.6 optional scratch allocator adds arena qualification CTest, no production target split.
