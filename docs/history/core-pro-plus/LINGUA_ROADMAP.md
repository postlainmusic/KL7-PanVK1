# POSTLAIN LINGUA PRO+ Roadmap
English (en) is default, Vietnamese (vi) is the second *fully populated baseline catalog*. The core accepts BCP 47 tags without a fixed hardcoded language cap. Only en/vi are selectable until other translations meet quality gates.

## 20 phases at 5% increments
01 audit all user-facing labels; 02 pure runtime; 03 English baseline; 04 fallback and schema.
05 HOME/LIBRARY; 06 CINEMA/AUDIO; 07 SYSTEM/PRISM; 08 Boot/updater/diagnostics.
09 ICU/CLDR; 10 BiDi and RTL navigation; 11 font fallback and shaping; 12 long text/accessibility/search.
13 Language & Region screen; 14 per-app locale/persistence; 15 independent media audio/subtitles; 16 translation QA.
17 signed .pllang packages; 18 Cloudflare delivery; 19 platform adapters; 20 security/performance/device regression.

## Current status
Pure Java engine, UTF-8 en/vi catalog, CI contract and locale matrix are implemented. Remaining phases require screen-by-screen migration, physical multilingual visual testing and signed-packs design before acceptance. Do not equate architecture gates with a fully localized product.

## Invariants
- No translation of package IDs, game titles, user content, code identifiers, file paths or the POSTLAIN logo.
- Every shipped catalog has the same semantic message IDs and ICU placeholders.
- Missing translation or unsupported locale falls back to English, never empty.
- Complex plural/select via platform ICU; layout direction via platform locale APIs.
- Locale selection must persist offline; remote packs require signature/hash/version/rollback before activation.
- Cross-platform adapters must consume stable IDs and BCP 47, not copy Android Activity logic.

## Source audit + guard repair (2026-11-30)
- Fixed disconnected locale catalogs: Android adapter reads bundled JSON, persists explicit en/vi/system selection (English default) and resolves system locale without mutating process Locale.
- SYSTEM now offers Language & Region, category labels and supported semantic options; HOME/CINEMA/LIBRARY/SYSTEM nav labels use stable IDs. Selecting a language re-renders console tabs without APK reinstall.
- Corrected BCP47 validation, immutable catalog copy, fallback handling, prohibited unsafe reverse-string localization and added UI integration source checks.
- **Still open:** text throughout HOME/CINEMA/LIBRARY/BOOT/updater/diagnostics outside migrated controls; real RTL mirroring, ICU plural/select, speech/subtitle locale, script font fallback, pseudolocale on-device screenshots, language packs/signing. Pseudolocale CI is a string-level stress check only, not evidence of layout safety.
- PRISM theme state and OTA storage remain independent. Do not claim full universal localization or DEVICE PASS from these source changes.

### CI regression resolved
Legacy architecture smoke tests looked for literal English diagnostic labels. Those labels are now semantic `diag.remote` / `diag.pair` resource keys; guard tests verify their stable IDs and both LINGUA and full APK workflow execute locale contracts. Never re-introduce raw English labels solely to satisfy an outdated test.

## Implementation checkpoint, 2026-11-30 (region and event wiring)
- Pure runtime now provides locale revision subscriptions, change notifications and script-aware RTL detection. A redundant selection does not emit another revision.
- Android preferences now separate interface language, regional format selection, audio-language preference and subtitle-language preference. Regional formatter APIs are independent of UI translation catalogs and do not change the global process Locale.
- System UI cycles regional formats for the device, en-US and vi-VN, and refreshes visible translated labels using the revision callback. During active non-SYSTEM tabs only the console navigation is re-rendered to avoid killing active playback.
- Added Java contract tests and source-level wiring tests. Media preference storage is a foundation; actual per-track selection is not connected to the player yet.
- Still open before full goal: all visible strings throughout screens, ICU/CLDR plural/select, complete region picker, actual RTL mirroring and font QA, signed .pllang staging and Cloudflare distribution, visual/accessibility and hardware regression.
- Quality rule: source CI and APK compilation are not evidence of full multi-language UI acceptance.

## Implementation audit at commit defbd767 (2026-11-30)
- Bundled English and Vietnamese catalogs now contain 221 matching semantic IDs. Core HOME, LIBRARY, CINEMA workspace, BOOT and primary SYSTEM controls have been migrated in substantial part. Remaining secondary dialogs, player overlays, updater diagnostics and some user-facing descriptions still include English literals; this is not full translation coverage.
- Android API 33+ has per-app locale framework integration; on older Android versions POSTLAIN owns its local selection and defaults to English. Locale and region are independent, while preferred audio/subtitle tracks are distinct media settings for the native Media3 player.
- Locale revisions, pseudo-locale string stress tests, ICU MessageFormat on Android, RTL awareness, script font fallback, and localized boot warnings are in place; actual right-to-left layout mirroring, locale-specific font visual QA, large-text accessibility and full language translations remain acceptance gates.
- Cloudflare Worker source lives in cloudflare/lingua/worker.mjs, deploy target postlain-lingua, service URL https://postlain-lingua.postlain-music.workers.dev. It serves catalog inventory without needing secret, but signed pack responses return HTTP 503 while Cloudflare Secret LINGUA_SIGNING_KEY is not configured. Private signing keys must never enter GitHub. Its public SPKI trust anchor is fixed in AndroidLinguaPackUpdater; changing it requires an authorized key rotation plan.
- Signed pack client uses HTTPS-only origin allowlisting, size limits, SHA-256, Ed25519, version/hash downgrade defenses and staged disk persistence. It must reject updates if cryptographic providers are unavailable. Android's platform Ed25519 Signature provider may be absent below API 33, so remote pack support on API 29-32 needs compatible audited provider or must stay disabled.
- CI verifies catalog parity, Ed25519 package semantics, fallback, Android wiring, and Cloudflare Worker response signing. CI PASS is not an Android physical-device PASS.
- Production acceptance requires an independently secured signing-key provisioning, signature rotation/backup plan, actual on-device end-to-end update, RTL screenshots, accessibility checks, cross-device compatibility, and full translation audit.
