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
- [Windows x64 POC](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363209724) passed its build and packaged smoke check.
- [Universal architecture](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363209629), [LINGUA](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363209648), and [platform audit](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363209655) passed.
- [Android APK build and validation](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46363523707) passed on the guard-fix revision.
- Physical Windows keyboard and Android visual/input acceptance: pending. CI compiles and checks contracts but cannot confirm focus behavior on a real Windows window or compare the Android runtime screen. Phase 06 remains open until that comparison is reviewed.
- Physical Windows keyboard/controller and Android visual/input acceptance: pending. Phase 06 remains open until Android and desktop regression evidence is reviewed.

