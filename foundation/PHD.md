# Foundation Core map

- `CMakeLists.txt`: one portable C++20 static library `postlain_foundation` and five optional native CTest executables.
- `abi/postlain_foundation.h`: append-only C99 table, frozen ABI 1.0–1.2 and opt-in ABI 1.3.
- `src/foundation.cpp`: bounded tasks, single-worker default / configured fixed pool, priority and timeout, event/logger quiescence, config, borrowed service registry and allocation.
- `tests/`: frozen C ABI and C++ SDK + runtime qualification.
- `FOUNDATION_RULES.md`: architecture and ownership constraints.

No upward Controllers, GPU or platform app dependency.

- ABI 1.4 optional resource policy and metrics; regression suite now includes policy conformance.

- Additional offline deterministic multithreaded stress CTest validates worker budgets, cancellation, event snapshots and model-based config transitions; no production dependency added.

- ABI1.5 quiescent compaction adds a dedicated lifecycle CTest without introducing new production library targets.

- ABI1.6 optional scratch allocator adds arena qualification CTest, no production target split.
