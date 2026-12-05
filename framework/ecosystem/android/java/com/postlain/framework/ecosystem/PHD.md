# Android Ecosystem package

- `PostlainGoogleSignIn.java`: native account chooser, host backend OIDC token verification callback, no local login success assertion.
- `PostlainNotificationAdapter.java`: permission-aware OS notification delivery/cancel.
- `PostlainConsentedInstaller.java`: OS-managed Android package install intent, requires approved signed bundle and user consent.

- `PostlainNativeIdentityClient.java`: host-triggered HTTPS backend nonce -> native Google chooser -> bearer exchange; app-owned secure Keystore token and device identity.
- `PostlainSignedLease.java`: Ed25519 signature and strict issuer/audience/subject/device/offline-tier validation with public key pinned into signed app.

- Native phone start/confirm requires explicit user consent and a verified backend response, never local OTP acceptance. Logout clears Keystore bearer even offline and does not claim server revocation unless observed.
