# POSTLAIN | Project Rules

Scope: durable product boundaries and approved direction for POSTLAIN. This file does **not** approve a specific Core implementation.

## Product direction
- POSTLAIN is a multi-platform ecosystem. Development priority: Android first, followed by Windows, macOS, iOS, Linux and Web, subject to future owner decisions and platform constraints.
- Prioritize the console-style, landscape launcher experience first. Preserve the premium cinematic, minimal visual direction without copying copyrighted platform assets.
- Preserve the original metallic silver P branding at `assets/branding/appicon.png`.
- HOME, LIBRARY and SYSTEM are the initial console destinations. CINEMA is incomplete and must not be presented as a functioning player until implemented and validated.
- Support real device input and accessibility, including controller navigation and EGP7601 mapping/remapping when implemented. The current documentation-only repository has no working components.

## Architecture decisions are pending
- No Core, Core Control, service, component, plugin, platform adapter, language engine, theme engine or build system is approved merely by appearing in earlier discussions or documentation.
- Discuss and agree technical responsibilities and boundaries before implementation, one issue at a time.
- Favor portability, independent change surfaces and measurable build efficiency as goals, not unverified promises.
- Keep GPU/driver development isolated from launcher code and launcher APK builds.

## Product safeguards
- Android integration must respect non-root restrictions and user consent; becoming default HOME requires explicit user approval on the device.
- Protect user data and game files. Use official/authorized integrations for third-party media, services and app discovery.
- Offline-first and optional account are product direction; commercial trial/licensing and release architecture require separate approval.
- No arbitrary FPS, APK-size, startup, memory or CI-time promises. Measure on the actual target hardware before setting numerical targets.
- Build success, prototypes and mockups do not count as real-device product acceptance.

## References
- [Product and design specification](PRODUCT_AND_DESIGN.md)
- [Engineering rules](POSTLAIN_RULES.md)
- [Security and acceptance](SECURITY_AND_ACCEPTANCE.md)
- [Driver-only rules](../../driver_build_only/RULES.md)

Changes to these project decisions require explicit owner approval; record new decisions without silently overriding older evidence.
