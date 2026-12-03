# Foundation tests map

- `abi_test.c`: compiled as C, validates version handshake, ownership, config buffer sizing, services, events, tasks, structured log records and status names.
- `sdk_test.cpp`: C++20 RAII facade, move semantics, parallel task submission, worker self-wait rejection, self-unsubscription during dispatch and embedded NUL config.
- Both tests run with CTest, no device or game access; no tests rely on assert side effects or require a network.
