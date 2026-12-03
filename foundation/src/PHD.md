# Foundation implementation map

- `foundation.cpp`: private C++20 Foundation, single FIFO worker, bounded task queue/results, v1.0–1.2 static ABI table views, synchronous events, typed-event schema checks, typed scalar + legacy string config, versioned service loan tokens, callback quiescence, matching malloc/free allocation and structured logging.
- 1.2 cancellation is cooperative; user work must poll. Service loans prevent unregister, not freeing caller-owned memory. Quiescence blocks until callbacks drain. Destruction still externally serialized. No forced termination, persistence, telemetry, platform driver, Controller or GPU dependency.
