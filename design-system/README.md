# POSTLAIN EXPERIENCE

Source of truth: contract.json -> generated ExperienceTokens -> platform-neutral ExperienceLayout -> Android and Windows native views. CORE PRO+ remains separate. PRISM and LINGUA continue to own theme and language. Platform-specific services remain native. Run python3 ci/verify_ui_sync.py --generate after changes to the contract.

Implemented: shared navigation sizing, HOME rail metrics and adaptive library grid geometry; both hosts compile the same Java module. Windows navigation is centered and content-sized. The Windows preview is not yet production parity; player, artwork, persistent collection, adaptive screen composition and full visual/physical input validation remain outstanding. Future platform renderers are not implemented. No Cloudflare protocol or signing changes are needed for layout changes.

Shared Experience paths trigger Android and Windows build. Windows-only source and packaging changes do not trigger Android builds unless another shared/Android path changes. UI sync runs source and executable geometry tests. Visual acceptance still requires comparable actual renders at multiple viewports.
