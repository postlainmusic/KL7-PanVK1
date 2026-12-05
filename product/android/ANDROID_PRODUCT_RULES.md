# Android Product Runtime Rules
- All native Product Host, Experience, UI and Surface calls are owner-thread serialized.
- Start once at the first nonzero surfaceChanged, never on surfaceCreated. Recreate on size changes.
- Release each acquired ANativeWindow only after Experience surface detach, including failed startup.
- Presentation is direct CPU RGBA8 lock/unlockAndPost; never simultaneously draw Android Canvas onto the same Surface.
- Clamp render resolution by display aspect to bound CPU/RAM. UI input coordinates must scale with render dimensions.
- Provide visible error state and Android log for startup, attach, frame and lifecycle failures; never silently close.
- Only persist offline-first onboarding after actual Continue activation; no fake sign-in or root.
