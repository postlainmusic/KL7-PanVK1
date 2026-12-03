# Foundation Core map

- `CMakeLists.txt`: one portable C++20 static library `postlain_foundation` and four optional CTest executables.
- `abi/postlain_foundation.h`: append-only C99 API, legacy ABI 1.0 and 1.1 views plus ABI 1.2.
- `src/foundation.cpp`: bounded tasks and cooperative cancellation, event/structured-log delivery + quiescence, typed/legacy config, versioned/legacy borrowed services, matching allocation API.
- `tests/`: frozen ABI C client, ABI integration, SDK test and qualification test.
- `FOUNDATION_RULES.md`: local architecture and ownership constraints.

No upward Controller/driver/application dependencies. Platform claims require actual test evidence.
