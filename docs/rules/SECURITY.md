# POSTLAIN Security, Privacy, Signing and Legal Rules

Status: mandatory constraints for any integration, driver, updater, diagnostics or release.

## Device security
- Support non-root Android; never require root, modified ROM, privileged installs or inaccessible system capabilities. Respect HOME-role consent, package install consent, SAF permissions and Android app lifecycle/background launch restrictions.
- Minimal required privileges. Reassess broad storage permissions and package-install access under Android/Play policies. Do not bypass OS restrictions or claim silent APK installation/unconditional app restart.
- All external content (games, archives, module manifests, media, diagnostics payloads) is untrusted. Validate types, sizes, paths, entry counts, signatures, parse limits and execution boundaries.

## Distribution and signing
- Maintain strong signed manifests, trusted roots, authenticated delivery, SHA-256 integrity, rollback counters, compatible version/device ABI/API constraints and transactional staging.
- Trust is not provided by a versioned file name or by GitHub/Cloudflare transport alone. Public module mirrors are not trusted executable stores.
- Existing publicly exposed **development** APK signing identity is not suitable for production. Block production publication and define explicit signing migration/rotation. Do not silently rotate live APK keys or break update compatibility.
- No private keys, tokens, raw credentials or production signatures in source, build logs, issues, docs or telemetry. Use least-privilege CI secret management and GitHub OIDC where supported.
- Do not infer driver trust/performance from signed packaging alone.

## Data protection and diagnostics
- `Games/` contents are protected. Destructive migration must be scope-limited and tested on disposable fixtures; never delete third-party unrelated files. Ensure path traversal and symlink defenses.
- Diagnostics two-way communication must use authenticated, explicitly allowlisted actions, scoped permissions, rate limits, auditing and user-visible controls. No generic remote shell, covert surveillance or arbitrary remote execution.
- Collect the minimum technical logs: version, module, driver, device class, crash trace and reproducibility. Redact credentials, tokens, personal paths, game contents, user media and account identifiers. Define retention and opt-in/consent where required.
- No automatic upload of 64 GB game datasets. Protect local indexes and reports, including URLs and secret-bearing file names.
- Protect updates during active games/videos, do not force kill gameplay and retain recovery paths.

## Third-party licenses and upstream Mesa
- Review redistribution, licenses, DRM/copyright, trademarks, patents and YouTube platform rules before shipping. External open-source does not mean unconditionally reusable.
- `AGENTS.md` carries specific upstream Mesa and Asahi contribution constraints; obey them, particularly protected paths and AI provenance trailers.
- Never misrepresent a technical workaround as legal permission or OS privilege.
