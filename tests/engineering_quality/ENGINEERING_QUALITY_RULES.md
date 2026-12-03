# Engineering quality test rules

Only run offline self-contained tests of actual engineering tooling. Use ephemeral temporary directories, never overwrite repo content or real user data, and assert observed command outcomes rather than inventing performance metrics. Do not import or touch driver_build_only or network services.
