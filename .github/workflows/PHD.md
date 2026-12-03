# Workflow map

- `android-build.yml`: approved Android APK build on changes to Android/native dependencies and manual dispatch; provisions Java/SDK/NDK/Gradle, runs real APK verification and uploads the 7-day debug artifact.
- Keep a single APK workflow; changes must be tested from actual workflow jobs, and log failures must be repaired before success claims.

- Opt-in preview now verifies and publishes deterministic JSON manifest alongside correctly named APK asset; distribution policy Python tests run within existing build job.

- Builds the new native signed-lease policy C host test before Android SDK provisioning; still a single workflow.
