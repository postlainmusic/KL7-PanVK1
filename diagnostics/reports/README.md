# POSTLAIN diagnostic reports hub

**Read before any code task:** [latest.json](latest.json), recent [diagnostic Issues](https://github.com/postlainmusic/KL7-PanVK1/issues?q=is%3Aissue+POSTLAIN+DIAG), and relevant approval status (Issue #18). Empty reports ≠ healthy device.

Existing Android logger stores logs under `/storage/emulated/0/POSTLAIN_LAUNCHER/launcherdata/Logs/` and private `postlain-diagnostics/`. Paired-device reports travel through the existing Cloudflare diagnostics Worker and GitHub Issues; the Android scheduled CI relay handles queued entries.

This **public** repository only versions redacted **metadata** (issue number, type, state, update time, issue URL). It never copies raw Issue bodies, device identifiers, private paths, tokens, tombstones, game files or personal logs. Raw log archival would require private storage, explicit retention and access controls.

The existing Android scheduled job runs `ci/sync_diagnostic_reports.py` and only creates a commit if its index actually changes. It scans the 100 latest updated Issues, not all historical records. Read the related Issue for evidence; a missing Issue or report is **NOT TESTED**, not a PASS. No extra workflow is created.

**Schema 2:** `device_evidence_state: NOT_IN_PUBLIC_INDEX` replaces the misleading `device_verified: false` flag. This file is an Issue metadata index only and can never attest real device behavior. The independent source-quality gate validates the redaction contract and negative privacy cases. Device qualification requires a separate authenticated test evidence record; none is yet established.
