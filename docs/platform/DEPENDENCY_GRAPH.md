# GEN01 Phase 01 · Android Module Dependency Graph

Extracted from checked `build.gradle.kts` source at baseline. Canonical CI report is produced by `tools/platform_audit.py`, which also rejects dependency cycles.

```text
:app --> core, home, cinema, library, system, data
  core --> boot, background, audio, ui, storage, updater
    background --> artwork
    updater --> ui
  home --> core, artwork
  cinema --> core
  library --> core
  system --> core, gpu
  artwork, audio, boot, data, gpu, storage, ui: no internal deps
```

| Gradle module | Direct project dependencies | Third-party libraries observed |
| --- | --- | --- |
| artwork | none | none declared |
| audio | none | none declared |
| background | artwork | none declared |
| boot | none | none declared |
| cinema | core | DocumentFile 1.1.0, Media3 1.5.1, LibVLC 3.6.5 |
| core | boot, background, audio, ui, storage, updater | DocumentFile 1.1.0 |
| data | none | AndroidX Room Runtime 2.8.5 |
| gpu | none | native driver via app |
| home | core, artwork | none declared |
| library | core | none declared |
| storage | none | DocumentFile 1.1.0 |
| system | core, gpu | none declared |
| ui | none | none declared |
| updater | ui | none declared |

**Risk:** `ConsoleHost` is an Android Activity placed in core, so feature modules are coupled to Android view semantics. First define a UI-independent host contract and retain an Android adapter while extracting logic. The current graph is acyclic according to source/CI checks; no change to Gradle files in Phase 01.
