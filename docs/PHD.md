# Documentation map

- `MASTER_BLUEPRINT.md`: canonical approved product/UX and architecture direction.
- `REPOSITORY_ARCHITECTURE.md`: approved PAMA target taxonomy and engineering constraints, **not** implemented directory inventory.
- `CHATGPT_CONTEXT_INDEX.md`: quick navigation of current project context.
- `rules/`: exactly two active project-wide rule sets; per-component rules only after actual implementation.
- `guides/`: preserved historical references, not precedence over current decisions.
- Existing `architecture/decisions/` contains ADRs 0001–0007 covering tooling, Foundation, Controllers and repository governance; future `specifications/`, `quality/`, `compatibility/`, `roadmap/` are added only as substantive documents are required.

- `architecture/decisions/0003-module-contracts-master-lifecycle.md`: implemented first Controller and module contracts with host-only validation.

- `architecture/decisions/0004-specialist-controller-capability-policy-resource.md`: implemented host-side Capability/Policy/Resource decision logic and limits.

- `architecture/decisions/0005-engineering-intelligence.md`: verified offline governance functionality, boundaries and usage.

- `architecture/decisions/0006-experience-reference-core.md`: actual platform-neutral Experience reference implementation and validation limits.

- `architecture/decisions/0007-launcher-native-android-developer-shell.md`: native product reference and Android developer integration with explicit verification gaps.

- `architecture/decisions/0008-android-build-preflight-gles2-vbo.md`: actual local Android build verifier and GLES2 buffer hardening, with explicit no-SDK blocker.

- `ECOSYSTEM_MASTER_BLUEPRINT.md`: shared ecosystem authority and three-phase roadmap.
- `ECOSYSTEM_COMMERCIAL_INTERNAL.md`: private commercial planning assumptions.

- `architecture/decisions/0010-offline-identity-policy.md`: signed offline lease policy.

- `PHASE1_INFRASTRUCTURE_AUDIT.md`: verified private Cloudflare/GitHub inventory and non-destructive DNS/email/Pages migration gates.

- `PHASE1_ACCEPTANCE.md`: audited GitHub/Cloudflare evidence, developer-preview artifact hash, real-device and identity gates, truthful phase closure status.

- `DEV_PREVIEW_SIGNING.md`: owner-controlled development signing secrets, CI integration, rollover restrictions and real OTA/data-preservation acceptance.
