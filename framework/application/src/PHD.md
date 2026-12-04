# Application source map

- `application.cpp`: owns one Platform host per application context, lazy prepare and explicit state transitions; calls the existing Platform module and budget API. No second controller.

- Append-only direct calls to existing Platform/Controller operations, preserving centralized authority.

- Integrated lazy EE prepare and Composition creation after Platform boot, borrowed-OS surface and explicit lifecycle/checked destruction.
