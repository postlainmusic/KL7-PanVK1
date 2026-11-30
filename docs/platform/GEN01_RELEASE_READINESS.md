# GEN01 developer preview and release readiness

Windows and Android share section navigation, offline language settings and CORE PRO+ session diagnostics. Windows Library discovers Start Menu shortcuts and Steam manifests on demand. Cinema opens selected local videos in the associated player. F11 toggles fullscreen. XInput maps shoulder buttons to sections, the D-pad to selection and focus, A to activate and B to Back. Manual Windows catalog additions currently last for the session.

Trên Windows, vào Thư viện và chọn Kiểm tra để tìm ứng dụng hoặc game Steam. Dùng Thêm game để chọn shortcut. Trong Điện ảnh, chọn thư mục rồi mở video. F11 bật toàn màn hình và Esc thoát. Trên Android, các mục vẫn dùng trình chọn ứng dụng, phát video và cập nhật theo hệ điều hành.

## Capabilities and limits

| Module | Android adapter | Windows adapter |
| --- | --- | --- |
| Library | Launcher package picker, stored package selection | Start Menu and Steam discovery, user-selected files |
| Gaming | Android launch intent and scoped Vulkan probe | Shell open and numeric Steam game identifier |
| Cinema | Embedded YouTube and local player, document picker | Local folder listing and default media player |
| System | Runtime resource and permission diagnostics | Session report, fullscreen and display-dependent shell support |
| Continuum | Verified Android APK via PackageInstaller | Manual side-by-side verified preview update |

The shared runtime reports each operation with its host-specific probe. An absent installer reports unknown on Windows. Shared host contract CI exercises navigation, playback state, diagnostics and shutdown with a Windows host and an Android context fixture.

## Install or update the portable Windows preview

1. Download the artifact from a successful Windows build on the default branch. Extract the artifact wrapper to obtain the ZIP and manifest.
2. From that folder run the following with an authenticated GitHub CLI. The workflow identity and archive digest must both validate.

~~~powershell
gh attestation verify POSTLAIN-Windows-x64.zip --repo postlainmusic/KL7-PanVK1 --signer-workflow postlainmusic/KL7-PanVK1/.github/workflows/postlain-windows-poc.yml
if ($LASTEXITCODE) { throw 'Provenance verification failed' }
$m = Get-Content -Raw windows-manifest.json | ConvertFrom-Json
if ($m.platform -ne 'windows-x64' -or $m.sha256 -ne (Get-FileHash POSTLAIN-Windows-x64.zip).Hash) { throw 'Unexpected package' }
~~~

3. Close the previous preview. Extract the verified ZIP to a new folder and open POSTLAIN-Platform-POC.exe. The per-user language settings live outside the installation folder. To roll back, reopen the previous preview.

## Production acceptance

The screenshot supplied by the user confirms the wide Windows Home screen in Vietnamese. Actual game launch, controller input and local playback on the target PC still need operator observations. The [KL7 device protocol](DEVICE_BASELINE_GUIDE.md) covers in-place updates, recovery, settings, hardware and offline operation.

The Android pipeline inventories the SHA-256 and size of each native library in the APK for the [license review](SECURITY_LICENSE_AUDIT.md). The Windows archive and Android development APK have build-provenance verification steps. Production signing and migration remain tracked in [issue 6](https://github.com/postlainmusic/KL7-PanVK1/issues/6). Stable release requires owner-controlled key custody, an accepted device migration, distribution notices and privacy review. macOS, iOS, Linux and Web are future targets.

## Verified build evidence

- [Windows](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46369835534) compiled the JNI bridge, indexed fixture games and media, rendered Cinema, closed the process and verified the archive attestation. One runner recorded 76 ms core initialization, 1,321 ms packaged smoke duration and 135,544,478 bytes uncompressed.
- [Android](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46369835566) validated the APK, inventoried native libraries, verified provenance, uploaded the APK, published the development OTA and verified the gateway.
- [Shared contract checks](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46369835544) exercise the Android context fixture and Windows adapter. Hardware input, playback, protected release signing, license clearance and physical update recovery remain open.
