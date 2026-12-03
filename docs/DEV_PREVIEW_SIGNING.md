# Developer Preview APK signing continuity

**Status:** CI supports optional stable, owner-controlled PKCS12 signing. It is **not yet configured** merely because this document exists. Commercial signing is separate and never uses a developer key.

## Why
An Android APK can replace an installed package only when package identifier, signing lineage and permitted version progression are compatible. The previous two debug-signed builds were independently examined: their APK v2 signing certificate SHA-256 fingerprints differed. Reusing the same package name is NOT sufficient. Do not uninstall or erase app data to manufacture a successful test.

## Secure one-time secret provisioning
Generate and safely back up a **developer-only** PKCS12 key outside GitHub/Cloudflare. Store its contents and password in the repository's GitHub Actions secrets, not in commits, artifacts, chat logs, issue comments, source archives, Pages Functions, or the public R2 download bucket.

- `POSTLAIN_PREVIEW_KEYSTORE_B64`: base64 encoding of the binary PKCS12 file.
- `POSTLAIN_PREVIEW_KEYSTORE_PASSWORD`: PKCS12 store/key password (same for both).
- `POSTLAIN_PREVIEW_KEY_ALIAS`: exact PKCS12 alias.

The existing single APK workflow verifies all three fields, checks the key with `keytool`, places it in runner temporary storage with mode 600 and injects signer settings only into that run. A partially configured set fails closed. If no secrets exist, the developer APK still builds with the runner's ephemeral debug signer, **but update-in-place is not guaranteed**.

Always use a different, separately protected signing certificate for commercial Stable. Never copy the old backup app's developer keystore: old application signing rights must not spread across services. This requirement overrides convenience and eliminates key leakage into the Launcher repository.

## Acceptance, not claims
1. Verify two consecutive CI APKs both carry identical signing certificate fingerprints using Android apksigner.
2. Verify newer versionCode and identical `com.postlain.launcher.dev` package ID; secure defaults and update permission remain explicit.
3. Install the first new signed developer APK on a disposable test instance. Install the next APK as an *update*, using OS consent. Confirm package data and preferences survive.
4. Test interrupted download, corrupted APK, wrong cert, wrong package name, version rollback, user rejection, low storage, and recovery after restart.
5. Record KL7 evidence only from a physical device. Do not claim an existing ephemeral-signed installation can be updated with the newly provisioned signing identity; Android prevents this.
6. Until these checks pass, never mark automatic update as 100% or promote to Stable.

Additional guarantees: Cloudflare distribution holds immutable SHA-256-bound developer APKs only, and `launcher.postlain.com` is a download/marketing surface, not a browser Launcher.
