# Data source

- `data.cpp`: explicit bounded binary serialization/checksum, caller-approved persistent adapter, strict scoped load and commit.

- Source review: length preflight requires at least 29 bytes for header plus namespace-size byte; checksum starts at offset 28, after the 4-byte stored digest.
