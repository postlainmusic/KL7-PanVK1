# Foundation Core rules

The Foundation owns only portable C++20 mechanisms: bounded task execution (single-worker FIFO by default, optionally configured fixed multi-worker execution via ABI 1.3), synchronous event dispatch, ownership-managed buffer allocation, basic configuration storage, a borrowed service registry, error/status codes and structured logging dispatch. It may depend on the C/C++ standard libraries and platform thread primitives through the standard library, never on Controllers, modules, UI, vendor graphics, OS app shells or KL7 driver research.

- The versioned C ABI in `abi/` is the sole public binary compatibility boundary. Never pass STL objects or C++ exceptions across it. Respect fixed-width status codes and the explicit `plf_api_v1` struct layout.
- Keep hot-path calls direct. Do not add hidden global singletons, background telemetry, network calls, GPU hooks, processes or packaging to the Foundation.
- Callbacks and registry values are borrowed. Destruction must be externally serialized with all API calls; do not destroy a context from within a callback or task.
- Preserve original privacy and non-root constraints. Require measurable reasons before splitting Foundation into more build targets.
- Test C ABI compatibility in a C translation unit and C++ facade through CTest. Maintain `PHD.md` after source changes.

- ABI 1.3 may opt into a bounded fixed pool (1–16 workers), queued task priority 0–3, non-cancelling timeout waits and on-demand statistics. Default must remain a single worker. Never spawn extra threads implicitly or publish telemetry. Verify older ABI table sizes and worker shutdown before acceptance.

- Worker lifecycle optimization: no worker is created until first task, grow only for work backlog and retire idle workers after the documented grace interval. Keep task callback safety and stable ABI 1.0–1.3 table layouts. Benchmark before adding dedicated allocator pools or a new ABI.

- ABI 1.4 policy is opt-in. Controllers select bounded resource ceilings; old strict priority and ABI 1.0–1.3 defaults remain intact. No platform CPU privileges or permanent background monitoring. Only accept measured tradeoffs.

- ABI1.5 `runtime_trim` is explicit, opt-in, quiescent-only and never discards caller-owned state, borrowed services or unreleased tracked task records; no process-wide cache or background cleaner.

- ABI1.6 scratch arenas are explicit fixed-capacity optional resources: caller-serialized, memory invalidated on reset/destroy, not compatible with buffer_release. No hidden allocator cache or implicit extra worker.
