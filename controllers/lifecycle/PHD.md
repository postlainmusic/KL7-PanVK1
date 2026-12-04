# Lifecycle Controller map

- `include/postlain_lifecycle_plan.hpp`: internal C++20 module descriptors and plan interface.
- `src/plan.cpp`: iterative O(V+E) average dependency graph traversal and selected closure resolution.
- `postlain_recovery.h`: C99 pure bounded retry/backoff/circuit-breaker decision contract.
- `src/recovery.cpp`: no-timer/no-thread event-driven recovery decision.
- `LIFECYCLE_RULES.md`: local lifecycle and recovery boundaries.

- Optional providers with insufficient effective capabilities are skipped during plan construction; required providers still gate activation.
