# POSTLAIN GEN01 · Phase 07 Windows Developer Preview

**Status: IN PROGRESS.** The existing JDK app-image remains a developer preview; this phase does not claim native game compatibility.

## Implemented slice / Phần đã triển khai

- Windows Library discovers Start Menu shortcuts and installed Steam manifests, with explicit Add for a user-selected shortcut or executable. The user launches only an item they select.
- Windows Cinema lets the user choose one folder and lists common local video formats from that folder only. Playback opens the OS-associated player; the launcher does not crawl the disk or upload filenames.
- System exposes fullscreen toggle and F11; Escape exits fullscreen first, then returns to Home.
- The packaged Windows smoke fixture exercises shortcut/Steam discovery and local-media filtering without reading runner user data.
- Android remains on its existing Library/Cinema experience; its build continues in CI. Platform-specific layouts and playback adapters are expected, while catalog/navigation semantics remain shared.

## Acceptance / Nghiệm thu

- Windows x64 app-image and smoke regression: pending for this revision.
- Android regression build: pending for this revision.
- User screenshot confirms Phase 06 Windows Home navigation in Vietnamese at a wide desktop size.
- Native Windows controller discovery/input: OPEN; no controller library or attached device has been validated.
- Windows local playback on a physical desktop: OPEN.
- Production Windows installer, signing, update manifest and rollback belong to Phase 09.

