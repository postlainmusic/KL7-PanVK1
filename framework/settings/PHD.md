# Settings Framework map

- `abi/postlain_settings.h`: C99 typed definitions, scopes, profile resolution, capability requirements and version table.
- `src/settings.cpp`: app-owned bounded layered Settings implemented atop Information; scope precedence activity > application > device > global > default. No disk persistence or UI.

- ABI 1.1: capability-verified protected mutation, bounded revision-checked undo tokens and non-mutating validated preview. Old API now refuses privileged settings writes.

- ABI 1.2 source: schema-defined acyclic typed setting dependencies and bounded scoped resolution with required-value constraints. No circular dependency allowed.
