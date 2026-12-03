# Android build tests component rules

- Test the real build harness decision/reporting functions with isolated temporary directories and synthetic ZIP fixtures.
- Never call a fake APK a successful Android build. Device performance and shader correctness require NDK and device acceptance.
- Do not access Android user storage, run privileged commands, or distribute unsigned development packages.
