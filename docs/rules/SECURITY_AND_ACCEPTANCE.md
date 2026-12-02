# POSTLAIN Security, Data and Acceptance Rules

## Device and data security
- Support non-root Android, permissioned HOME role, SAF and explicit install consent. No privilege bypass, secret root requirement, unconditional auto-restart or silent APK install claims.
- Preserve bytes in `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/` and unrelated private/third-party files. Migrations must be versioned, limited to separately authorized POSTLAIN-owned data, rehearsed using disposable fixtures and verified against traversal/symlink bugs. Preserve user saves, profiles, artwork and recovery backups.
- Executable code and modules must be verified and stored in appropriate app-private storage. Never trust public filenames, archives or downloaded payloads alone.
- Validate signed ES256 (or independently approved strong signature) module manifests, SHA-256 hashes, ABI/API and hardware constraints, version rollback protections, size and entry bounds, allowlisted paths and ELF architecture. Stage then health-check, atomically activate and safely revert; defer updates during active media/game sessions where possible.
- Previously exposed development signing material cannot serve as production trust. Do not commit credentials, signing keys, secrets, user identifiers or raw logs. Review OS/store policy, license, DRM, YouTube terms and third-party source conditions.
- Diagnostics: collect minimal structured fields (module/version/phase/timestamp/severity/anonymized device class); redact tokens, raw media, paths and game contents. Authenticated two-way commands must be allowlisted, bounded, rate-limited, audited and user-visible; no remote shell.

## Tests and release evidence
- Test actual behavior with unit, contract, integration, regression, negative and adversarial cases. Check startup/lifecycle, permissions, controller, screen resizing, PiP, media/driver fallback, network interruption, low disk, corrupted manifests, migration and rollback as appropriate.
- Assess GPU compatibility and game execution through real rendered sessions, not only imports or loading. Compare actual real-device baseline and after-change performance with thermal context; record P95/P99, memory and failures.
- Distinguish PLANNED, IMPLEMENTED, BUILT, TESTED, VERIFIED, ACCEPTED and RELEASED. No report without evidence; if checks cannot run, mark NOT RUN and explain. Do not interpret an empty `diagnostics/reports/latest.json` as a passed device test.
- New releases need compatible signing, checksums, artifact links, policy compliance and update/rollback instructions. Preserve latest proven good build; do not close unresolved Issues without evidence.
