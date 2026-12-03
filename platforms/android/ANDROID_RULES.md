# Android platform rules
- Android experimental developer shell only. No HOME role, package listing permissions, game injection, remote overlay or unconsented installation.
- Build Android native GLES2/Java with Gradle + Android SDK + NDK; distinguish host syntax checks from device or APK verification.
- Preserve the user's original brand icon unchanged. The Gradle build copies the protected `assets/branding/appicon.png` into generated resources, never overwrites it.
- Do not link the independent KL7 GPU driver research into this app, bypass Android restrictions, or assert GPU performance without device measurements.
- The local `build_apk.py` helper must fail closed when the SDK/NDK/Gradle is missing or an APK lacks essential native/icon resources. Never fabricate or publish a success report without a real artifact.
