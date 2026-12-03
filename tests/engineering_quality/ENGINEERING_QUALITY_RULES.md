# Engineering quality test rules

Only run offline self-contained tests of actual engineering tooling. Use ephemeral temporary directories, never overwrite repo content or real user data, and assert observed command outcomes rather than inventing performance metrics. Do not import or touch driver_build_only or network services.

- Test repository governance with temporary fake repositories, negative ABI/version and path-safety cases and opt-in documentation sync. Keep tests deterministic and fully offline.
- Do not require clang-format, a real application build or GitHub Actions merely to validate developer-tool behavior.
