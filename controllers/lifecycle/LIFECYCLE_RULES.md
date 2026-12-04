# Lifecycle Controller local rules

Own portable iterative deterministic module dependency plans and pure recovery policy, not callbacks, OS control or policy selection.

- Validate required and compatible optional dependencies, exact major/minimum minor versions, capabilities and cycles before plan execution.
- Full plan fails atomically on invalid registration state; selective planning examines only requested dependency closure.
- Iterative graph walk avoids recursive call-stack growth. Favor O(V+E) average complexity.
- Recovery decisions use bounded attempts, saturating exponential backoff and safety/dependency gates. Only consumer events drive a retry; no background timer is created.
- Master owns callbacks, state mutation and Foundation calls; Lifecycle must not import Master.
