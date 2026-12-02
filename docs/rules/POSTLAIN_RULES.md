# POSTLAIN LAUNCHER rules

**Branch:** main. This repository is a preserved research/design baseline, not a buildable APK.

## Mandatory principles
- Work on main only. No new branches, no force push, no rewriting history.
- Keep all original KL7 GPU measurements, device characteristics, Vulkan and kbase studies, recorded errors and benchmark outcomes, sanitized diagnostic reports, design/branding files, screenshots and feedback. Never delete physical phone data or POSTLAIN_LAUNCHER/Games.
- Historical documentation under docs/history is evidence of old work, not proof of currently implemented code.
- New source, independent GPU driver builds and GitHub Actions workflows require a separate explicit build task. Do not restore the old Gradle, Mesa, PanVK, shaders, tests or CI source automatically.
- Support non-root Android and official OS permission/installation constraints. Keep stock Vulkan fallback and banking-app compatibility.
- Respect licenses, privacy, signing, diagnostics and real-device verification. Do not treat loading a library or CI success as real gameplay.
- Use one focused fast-forward commit per coherent change and verify GitHub state after writes.
- Report separately: documented, implemented, compiled, tested, accepted and released.

## Current rules
- [Architecture](ARCHITECTURE.md)
- [Build](BUILD.md)
- [Design](DESIGN.md)
- [GPU and runtime](GPU_RUNTIME.md)
- [Security](SECURITY.md)
- [Acceptance](ACCEPTANCE.md)
- Domain engineering rule documents in this folder remain requirements, not claims of active implementation.
