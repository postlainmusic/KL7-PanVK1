# Reliability Framework map

- `abi/postlain_reliability.h`: C99 service fault/recovery record and decision API, ABI 1.0.
- `src/reliability.cpp`: bounded owner-triggered per-service retry state and calls to the Controller's existing pure recovery policy. No worker, timer, process isolation or hidden automatic retry.

- ABI 1.1 source: bounded privacy-aware diagnostic event ring, real-record-backed safe mode and explicitly authorized synthetic failure injection, without OS crash interception or hidden telemetry.
