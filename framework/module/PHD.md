# Module Framework map

- `abi/postlain_module_framework.h`: C99 module-kind manifest front-end, registry operations and source snapshots.
- `src/module.cpp`: app-scoped registry bookkeeping, Controller-delegated validation and lifecycle through Application API; no independent module graph.
