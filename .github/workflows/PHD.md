# Single approved Android APK workflow
- `android-build.yml`: push changes to actual Android/native/identity/distribution sources (or manual dispatch); sets up Java/SDK/NDK/Gradle; runs distribution and C host identity tests; builds/verifies APK and stores a 7-day CI artifact.
- `publish-preview` depends on successful build. It checks that the exact commit still heads main, computes SHA-256 and manifest from real artifact bytes, obtains a short-lived GitHub Actions OIDC token and POSTs the APK to authenticated POSTLAIN Pages Functions for immutable R2 upload/pointer update. No GITHUB_TOKEN release publication or Cloudflare API token is needed.
- A public download is only advertised after R2 publication succeeds; this is a developer debug package, not a production release. Failed upload does not delete or replace previous downloadable bytes.
- Do not add one-shot, Windows or GPU workflows here without owner approval.
