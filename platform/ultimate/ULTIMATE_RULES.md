# Platform Ultimate rules
- No background thread, polling, OS/GPU governor control, privileged APIs or hidden activity.
- Use controller's existing mechanisms for downstream budgets, never change Foundation/Controller ownership.
- Caller owns all callbacks and serializes calls; no reentrant session actions.
- Fail closed for stale/unobserved thermal and memory state; critical work may continue in observed hazardous states only as explicitly reduced by policy.
- Never claim automatic device-wide performance boosts, system CPU/GPU load, or runtime-only RSS without evidence.
