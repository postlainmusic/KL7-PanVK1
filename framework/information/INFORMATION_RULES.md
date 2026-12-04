# Information Framework local rules

In-memory, bounded, app-level typed state only. Never impersonate encrypted persistence, database transactions, multi-device sync or Core/EE state. Owner must serialize destruction and retain borrowed observer userdata. Callback reentrancy is rejected, not recursively applied. Atomic batch validates every operation first; conflicting CAS, malformed keys, capacity errors leave state unchanged. No hidden I/O, threads or allocator work after store creation. Source-only gate: no build/test evidence yet.
