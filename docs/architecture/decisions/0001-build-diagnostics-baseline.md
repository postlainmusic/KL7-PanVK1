# ADR 0001: Offline build and diagnostics baseline

Status: Accepted as initial technical implementation (2026-12-03). Product architecture remains PAMA.

## Context

The repository currently contains documentation and research but no runnable Launcher, native CMake targets, Android Gradle build, Windows package or approved GitHub Actions workflow. Optimizing nonexistent compile tasks or recording guessed APK build times would be misleading.

## Decision

Start with two small Python-standard-library development tools and their tests:

1. An offline conservative C/C++ include dependency guard that verifies known layer boundaries, detects real include cycles between logical components and emits JSON to enable later automation. Empty source trees explicitly report a no-source baseline.
2. A local command timing probe that measures real monotonic elapsed time and propagates process exit status. The developer must supply an actual command. JSON output is optional and local; it can contain private command arguments/paths.

Avoid CI workflows, fake Launcher scaffolding, placeholder ABI/source folders, unneeded Gradle modules and dependency-heavy frameworks. When first real Foundation C++ files/targets appear, extend dependency analysis to their actual compile/link graph and time cold/warm builds. Workflows require separate owner authorization under PROJECT_RULES.md.

## Rejected options

- Creating an entire Android/Windows build pipeline before any application sources exist: no meaningful artifact or performance baseline.
- A fake CMake target returning success: creates incorrect confidence about product compilation.
- Per-folder plugins and shared libraries: increases packaging/link overhead before real measurements.

## Consequences / verification

The checks are useful today for their actual limited scope, but **do not** prove the complete PAMA DAG, JNI/Gradle correctness, Windows build correctness, runtime performance or APK build speed. Six local unit tests confirm the tooling behaviors. No CI or device tests are claimed.
