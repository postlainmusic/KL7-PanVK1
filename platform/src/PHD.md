# Platform implementation
- `platform_runtime.cpp`: one lazy Platform Host with nonblocking operation gate; preserves Controller handle on failed teardown; direct 1.6 Controller bridge, capability and permission assessments, on-demand metadata and counters, synchronous event routing and optional resource hints.
- No timer, GPU driver hooks, background worker, telemetry collection process or extra Foundation context.

- Host rejects same-generation divergence in all 8 resource pressure channels even though the Controller's pre-existing ABI only carries four; avoids stale cached decisions.
