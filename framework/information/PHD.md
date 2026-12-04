# Information Framework map

- `abi/postlain_information.h`: C99 contract for bounded application typed state with conflict-checked atomic batches and observers.
- `src/information.cpp`: 1..1024 preallocated in-memory records, up to 64 patches/transaction and 16 synchronous observers. No background workers, no per-operation heap and no storage access.
- This is not disk persistence, account state, security vault or the Experience Kernel per-frame state.

- ABI 1.1 source: validated deterministic binary state snapshot export/import with checksum, version and typed revision entries; no implicit persistent I/O or encryption.

- ABI 1.2 provides explicitly revision-serialized caller-level concurrency; atomic admission and CAS prevent unsafe simultaneous mutation. All foreign synchronization remains caller-owned; no thread-safe concurrent object destruction claimed.
