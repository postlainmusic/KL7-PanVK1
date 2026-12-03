# Workflow directory map
- `android-build.yml`: the one owner-approved Android-only CI. On source changes, fetches actual two-commit history, runs `repository_intelligence.py --base HEAD^` and Android build-preflight tests before distribution tests, all native CMake/CTest, Gradle APK compile/signature verification and GitHub artifact upload. Only the verified latest successful main commit is eligible for OIDC-backed R2 developer preview publication.
- Do not add new workflows to solve local component or rules checks. CI does not replace hardware validation.
