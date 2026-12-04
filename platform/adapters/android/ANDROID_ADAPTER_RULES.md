# Android adapter rules

- Use public Android SDK/NDK APIs. Never read private vendor interfaces, access bank data, invoke root or promise global CPU/GPU frequency changes.
- NDK-only probe is intentionally minimal. Unknown Android OS privileges, driver features, thermal state and Vulkan support remain unknown until a genuine app-side observation is supplied.
- Android state must be updated on the caller's serialized execution path with strictly monotonic observation generations. Same generation cannot silently change permissions.
- Never add launcher/app activities, manifest permissions, JNI service, hidden polling or permanent CI without explicit product approval.
