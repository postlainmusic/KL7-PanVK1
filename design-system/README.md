# POSTLAIN EXPERIENCE

Source of truth: contract.json -> generated ExperienceTokens -> platform-neutral ExperienceLayout -> Android and Windows native views. CORE PRO+ remains separate. PRISM and LINGUA continue to own theme and language. Platform-specific services remain native. Run python3 ci/verify_ui_sync.py --generate after changes to the contract.

Implemented: shared navigation sizing, HOME rail metrics and adaptive library grid geometry; both hosts compile the same Java module. Windows navigation is centered and content-sized. The Windows preview is not yet production parity; player, artwork, persistent collection, adaptive screen composition and full visual/physical input validation remain outstanding. Future platform renderers are not implemented. No Cloudflare protocol or signing changes are needed for layout changes.

Shared Experience paths trigger Android and Windows build. Windows-only source and packaging changes do not trigger Android builds unless another shared/Android path changes. UI sync runs source and executable geometry tests. Visual acceptance still requires comparable actual renders at multiple viewports.

ExperienceFocus now owns edge-push rails and directional index movement. Android HOME and Windows HOME use the same edge policy; Windows controller uses the shared grid navigation. Windows starts borderless at monitor bounds and F11 switches window mode without terminating the updater/runtime. CI exercises fullscreen and F11 and captures fullscreen evidence. Physical controller and monitor/taskbar validation remains required.

ExperienceScene shares the cinematic scrim and HOME geometry. Windows persists explicitly selected entries and user-selected artwork, displays actual art on HOME and gallery, provides search and removal, and keeps source files intact. SYSTEM uses the Android product contract for group names and order. Windows Preview shows Appearance & Sound, Language & Region, and Updates & Support for the controls implemented on desktop. Complete Cinema/player, startup motion/audio, and device UI acceptance are still outstanding.

SYSTEM messages under `lingua/system/` are packaged with both apps. An updated signed LINGUA catalog can provide a translation for the same key. Missing keys fall back to the packaged messages.
