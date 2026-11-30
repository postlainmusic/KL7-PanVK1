# GEN01 Phase 01 · Resolved Android Dependency Evidence

The **real Gradle 8.9 dependency resolution succeeded** on GitHub Actions [run 46347080007](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46347080007) at commit `8c369e3e9e73ce42ed6e33d0d45801a96d7bc320`. Source-only dependency declarations are not being substituted for dependency resolution.

Artifact `POSTLAIN-GEN01-Gradle-Dependencies`, ID `15344323809`, holds:

| Resolved configuration | Distinct coordinates in tree (approximate) | Important actual components |
| --- | ---: | --- |
| `:app:debugRuntimeClasspath` | 68 | Media3 1.5.1, Room 2.8.5, LibVLC 3.6.5, DocumentFile 1.1.0, Guava 33.3.1-android |
| `:modules:cinema:debugRuntimeClasspath` | 55 | Media3 1.5.1, LibVLC 3.6.5, DocumentFile 1.1.0 |
| `:modules:data:debugRuntimeClasspath` | 22 | Room 2.8.5, AndroidX SQLite 2.6.2 |

Counts are **unique Maven group:artifact entries parsed from the three printed dependency trees**, not approved SBOM components or APK bytes. Duplicate paths and Gradle version selection can occur. No unresolved `FAILED` entries in these reports.

## Portability / Compatibility implications

- `org.videolan.android:libvlc-all:3.6.5` is not a universal native media backend. Assess actual native linking, shipped license notices and platform-specific alternatives.
- Media3 and AndroidX Room have host integrations; the domain API should not import them.
- Kotlin stdlib selections vary by configuration (app resolved 2.1.20; cinema output includes 1.8.0). Do not merge configurations as though they were one classpath; verify ABI and consistent host dependency versions before extraction.
- Native Mesa/PanVK license obligations are **not** covered by Maven Gradle reports. An Android APK's actual packaged native libraries must be inventoried separately.

## Reproduction

The permanent GitHub Actions workflow `.github/workflows/postlain-platform-audit.yml` runs:

```bash
gradle --no-daemon -p kl7-gpu-system-app :app:dependencies --configuration debugRuntimeClasspath
gradle --no-daemon -p kl7-gpu-system-app :modules:cinema:dependencies --configuration debugRuntimeClasspath
gradle --no-daemon -p kl7-gpu-system-app :modules:data:dependencies --configuration debugRuntimeClasspath
```

The separate static inventory produces `POSTLAIN-GEN01-Audit`, artifact `15344616578`. Both jobs PASSED in that run.

**Legal and security status:** resolution does not establish individual license notices, vulnerabilities, secure signing or permissible proprietary redistribution. Those retain separate gates.
