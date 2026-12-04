# Capability Controller map

- `postlain_capability.h`: original C99 missing-bit contract plus observed hardware/OS/permission/availability/known snapshot and assessment.
- `src/capability.cpp`: pure no-allocation evaluations; explicitly reports unknown capability bits.
- `CAPABILITY_RULES.md`: platform adapter is the sole authority for observed capabilities.
- Tests: `controllers/tests/specialists_test.c`, `controllers/tests/autonomy_test.c`.
