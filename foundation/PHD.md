# Foundation Core map

- `CMakeLists.txt`: one portable C++20 static library `postlain_foundation`, plus optional four CTest executables.
- `abi/postlain_foundation.h`: frozen ABI 1.0 prefix and append-only ABI 1.1 table; versioned tracked tasks, typed events and config erase.
- `src/foundation.cpp`: bounded single-worker queue, result/status tracking, pending-only task cancellation, typed-event validation, synchronous dispatch, in-memory config, borrowed service registry, malloc/free and structured logging.
- `tests/abi_legacy_test.c`: frozen C99 v1.0 consumer snapshot, strict size negotiation and calls.
- `tests/abi_test.c`: C99 ABI integration and negotiation regression.
- `tests/sdk_test.cpp`: C++ RAII, concurrent submission and binary-safe config.
- `tests/qualification_test.cpp`: deterministic task cancellation, failures, shutdown and typed event validation.
- `FOUNDATION_RULES.md`: component safety and ownership rules.

No dependency on Controllers or app/driver layers. Platform support is only evidenced on platforms actually compiled/tested. No GitHub Actions workflow exists.
