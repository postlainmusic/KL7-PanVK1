# Resource Controller map

- `postlain_resource.h`: legacy C99 advisory workload plan plus bounded CPU/RAM/thermal/queue pressure resource budget contract.
- `src/resource.cpp`: pure capability+policy eligibility and worker/queue ceiling/priority decisions. Master may apply eligible decisions to its owned Foundation context.
- `RESOURCE_RULES.md`: no OS process/GPU/thermal scheduling; input must come from actual adapters.
- Tests: `controllers/tests/specialists_test.c`, `controllers/tests/autonomy_test.c`.

- Extended pure `plc_resource_extended_request` is an opt-in caller-supplied GPU/I/O/energy/latency advisory pressure model, preserving legacy budget layout and return type. No OS or device controls.
