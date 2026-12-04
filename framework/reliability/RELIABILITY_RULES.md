# Reliability Framework rules

Do not duplicate Controller recovery policy: call `plc_lifecycle_recovery` and accept its safety/dependency/attempt decisions. Service failure tracking is app-only and cannot isolate process faults or guarantee recovery of arbitrary callbacks. Monotonic ticks and actual errors are caller-provided; no background polling, hidden circuit override, privilege escalation or remote telemetry. No test/build claims while Group 1+2 source writing remains open.
