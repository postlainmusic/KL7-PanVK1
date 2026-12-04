# Resource Framework map

- `abi/postlain_resource.h`: version-negotiated C99 bounded cache and pinned immutable borrow leases.
- `src/resource.cpp`: memory-only asset payload cache, deterministic priority/LRU trim and on-demand budget changes. No threads, disk, GPU, resource decoding or predictive preload yet.

- ABI 1.1 source: authorized provider range load, Foundation task submit/poll/release, byte-identical immutable payload sharing. No GPU/disk cache claimed.

- ABI 1.2: resource lease-bound RGBA texture and bitmap font providers upload directly into Composition, whose existing backends decide CPU/GPU eligibility; no duplicate GPU allocation or texture decoder.
