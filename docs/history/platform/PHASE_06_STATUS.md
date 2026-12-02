# POSTLAIN GEN01 · Phase 06 Experience Engine

## Delivery / Phạm vi

The Windows preview now opens into the same four primary sections as Android: Home, Cinema, Library, and System. Both hosts use the shared LINGUA catalogs and CORE PRO+ session state. Windows moves between sections with the visible navigation buttons, Ctrl+Tab / Ctrl+Shift+Tab, and Esc; its navigation reflows from a side rail to a top row on compact windows. Native Swing controls provide keyboard focus and accessible names. Android shoulder-button navigation now reduces through the same portable section-navigation contract used by the Windows keyboard adapter.

Windows System retains the existing offline language preference and diagnostics. Home, Cinema, and Library are clearly labeled preview surfaces; installed Windows games and native Windows controller discovery remain Phase 07 scope. The Windows UI uses the established PRISM palette and no ambient animation, so it does not add motion when the host has no reduced-motion signal.

Windows-preview opens in the same four main sections as Android: Home, Cinema, Library and System. Both hosts share the LINGUA catalogs and CORE PRO+ session state. On Windows, use the visible navigation buttons, Ctrl+Tab / Ctrl+Shift+Tab or Esc; navigation changes from a side rail to a top row in compact windows. Native Swing controls expose keyboard focus and accessible names. Android shoulder-button navigation now uses the same portable section-navigation contract as the Windows keyboard adapter.

System on Windows keeps offline language preferences and diagnostics. Home, Cinema and Library are labeled preview surfaces; finding installed Windows games and native Windows controller discovery remain in Phase 07. The Windows UI uses the established PRISM palette and adds no ambient animation, so it does not introduce motion without a host reduced-motion signal.

## Acceptance / Nghiệm thu

- Shared navigation reducer: implemented for next, previous, and back section actions.
- Android: existing four-section navigation remains; controller shoulder-button section changes use the shared reducer.
- Windows: shared four-section shell, LINGUA labels, responsive navigation placement, accessible native controls, and keyboard section navigation implemented.
## GitHub acceptance / Nghiệm thu GitHub

The Phase 06 automated implementation gate passes. Its shared reducer test covers controller/keyboard next and previous, wraparound, Back, and key-release behavior. The source regression guard checks the Windows responsive breakpoint, visible focus/navigation hooks, and Android shoulder-button mapping.

- [Windows x64 POC](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363209724) passed the packaged build and smoke check.
- [Universal architecture and shared input contract](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46365156341) passed.
- [Android APK build and validation](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46365156386) passed.
- [Platform audit](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363843043) passed.

The user later provided a Windows screenshot showing the Home section, all four navigation labels, visible focus and Vietnamese text at a wide desktop size. This confirms that rendered desktop layout for that capture.

## Physical-device follow-up / Kiểm tra thiết bị thực

GitHub CI does not confirm the rendered window on a physical Windows desktop or compare the launcher on a TECNO KL7. Those device observations remain unverified and should be recorded separately; no device-only claim is made here.
- The user-provided Windows screenshot now confirms the wide Home layout and Vietnamese labels. Android physical comparison and controller/focus operation remain device follow-ups.

