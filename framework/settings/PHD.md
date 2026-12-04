# Settings Framework map

- `abi/postlain_settings.h`: C99 typed definitions, scopes, profile resolution, capability requirements and version table.
- `src/settings.cpp`: app-owned bounded layered Settings implemented atop Information; scope precedence activity > application > device > global > default. No disk persistence or UI.
