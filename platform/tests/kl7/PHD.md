# KL7 diagnostic fixture
Temporary-purpose Android APK harness, not Launcher. JNI exercises real native runtime and synthetic reconciliation; no permissions or network. Copy report manually.

- v2 Android Intelligence fixture (package `com.postlain.kl7intelligence`) uses only public Android SDK/NDK APIs for actual battery, PowerManager thermal severity, MemoryInfo, display, notification/overlay/usage permissions, Vulkan device identity and app-private free space. Explicit one-shot native CPU/peak RSS measurements and 50,000 synthetic Controller cycles with sampled latency quantiles. Reports are local and manually copied. No background service, telemetry upload, root or OS tuning.
