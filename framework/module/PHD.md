# Module Framework map

- `abi/postlain_module_framework.h`: C99 module-kind manifest front-end, registry operations and source snapshots.
- `src/module.cpp`: app-scoped registry bookkeeping, Controller-delegated validation and lifecycle through Application API; no independent module graph.

- ABI 1.1: module version/kind profile, minimal explicit essential activation and Controller-mediated safe stop. Controller retains version and dependency planning authority.
