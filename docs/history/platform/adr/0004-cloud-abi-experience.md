# ADR-0004 · Cloud schema and Experience ports remain independent of runtime executable updates

Status: ACCEPTED · 2026-11-30

Decision: LINGUA and PRISM expose live language/theme IDs behind semantic ports. Keep their existing engines instead of duplicating translation and design-token logic. Cloud endpoints must be explicitly trusted HTTPS origins and data-only firmware requires a separate **cryptographic verification result**; POSTLAIN updates never interpret a remote data file as DEX, script or native binary.

The CloudBoundary Java contract is not a signature verifier, CDN or release system. Existing Android verifiers and Cloudflare Workers remain authoritative until future versioned adapters replace them. Android PackageInstaller and Windows installer rules are distinct and cannot be bypassed via Worker messages.

Alternative rejected: a single app-specific updater/download engine running arbitrary remote code. Future backend synchronization can be added through explicitly authorized opt-in services.
