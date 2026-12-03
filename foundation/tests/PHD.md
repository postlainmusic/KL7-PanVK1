# Foundation tests map

- `abi_legacy_test.c`: frozen standalone ABI 1.0 translation unit, strict struct-size check, no new headers; tests real old-client calls.
- `abi_test.c`: compiled C99 ABI handshake, old-minor negotiation, config, services, events, logging and extended task results.
- `sdk_test.cpp`: C++20 RAII facade, move semantics, concurrent task submission, worker self-wait guard, self-unsubscription and binary-safe config.
- `qualification_test.cpp`: deterministic running/pending task states and cancellation, exception status/error logging, typed event validation and shutdown.
- CTest on a host does not establish Android/Windows/Apple binary/device support.
