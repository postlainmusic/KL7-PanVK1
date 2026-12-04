# Data Framework

- `abi/postlain_data.h`: versioned C ABI for durable app-scoped snapshots using explicit read/atomic-replace host adapters; not an encrypted secret store.
- `src/data.cpp`: bounded record store, version/namespace serialization, integrity validation and all-or-nothing import/atomic host commit.

- Android secure store implementation exists under `framework/integration/android/` with app-owned Keystore AES-256-GCM protected files; platform-level Java adapter is separate from neutral Data ABI until caller connects them.

- ABI 1.1: owner-supplied version migration hook with validation of target checksummed, namespace-scoped record snapshot before host atomic replacement. Future migration provider requires real schema transformation implementation.
