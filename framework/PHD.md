# Framework root map

- `CMakeLists.txt`: eighteen independent C++20 native Framework targets plus a source reference consumer (Application, Information, Resource, Settings, Navigation, UI, Reliability, Activity and Module), linked only to public lower-layer contracts; source-only, unbuilt and untested.
- `application/`: Application Runtime owner of an isolated Platform host and typed lifecycle; never becomes a second Controller.
- `information/`: bounded app-level typed/revisioned in-memory state with atomic multi-key operations, independent of Experience Kernel frame state.
- `resource/`: bounded app-owned RAM asset cache and safe pin/lease reclamation; not a GPU or disk cache.
- `settings/`: layered typed profiles over Information, with bounded capability-aware resolution.
- `navigation/`: route registry, navigation back-stack and focus preservation independent of renderer.
- `ui/`: declarative keyed node reconciliation directly over existing Composition Runtime; not a second renderer.
- `reliability/`: bounded event-driven service failure registry reusing Controller's recovery policy, not a second policy authority.
- `activity/`: bounded session/activity stack and caller-owned state checkpoint, delegating module activation/suspension to Application/Controller.
- `module/`: app-scoped manifest and registration front-end; dependency/version/policy remain existing Controller authority.
- `data/`: bounded app-scoped durable snapshots via authorized host callbacks.
- `localization/`: offline locale registry and English fallback with strict UTF-8 validation.
- `interaction/`: explicit multi-device input normalization and controller remap, delegates actual focus/actions to Composition.
- `sensory/`: native sonic/haptic adapter over Composition existing engine.
- `design/`: first-party visual/motion style adapter over existing Composition design engine.
- `adaptive/`: event-triggered Controller-budget and cache/Composition telemetry coordinator.
- `accessibility/`: Composition semantic focus and visual motion accessibility preferences.
- `integration/`: capability-verified application-owned callback service gateway.
- `developer/`: real ABI1.0 UI builder/metrics/accessibility qualification instrumentation, C++ facade and callable multi-Framework reference consumer. Source only, no test proof.
- `ecosystem/`: Group 2 shared native bounded record/action/consent/audit engine, with domain-specific features and explicit external-gate status.
- Higher Group 1 and Group 2 domains are tracked as PENDING in `docs/framework/MASTER_PROGRESS.md` until implemented and subsequently verified.

- Ecosystem source tracks 71/75 Group2 entries, 4 BLOCKED by real external backend/approval and release gates, no compile/CI evidence. The status is not a completed Framework.

- First 33-target Linux GCC15 native build passed, existing 46 Core CTests passed, but the 27 Framework libs have no dedicated runtime qualification tests. Do not infer production readiness.
