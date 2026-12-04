# Data source

- `data.cpp`: explicit bounded binary serialization/checksum, caller-approved persistent adapter, strict scoped load and commit.

- Source review: length preflight requires at least 29 bytes for header plus namespace-size byte; checksum starts at offset 28, after the 4-byte stored digest.

- Read-only format audit: fixed header and checksum remain explicit; full cross-platform fixture round-trip awaits owner-deferred qualification.

- Migration source reads existing durable blob, requires explicit transform callback and validates target version, checksums, scoped namespace and all record bounds before replacement.
