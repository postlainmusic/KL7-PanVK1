# Application source map

- `application.cpp`: owns one Platform host per application context, lazy prepare and explicit state transitions; calls the existing Platform module and budget API. No second controller.

- Append-only direct calls to existing Platform/Controller operations, preserving centralized authority.
