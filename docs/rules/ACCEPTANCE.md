# POSTLAIN Evidence, Diagnostics and Release Acceptance

Status: required test and reporting protocol.

## Truthful state progression
PLANNED → IMPLEMENTED → BUILT → TESTED → VERIFIED → ACCEPTED → RELEASED.
- PLANNED: scope and dependencies identified.
- IMPLEMENTED: source changed and contracts defined.
- BUILT: artifact compiled and packaged.
- TESTED: automated checks pass; identify exactly which environment and coverage.
- VERIFIED: real functionality observed with reproducible evidence on applicable runtime/device.
- ACCEPTED: requirements and negative/regression cases demonstrated.
- RELEASED: verified signed artifact published and update channel confirmed.
Never collapse BUILT into VERIFIED or ACCEPTED. No fake data, fake previews, fake green tests, fabricated driver FPS or “100% done” without evidence.

## Minimum change checklist
- [ ] Read required rule files, relevant workflow and project code; inspect issues/feedback and root cause.
- [ ] Map affected modules and APIs; preserve compatibility and existing features.
- [ ] Implement complete requested scope or truthfully mark concrete outstanding blockers.
- [ ] Test unit/contracts/static validation, signing/security and failure/fallback cases.
- [ ] Run only necessary CI jobs; verify the actual artifact, checksum and download.
- [ ] On a real TECNO KL7, install/update, navigate, and test user-visible function and gamepad focus where required. If physical access unavailable, mark NOT TESTED ON DEVICE.
- [ ] Check native/gameplay/video realism: real frames, no placebo PLAY button, true session state and relevant driver selected.
- [ ] Check crashes, diagnostics, performance, lifecycle, PiP and reboot/reinstall behavior as applicable.
- [ ] Exercise module install/update, interrupted network, malformed input, incompatible GPU/ABI, low disk, rollback and active-session deferral.
- [ ] Verify unchanged bytes in `Games/`; run destructive storage migration on a disposable fixture before user rollout.
- [ ] Check theme/lingua, accessibility, screen resizing and actual screenshot consistency.
- [ ] Record diagnostics evidence, changelog and user-facing remaining risks; do not close unresolved issues.

## Diagnostic index as first read
Read `diagnostics/reports/latest.json` and recent relevant GitHub diagnostic Issues before code changes. Only sanitized metadata is version-controlled. Lack of reports is not physical-device acceptance.

## Two-way diagnostics
- Structured logs for crashes (Java/native), lifecycle, input/focus, updater, module state, storage/migration, GPU/driver, game engine, analyzer and media player.
- All events need timestamp, module ID, version, attempt ID, phase, severity, machine-readable reason and anonymized device class; use redaction.
- GitHub can track sanitized defects and test plans; Cloudflare may relay authenticated allowlisted checks and signed signals. Device executes only permitted bounded checks and returns outcomes. No arbitrary commands.
- Capture frame time/fps and driver provenance; do not infer PanVK readiness from stock Vulkan. Monitor stable sessions and late failures after activation.
- Do not equate a GitHub Actions green status or successful Cloudflare publish with physical acceptance.

## Report for each completed task
1. Exact scope, files changed, commit SHA/branch.
2. Code/tests/build/publish/device result separately, with proof and links.
3. Known limitations, unresolved items, risks and fallback.
4. Whether Issues were resolved based on evidence.
5. Never ask user to manually do checks that automation **can** reliably perform; if device access/consent is necessary, explain that dependency precisely.
