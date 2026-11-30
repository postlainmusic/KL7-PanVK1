# ADR-0002 · Evidence-based capabilities and optional host ports

Status: ACCEPTED · 2026-11-30

Decision: a host advertises **observed** scoped capabilities with status, provenance and human-readable reason. On probe errors, universal registry invalidates rather than keeping potentially stale AVAILABLE state. Core never asks for runtime permissions or assumes device privileges. Operations that are not available return structured statuses and reasons through typed PlatformPorts.Result.

Android mapping: `AndroidUniversalPlatformHost` adapts `AndroidCapabilityProbe` evidence already collected by `AndroidCoreProBridge` instead of duplicating permission probes. No `QUERY_ALL_PACKAGES`, Accessibility, root service, GPU clock or silent installer rights are added.

Alternative rejected: single `isAndroid` / `isWindows` switches scattered across UI and use-case implementations.

Testing: immutable registry, unknown fallback, invalid/mismatched capabilities, mock host exception, read-only Android integration through existing builder. Platform-specific feature behavior requires physical host testing.
