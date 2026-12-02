# POSTLAIN Hybrid Engine: execution and evidence

## Delivered in this change
- Read-only Termux/Linux indexer: SQLite incremental database, bounded header sampling, optional unencrypted RPF7 table of contents, optional streaming SHA-256, symlink avoidance and JSON summary.
- Android SAF scanner integrated into the existing GTA V Game Hub Options. It exports a bounded manifest under POSTLAIN_LAUNCHER/Analyzer/Reports where permitted.
- Cloudflare Worker source and D1 schema for authenticated, metadata-only reports.
- Synthetic regression tests for incremental scan, deletion, limits and symlink safety.

## Reality checks
- No actual 64 GB GTA V assets were supplied to this build environment.
- RPF archive *payload decoding*, shader conversion, GTA V RAGE scripting, physics, missions, and playable engine are **not implemented** by this commit.
- The prior personal-engine import remains in place so the existing workflow is not silently broken; it is **not** POSTLAIN's own engine and must not count as an engine pass.
- Third-party libraries ragekit, CodeWalker, and others must not be copied into a commercial build before verifying exact licenses and target support.
- Game data is read-only. No game assets or source binaries are uploaded to GitHub or Cloudflare.

## Termux
Install Python (Termux: `pkg install python`) and grant storage access (`termux-setup-storage`).
```sh
python tools/postlain_analyzer/analyzer.py scan "$HOME/storage/shared/POSTLAIN_LAUNCHER/Games/GTAV"
python tools/postlain_analyzer/analyzer.py scan "$HOME/storage/shared/POSTLAIN_LAUNCHER/Games/GTAV" --full-hash
python -m unittest discover -s tests -p 'test_postlain_analyzer.py'
```
The first command only reads up to 32 bytes per file. Full hash streams each file but does not decode RPF. For unencrypted RPF7 TOC:
```sh
python tools/postlain_analyzer/analyzer.py scan "$HOME/storage/shared/POSTLAIN_LAUNCHER/Games/GTAV" --rpf-toc
```
Open/AES/NG encrypted archives are detected but not decrypted. Archive entry names are indexed in a **local** SQLite table, never uploaded to Cloudflare. A report is saved in `~/.postlain-analyzer/report.json`.

## Cloudflare
Deploy `cloudflare/postlain-analyzer/worker.mjs` as a separate Worker, with D1 binding `ANALYZER_DB`. Apply `cloudflare/postlain-analyzer/schema.sql`, set secret `RESEARCH_TOKEN` (never commit it), and verify `GET /health`. Secure uploads from Termux:
```sh
export POSTLAIN_RESEARCH_TOKEN="set-in-private-terminal"
python tools/postlain_analyzer/analyzer.py upload --endpoint https://YOUR-WORKER.workers.dev
```
Cloudflare sees only counts and signatures, not file names or archive contents. This protocol is for diagnostics, not remote execution, and needs a separately configured private token.

## Acceptance gates
1. Offline synthetic parser tests pass.
2. Android APK build passes.
3. Android SAF full-file inventory on KL7 completes without ANR or incorrect permissions.
4. RPF archive index parser independently validated on real android[a-w].rpf.
5. Resource decoding and 3D render on KL7 verified with screenshots and GPU logs.
6. Gameplay gate only passes after native runtime, real world rendering, player control, scripts and save/load are demonstrated on-device.

Completion of gate 1 or gate 2 cannot be reported as GTA V playable.
