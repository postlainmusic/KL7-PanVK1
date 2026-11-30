# CINEMA 2.0 | Two-goal Android acceptance contract

Target: POSTLAIN Android APK, TECNO KL7 (Android 14). Windows build is paused. This record describes implementation acceptance, **not** a claim that physical visual review has passed.

## GOAL 01: Netflix-inspired POSTLAIN browsing surface

- The exact P asset and global HOME | CINEMA | LIBRARY | SYSTEM top shell remain unchanged.
- Browse screen uses compact 88-design-unit icon rail; focus expands rail to 255 units, without a permanent one-third-width column.
- Cinematic hero uses real selected YouTube thumbnail or local video artwork behind a left-to-right readability gradient, never a fabricated Netflix title/card.
- Metadata is sourced from official YouTube Data API via existing Cloudflare Worker or actual local files; no invented 4K, HDR, Netflix account state or playback rights.
- Featured title allows two lines and clips cleanly; other metadata uses ellipsize. Thumbnails remain 16:9 and cards preserve channel/duration/focus.
- Category navigation, native local SAF video gallery, search, history and playback return position must survive.
- PRISM/LINGUA/CORE PRO+ integrations must not be bypassed. No new platform permissions, native driver or signing identity changes.

### Pixel visual review / non-negotiable device gate

Compare a captured **running APK screenshot** at 1536×681-like landscape against the approved concept. Check:
1. Official P silhouette and centered global tabs; no duplicate title bars.
2. Rail compact by default; expanded rail never obscures the selected video.
3. Hero artwork covers the right of the feature region with legible foreground, no text collision with system HUD.
4. No cropped character mid-word or clipped thumbnail, no excess blank columns.
5. 16:9 cards, distinct Focus indication, scroll in horizontal rows and vertical category lanes.
6. Local, search, loading, error and offline states visually coherent.
7. 3 layout sizes, two supported languages, touch and EGP7601 controller.
8. User approves resemblance to the reference after **real screenshot** inspection, not AI render.

A passing Java/Gradle build **does not** satisfy this gate.

## GOAL 02: official YouTube immersive player

- YouTube playback uses the **official** IFrame Player API in Android WebView with `controls:1`.
- POSTLAIN's native player controls, headline, controller-hint footer, global tabs and HUD are **hidden** during YouTube playback.
- No CSS/JS injection into embedded YouTube UI, no mobile-to-TV user-agent spoof, no claim of native Leanback support.
- YouTube owns title, subtitles, quality menu, ads, branding, seekbar and settings. YouTube's device-specific rendering cannot be replaced or forced to the smart-TV UI.
- A/B/Back exits; media play/pause and trigger seek use documented API; D-pad/Enter remain available to the official player.
- WebView fullscreen custom view is handled; exiting restores CINEMA workspace and focus.
- Player errors, restricted embeddings and network loss must leave recoverable UX without covering required player UI.

### Playback device acceptance

Run a public embeddable video on **physical KL7**:
1. Verify exactly **one** set of transport controls; launcher header never reappears during playback.
2. Try D-pad, A, B, media buttons, L2/R2, YouTube caption/speed/quality menus.
3. Verify black-frame, buffer, forbidden-embed, offline and back-to-card cases.
4. Verify startup measurement from POSTLAIN_CINEMA logcat and session resume.
5. Validate YouTube branding/ads remain unobstructed.

## Cloudflare boundary

Existing `postlain-cinema-api` Worker remains the discovery backend. Preserve server-held `YOUTUBE_API_KEY`, quota caching, normalized metadata, API errors and request limits. Full video playback is not streamed through the Worker. **No production Worker deployment required** for layout/player-only modifications.

## Delivery gate

- Static source tests and Android compile: automated in POSTLAIN BUILD.
- Screenshot/visual comparison and hardware controller test: manual KL7 verification, explicitly **pending until evidence exists**.
- Release 100% only when both goals' mandatory runtime and visual checks have passed.
- The Android dev APK can be published as a test build with known pending QA; do not label it final/production-approved.
