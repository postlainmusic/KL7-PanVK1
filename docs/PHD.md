# Documentation map | Core infrastructure

- `rules/AGENT_RULES.md` and `rules/PROJECT_RULES.md`: the two global rule sets and documented device-test distinction.
- `CHATGPT_CONTEXT_INDEX.md`: current six-library architecture: Foundation, Controllers, Platform, Experience Kernel, Technology Bridge and Composition Runtime, navigation and source-derived facts.
- `architecture/decisions/`: historic and current design decisions including ADR 0011–0022 EE architectural decisions; read dates and actual source before treating an ADR as current.
- `guides/`: protected owner references.
- Former product Blueprints, app shells and commercial documents are not active build instructions; EE source stages 01–12 are now owner-approved; product APK release is not.

Machine-derived architecture/ABI/CTest facts are checked by `tools/automation/repository_intelligence.py`; CMake and public headers remain authoritative.

- `framework/`: current owner-authorized Group 1+2 Framework architecture and detailed evidence-based progress tracker, separate from historical product blueprints.
