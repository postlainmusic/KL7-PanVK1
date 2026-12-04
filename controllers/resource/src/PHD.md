# Resource implementation map

- `resource.cpp`: preserves legacy eligibility/priority API, adds bounded allocation-free workload budget evaluation. Results influence Foundation only after Master explicitly applies them; never control external applications.

- `plc_resource_budget_evaluate_extended` adds bounded energy/GPU/I/O backpressure and latency-sensitive priority decisions without allocations, timers, kernel permissions or external device access.
