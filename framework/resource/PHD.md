# Resource Framework map

- `abi/postlain_resource.h`: version-negotiated C99 bounded cache and pinned immutable borrow leases.
- `src/resource.cpp`: memory-only asset payload cache, deterministic priority/LRU trim and on-demand budget changes. No threads, disk, GPU, resource decoding or predictive preload yet.
