# Platform ABI
- `postlain_platform.h`: ABI 1.0 C99 table, device and capability observations, synchronous typed events, Controller bridge, resource hints, runtime snapshot and checked ownership.
- ABI is process-local. Callbacks and payloads are borrowed during synchronous execution only.
- Build-time C client validates source-level ABI and struct-size negotiation.

- The existing `plp_api_v1` ABI remains unchanged; Android-specific instrumentation has a separate versioned header so the frozen prefix is untouched.
