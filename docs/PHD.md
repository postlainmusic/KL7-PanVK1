# Documentation map | Core infrastructure

- `rules/AGENT_RULES.md` and `rules/PROJECT_RULES.md`: the two global rule sets and documented device-test distinction.
- `CHATGPT_CONTEXT_INDEX.md`: current four-target architecture (three Core and new EE), navigation and source-derived facts.
- `architecture/decisions/`: historic and current design decisions including ADR 0011 EE contracts; read dates and actual source before treating an ADR as current.
- `guides/`: protected owner references.
- Former product Blueprints, app shells and commercial documents are not active build instructions; only new EE Architecture & Contracts is approved.

Machine-derived architecture/ABI/CTest facts are checked by `tools/automation/repository_intelligence.py`; CMake and public headers remain authoritative.
