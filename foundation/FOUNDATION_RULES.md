# Foundation Core rules

The Foundation owns only portable C++20 mechanisms: bounded single-worker task execution, synchronous event dispatch, ownership-managed buffer allocation, basic configuration storage, a borrowed service registry, error/status codes and structured logging dispatch. It may depend on the C/C++ standard libraries and platform thread primitives through the standard library, never on Controllers, modules, UI, vendor graphics, OS app shells or KL7 driver research.

- The versioned C ABI in `abi/` is the sole public binary compatibility boundary. Never pass STL objects or C++ exceptions across it. Respect fixed-width status codes and the explicit `plf_api_v1` struct layout.
- Keep hot-path calls direct. Do not add hidden global singletons, background telemetry, network calls, GPU hooks, processes or packaging to the Foundation.
- Callbacks and registry values are borrowed. Destruction must be externally serialized with all API calls; do not destroy a context from within a callback or task.
- Preserve original privacy and non-root constraints. Require measurable reasons before splitting Foundation into more build targets.
- Test C ABI compatibility in a C translation unit and C++ facade through CTest. Maintain `PHD.md` after source changes.
