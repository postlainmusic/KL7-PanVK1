# Policy Controller map

- `postlain_policy.h`: C99 precedence, adaptive hysteresis/cooldown and feedback input/output contracts.
- `src/policy.cpp`: pure bounded decisions and fixed-point EWMA trend; caller supplies state and monotonic ticks.
- `POLICY_RULES.md`: safety > user > adaptive > default, no hidden preference mutation.
- Tests: `controllers/tests/specialists_test.c`, `controllers/tests/autonomy_test.c`.
