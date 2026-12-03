# Foundation tests map

- `abi_legacy_test.c`: frozen C99 ABI 1.0 client snapshot, exact size and function calls.
- `abi_test.c`: C99 ABI 1.1 + legacy negotiation, config, event, service, logger and tasks.
- `sdk_test.cpp`: C++20 RAII/move and concurrent task submissions.
- `qualification_test.cpp`: task cancellation/failure, typed schema, ABI 1.2 typed config and versioned service lifetime, cooperative cancellation, event/logger quiescence.

Native CTest outcomes must be checked per toolchain. Compilation does not replace device validation.

- ABI 1.1 test asserts frozen layout, while 1.2 test asserts appended table and cooperative-vs-legacy cancellation separation.
