# Resource Controller rules

Own pure, portable eligibility/priority/budget decisions from observed workload pressure, Capability and Policy. Never read OS process/GPU/thermal state, stop user apps, schedule threads or collect background telemetry.

- Budget priorities/worker ceilings/max-pending are advisory until Master applies an eligible plan to the owned Foundation context.
- Protect keep_background and explicit user choices; deny unsupported capability claims and safety veto.
- Pressure inputs use 0..1000 and are caller-provided. Budget evaluation is deterministic and allocation-free; it must not become an always-on monitoring loop.
- Resource changes do not imply measured FPS, power, battery or latency benefits without actual workload benchmarks.

- Extended resource hints require real caller-supplied measurements. Never claim native GPU control, process CPU priority or energy telemetry when only a Foundation queue budget is adjusted. Keep the legacy struct and function unchanged.
