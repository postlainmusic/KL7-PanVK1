# POSTLAIN build rules

**Current baseline is NOT BUILDABLE**. The main branch intentionally has no Android application source, GPU driver implementation, Gradle/Meson projects, tests, or GitHub Actions workflows.

Future build architecture requires an explicit separate instruction. Build Android APK and KL7-specific GPU tooling independently. Selectively rebuild changed code only after dependency checks, verify artifact integrity and real device compatibility, and never treat a successful CI job as game/driver validation.

Do not recreate the old workflows during repository cleanup. No PC build workflow. Follow security, signing, privacy and source-license rules.
