# ADR-0001 · Portable Java 17 contracts before framework replacement

**Status:** ACCEPTED for GEN01 Phase 02 contract layer, 2026-11-30.

## Context
POSTLAIN currently includes portable Java CORE PRO+, PRISM and LINGUA with independent JDK tests and an Android Activity host. A full rewrite to Rust or Kotlin Multiplatform would be speculative without concrete Windows/Android benchmark evidence.

## Decision
Build a small Android-SDK-free Java 17 `platform/core`, with provenance-based capability evidence, deterministic module lifecycles, forward-only versioned state, typed host ports and opt-in signed-data cloud boundary. Test on an ordinary JDK and mock host. Keep Android build and private Mali/PanVK backend separate. Integrate the Android host with thin adapters and preserve the installed package.

## Consequences
- Portable Java source is not evidence of working iOS binaries. iOS cross-platform FFI is a later decision.
- Cloudflare config cannot update executable code. Installers and runtime upgrades follow each OS.
- No root, silent permission grants, secret copying, background services or new paid cloud resources.
- Phase 03 will benchmark Rust/C ABI/KMP and desktop UI before locking a long-term toolchain.
- Preserve existing `POSTLAIN_RULES.md`, package ID, in-place upgrade signing identity and one APK workflow.
