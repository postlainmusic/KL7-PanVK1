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
