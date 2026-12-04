# Lifecycle implementation map

- `plan.cpp`: deterministic iterative dependency resolution, cycle/version/capability validation, optional compatibility, selected closure activation planning.
- `recovery.cpp`: fixed maximum retry count, saturating exponential backoff, safety veto, dependency readiness; only returns decisions, never runs a timer or kills a process.
