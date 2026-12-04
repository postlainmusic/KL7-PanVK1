# Data Framework

- `abi/postlain_data.h`: versioned C ABI for durable app-scoped snapshots using explicit read/atomic-replace host adapters; not an encrypted secret store.
- `src/data.cpp`: bounded record store, version/namespace serialization, integrity validation and all-or-nothing import/atomic host commit.
