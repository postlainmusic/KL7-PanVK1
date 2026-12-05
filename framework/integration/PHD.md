# integration Framework

- `abi/postlain_integration.h`: C99 ABI 1.0; Capability-verified app-owned callback registry for native provider operations. No implicit network, JNI, or login.
- `src/integration.cpp`: implementation; no qualification evidence yet.

- `android/java/com/postlain/framework/`: owner-wired, public Android SDK integration for lifecycle/permissions/SAF intents, ICU/RTL shaping measurement, assistive virtual nodes, and Keystore AES-GCM scoped storage. No Android app shell, JNI library or device proof.

- ABI 1.1: configured native Google Credential Manager contract metadata, audience and observed capability readiness, without credential retrieval, tokens, accounts or backend mutation. Group 2 owns actual sign-in.

- CI GCC15 strict warning: separated output pointer initialization from validation, without disabling Werror.
