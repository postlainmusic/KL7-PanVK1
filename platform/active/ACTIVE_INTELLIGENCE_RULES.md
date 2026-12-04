# Active Intelligence rules
- No permanent polling, worker, daemon, OS-wide tuning or third-party dependency.
- Measurement provenance is mandatory: process CPU, RSS, I/O counters do not prove global resource contention or runtime-only usage.
- Preserve Platform ABI v1.0 and all Foundation/Controller ownership. Do not invent GPU load or I/O saturation.
- Process sampling is one-shot and fail-closed when APIs or procfs are unavailable; keep output unchanged when calls fail.
