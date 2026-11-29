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
