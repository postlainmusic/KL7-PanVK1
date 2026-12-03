# Controllers local rules

Owns policy and lifecycle orchestration of declared static module capabilities, not rendering/input hot paths, OS privileges, data persistence or Foundation mechanisms.

- Master controls module registration/activation/stopping and dependency/lifecycle validates a deterministic DAG.
- Consume Foundation through the public C ABI only. Keep controller binary separate from Foundation and avoid upward imports in Foundation.
- No arbitrary dynamic plugin loading, false sandbox claims, unsupported device capabilities, unsigned package installs or hidden network access.
- All Controller operations are externally serialized, including shutdown. Module callbacks and userdata remain owned by callers and must survive in-flight activity. Callback reentrancy into controller mutation is unsupported.
- Measure any future per-module build split rather than generating many targets by folder.
- Run CTest and dependency guard when changing controller implementation or contract.
- Capability uses supplied capability masks, Policy prioritizes safety > user > adaptive > default, and Resource emits advisory workload hints while preserving background choices.
- Neither Controller nor Foundation may pretend these pure host decisions are real OS scheduling, permission grants or hardware detection.
