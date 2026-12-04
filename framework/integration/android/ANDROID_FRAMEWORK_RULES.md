# Android Framework adapter rules

Use Android public SDK and host-owned lifecycle/consent only. No root, hidden permissions, private file paths, AccessibilityService registration, screen capture or app shell. Virtual `AccessibilityNodeProvider` must be attached by an authorized View. Plaintext secrets never flow to logs/analytics, secure files use non-exportable Android Keystore keys. Android ICU, shaping and accessibility require app-host integration before claiming real runtime verification. Never infer OS permissions.
