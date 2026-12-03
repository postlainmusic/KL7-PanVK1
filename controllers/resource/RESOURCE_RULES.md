# Resource Controller rules

Owns **advisory** workload eligibility/priority hints by combining Capability and Policy decisions. Does not schedule threads itself or call OS process, GPU, thermal, service or power APIs.

- Current result values are limited to eligible/ineligible and foreground/background priority; these are **not** measured allocations.
- `keep_background` is a user-concurrency preference passed to consumers; never infer permission to close/kill/force-suspend a background app.
- Check supplied capabilities and safety conditions before declaring a workload eligible.
- Keep user choices and background music/communication as protected constraints, not optimizations to discard.
- Do not claim FPS, CPU, power, battery, temperature or latency gains until adapters and actual workloads exist.
