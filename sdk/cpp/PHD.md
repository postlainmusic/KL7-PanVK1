# C++ Foundation SDK map

- `postlain_foundation.hpp`: header-only move-only C++20 facade over the public C ABI, ABI-gated 1.1/1.2 features and 1.3 configured pools, priority, timeout, snapshots and typed float64.
- `SDK_CPP_RULES.md`: ABI and ownership restrictions.

No compiled third runtime core.

- ABI 1.4 optional `apply_policy` and `metrics` via C ABI; header-only SDK stays independent.

- ABI1.5 SDK provides on-demand lifecycle snapshot and safe explicit resource trim (no hidden background maintenance).

- Header-only move-only `Arena` RAII wrapper uses ABI1.6 optional aligned scratch allocation, reset and statistics.
