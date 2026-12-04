# Resource implementation map

- `resource.cpp`: preallocated slot and lease tables, caller-owned payload allocations, priority then LRU eviction, memory budget and pin-aware reclamation. No OS adapter, I/O or worker.

- Source: chunked read callback and Foundation existing worker task, cache pin/dedup, checked teardown.

- Source review: async job reference counter declared atomically on cache; this counter retains cache teardown while tasks remain live. No build run.

- Resource lease stays pinned until synchronous existing Composition texture/font copy succeeds or fails; pixel layout/atlas bounds checked first.
