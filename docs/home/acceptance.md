# POSTLAIN Home acceptance criteria

Source-integrated: adaptive icon-only hero if artwork missing, automatic Android app/activity banners, user-approved SAF artwork, GPU/Canvas glass, focus ring outside clipping, reflection, audio fallback, Game Hub, Control Center, controller focus, volume and launcher-only brightness.

## Must pass on TECNO KL7 before calling Home finished
- Compare Home to approved cinematic target with and without custom artwork. No static white rectangles, incorrect card spacing, visual clipping or Android modal dialogs in Home.
- Sound from speakers/headphones: Welcome chime, Home ambient, move/confirm/back; ensure MEDIA volume and navigation audio setting.
- D-pad / analog / e-DRA EGP7601: A, B, X, Y, L1/R1, L2/R2, Up/Down focus and Quick Control.
- Verify banner and user-art cases; rapid art selection changes; persistent SAF URI permission.
- Verify shader at Android 14 GPU path, frame timings (60 FPS target) and background pause.
- Confirm update-in-place and preference preservation.

**Not claimed:** global system brightness, non-root FPS boosting in other processes, licensed catalog artwork, trophy/total game time. CI verifies compilation, not visual/audio quality on device.
