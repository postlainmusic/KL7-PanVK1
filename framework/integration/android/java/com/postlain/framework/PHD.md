# Android framework services map

- `PostlainAndroidFramework.java`: event-driven lifecycle/permissions/scoped document intent and user-consented external app launch.
- `PostlainTextServices.java`: Android ICU plural/grapheme and actual Paint shaping run measurement + safe BiDi wrapping.
- `PostlainAndroidAccessibility.java`: Virtual UI nodes exposed via a host-provided Android AccessibilityNodeProvider, no AccessibilityService.
- `PostlainSecureStore.java`: AES-256-GCM app-owned no-backup storage using Android Keystore and per-key AAD.

- `PostlainAndroidAudioFocus.java`: actual public AudioManager focus request and loss observation with explicit owner teardown.
