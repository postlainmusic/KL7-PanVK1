# Resource implementation map

- `resource.cpp`: preallocated slot and lease tables, caller-owned payload allocations, priority then LRU eviction, memory budget and pin-aware reclamation. No OS adapter, I/O or worker.

- Source: chunked read callback and Foundation existing worker task, cache pin/dedup, checked teardown.
