# Resource Controller map

- `postlain_resource.h`: C99 advisory workload request/result using Capability and Policy contracts.
- `src/resource.cpp`: pure orchestration of capability check, policy resolution and foreground/background priority hints.
- `RESOURCE_RULES.md`: no OS scheduling, no forced suspension, preserve user background preferences.
- Tests: `controllers/tests/specialists_test.c`.
