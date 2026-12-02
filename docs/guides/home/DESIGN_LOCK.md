# POSTLAIN HOME REBORN: APPROVED DESIGN LOCK
Date: 2026-11-29 | Source: user's third reference screenshot (Honkai: Star Rail cinematic console composition).

## Non-negotiable visual reference
The **third screenshot** in the user review is the target composition, not an inspirational mood board. The first screenshot (flat Android app cards) and second screenshot (grey Android update box) are specifically rejected.

### HOME
- Fixed navigation: **HOME / CINEMA / LIBRARY / SYSTEM**. Cinema must never be removed or hidden.
- Preserve the unique metallic POSTLAIN P emblem. Game artwork occupies the whole scene when a verified, real game image is supplied or available from an Android application banner.
- Top-left editorial hero: selected game, spacious letter-spacing, short metadata, prominent Play and adjacent More action. The game's genuine promotional art or user-selected image gets priority; never invent promotional imagery from an icon or misidentify a game.
- Horizontal cinematic carousel: actual icon takes approximately one third of the tile. Rounded icon; tile background samples the outer icon edge when no banner is available. A WHITE Play Store icon must retain a white/near-white tile, never grey. Genuine banners and SAF-picked art can cover the tile under a legible title veil.
- Selected tile uses synchronized surface and outer focus ring scaling, layered light bloom, subtle reflection and depth. The ring must sit OUTSIDE clipping; never revert to a thin line under the tile.
- Header includes original P, POSTLAIN, four tabs, factual Wi-Fi/controller/battery indicators and clock. Footer has clearly legible controller navigation hints.
- No cheap all-purple generic ribbon wallpaper, no blown-up icon blurred to fake a real game screenshot. Empty-game fallback is atmospheric, game-color matched.
- Motion: carousel focus and hero in coordination; selected artwork transitions by crossfade; handle reduced-motion setting. Controller/touch interaction and focus restoration must work.

### SYSTEM UPDATE
- Replace POSTLAIN-owned plain Android AlertDialog with the same dark premium console language. Exact agreed sections: POSTLAIN / SYSTEM UPDATE, Update available, current/new build, verified SHA-256 status, Later, Download & Install.
- Loading, total bytes when known, speed, checksum verification, installation status and errors/retry must be visible in that UI.
- Preserve genuine verification (release source allowlist, SHA-256) and Android PackageInstaller; Android OS security consent remains OS-owned and must NOT be disguised or bypassed.
- Preserve OTA APK signature, preferences and update-in-place path.

### Architecture and acceptance gates
- Keep the current modules separated; do NOT create duplicate Gradle modules or change Cinema, Library, GPU, storage or updater release pipeline without a concrete reason.
- Build SUCCESS alone does not mean visual acceptance. Compare side-by-side screenshots **on TECNO KL7** with this locked reference including icon-white, icon-green, artwork-present and no-artwork states.
- Check FPS, dropped frames, controller navigation, focus ring clipping, animation transitions, RAM cache and OTA installation on the physical device. Target 60 FPS, not a claim of measured performance.
- If a game has no real banner or chosen artwork, explain that visual parity with the artwork-based concept is blocked; do not call a generic gradient exact fidelity.
- No release milestone marked visually complete without evidence from an actual device screenshot.

## Scope
Only the approved HOME visual-engine plan, header/footer indicators, and SYSTEM UPDATE visual treatment. Do not remove CINEMA or change other user-approved UX.


## Latest requirement: visual-only cards and crisp native rendering
- Game cards contain artwork or a centered rounded icon only. No TextView labels inside the card.
- Full-resolution user artwork uses CENTER_CROP; generated atmospheric fallback cannot be represented as game key art.
- GPU-driven smooth waves and surface glow live behind console content; hero carries title and metadata.
- Game Hub must not push the rail so far upward that game tiles are cut into the hero actions.
- Native TextView and Canvas vector strokes remain high-DPI; 60 FPS is a target requiring device measurement.
