# Policy Controller rules

Owns the deterministic precedence **safety veto > explicit user > adaptive automation > default**. It never grants OS privileges or overrides a user's saved preference with an adaptive result.

- Require valid C99 request/result sizes and boolean values; return invalid argument for malformed inputs.
- Expose reason source for every decision; no hidden preference mutation, telemetry or feature UI.
- Resource consumes this policy, not a second duplicate priority algorithm.
- No blanket global speed/thermal targets or unsafe hardware controls.
