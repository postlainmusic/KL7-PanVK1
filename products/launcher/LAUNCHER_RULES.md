# Native Launcher rules
- Own only native Boot/Home/Library/System state, focus/navigation and scene commands. Do not reimplement Experience rendering, Foundation jobs or Controller activation.
- Native catalog readiness is explicitly signaled by Android's lawful MAIN/LAUNCHER scan (including a genuine empty result). Boot cannot reveal a fake empty Home before this signal; no fabricated installed games, launches or saves. `SELECT` opens native preview on Home or Library, never launches external apps.
- A session preference for reduced motion stops reference focus-highlight pulse animation. It is not a persisted OS setting.
- Never replace the protected original silver P brand asset with a generated icon. Reference visual shapes are NOT approved final UX/artwork.
- Caller serializes Launcher calls on one thread, controls frame ownership and verifies surface size.
- Treat portable API as an initial C99 table, with future ABI changes versioned/verified. No root or OS privilege assumptions.
- One genuine `launcher.session` module registers the Launcher state in Foundation service discovery and unregisters it on shutdown. Views must not be registered as fake feature modules.
